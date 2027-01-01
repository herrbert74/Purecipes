package app.purecipes.feature.cooking.ui

import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import platform.AVFAudio.AVAudioEngine
import platform.AVFAudio.AVAudioSession
import platform.AVFAudio.AVAudioSessionCategoryOptionDefaultToSpeaker
import platform.AVFAudio.AVAudioSessionCategoryOptionDuckOthers
import platform.AVFAudio.AVAudioSessionCategoryPlayAndRecord
import platform.AVFAudio.AVAudioSessionInterruptionNotification
import platform.AVFAudio.AVAudioSessionRecordPermissionDenied
import platform.AVFAudio.AVAudioSessionRecordPermissionGranted
import platform.AVFAudio.setActive
import platform.Foundation.NSNotificationCenter
import platform.Foundation.NSOperationQueue
import platform.Speech.SFSpeechAudioBufferRecognitionRequest
import platform.Speech.SFSpeechRecognitionTask
import platform.Speech.SFSpeechRecognitionTaskHintConfirmation
import platform.Speech.SFSpeechRecognizer
import platform.Speech.SFSpeechRecognizerAuthorizationStatus
import platform.darwin.NSObjectProtocol

private const val RECOGNITION_RESTART_MILLIS = 50_000L

@OptIn(ExperimentalForeignApi::class)
internal class IosVoiceCommandController : VoiceCommandController {

	private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)

	private val speechRecognizer = SFSpeechRecognizer()

	private var audioEngine: AVAudioEngine? = null

	private var recognitionRequest: SFSpeechAudioBufferRecognitionRequest? = null

	private var recognitionTask: SFSpeechRecognitionTask? = null

	private var restartJob: Job? = null

	private var interruptionObserver: NSObjectProtocol? = null

	private var onTranscript: ((String) -> Unit)? = null

	private var onStarted: (() -> Unit)? = null

	private var onFailure: ((VoiceCommandStartFailure) -> Unit)? = null

	private var isActive = false

	override val isSupported: Boolean
		get() = speechRecognizer.available

	override fun start(
		onTranscript: (String) -> Unit,
		onStarted: () -> Unit,
		onFailure: (VoiceCommandStartFailure) -> Unit,
	) {
		this.onTranscript = onTranscript
		this.onStarted = onStarted
		this.onFailure = onFailure
		isActive = true
		if (!isSupported) {
			fail(VoiceCommandStartFailure.UNAVAILABLE)
			return
		}
		requestPermissions()
	}

	override fun stop() {
		isActive = false
		restartJob?.cancel()
		restartJob = null
		clearInterruptionObserver()
		recognitionTask?.cancel()
		recognitionTask = null
		recognitionRequest?.endAudio()
		recognitionRequest = null
		audioEngine?.stop()
		audioEngine?.inputNode?.removeTapOnBus(0u)
		audioEngine = null
		AVAudioSession.sharedInstance().setActive(false, null)
		onTranscript = null
		onStarted = null
		onFailure = null
	}

	private fun requestPermissions() {
		SFSpeechRecognizer.requestAuthorization { status ->
			scope.launch {
				if (!isActive) {
					return@launch
				}
				when (status) {
					SFSpeechRecognizerAuthorizationStatus.SFSpeechRecognizerAuthorizationStatusAuthorized -> {
						requestMicrophonePermission()
					}

					SFSpeechRecognizerAuthorizationStatus.SFSpeechRecognizerAuthorizationStatusDenied,
					SFSpeechRecognizerAuthorizationStatus.SFSpeechRecognizerAuthorizationStatusRestricted,
						-> fail(VoiceCommandStartFailure.PERMISSION_PERMANENTLY_DENIED)

					else -> fail(VoiceCommandStartFailure.PERMISSION_DENIED)
				}
			}
		}
	}

	private fun requestMicrophonePermission() {
		when (AVAudioSession.sharedInstance().recordPermission) {
			AVAudioSessionRecordPermissionGranted -> startRecognitionSession()

			AVAudioSessionRecordPermissionDenied -> {
				fail(VoiceCommandStartFailure.PERMISSION_PERMANENTLY_DENIED)
			}

			else -> {
				AVAudioSession.sharedInstance().requestRecordPermission { granted ->
					scope.launch {
						if (!isActive) {
							return@launch
						}
						if (granted) {
							startRecognitionSession()
						} else {
							fail(VoiceCommandStartFailure.PERMISSION_DENIED)
						}
					}
				}
			}
		}
	}

	private fun startRecognitionSession() {
		if (!isActive) {
			return
		}
		runCatching {
			configureAudioSession()
			observeInterruptions()
			startRecognitionTask()
			scheduleRestart()
			onStarted?.invoke()
		}.onFailure {
			fail(VoiceCommandStartFailure.UNAVAILABLE)
		}
	}

	private fun configureAudioSession() {
		val session = AVAudioSession.sharedInstance()
		session.setCategory(
			category = AVAudioSessionCategoryPlayAndRecord,
			withOptions = AVAudioSessionCategoryOptionDuckOthers or
				AVAudioSessionCategoryOptionDefaultToSpeaker,
			error = null,
		)
		session.setActive(true, null)
	}

	private fun startRecognitionTask() {
		recognitionTask?.cancel()
		recognitionTask = null
		audioEngine?.stop()
		audioEngine?.inputNode?.removeTapOnBus(0u)

		val engine = AVAudioEngine()
		val request = SFSpeechAudioBufferRecognitionRequest().apply {
			shouldReportPartialResults = true
			taskHint = SFSpeechRecognitionTaskHintConfirmation
			if (speechRecognizer.supportsOnDeviceRecognition) {
				requiresOnDeviceRecognition = true
			}
		}
		val inputNode = engine.inputNode
		val format = inputNode.outputFormatForBus(0u)
		if (format.sampleRate <= 0.0) {
			error("Audio input format is unavailable")
		}
		inputNode.installTapOnBus(
			bus = 0u,
			bufferSize = 1024u,
			format = format,
		) { buffer, _ ->
			if (buffer != null) {
				request.appendAudioPCMBuffer(buffer)
			}
		}
		engine.prepare()
		engine.startAndReturnError(null)
		audioEngine = engine
		recognitionRequest = request
		recognitionTask = speechRecognizer.recognitionTaskWithRequest(request) { result, error ->
			scope.launch {
				if (!isActive) {
					return@launch
				}
				val transcript = result?.bestTranscription?.formattedString
				if (!transcript.isNullOrBlank()) {
					onTranscript?.invoke(transcript)
				}
				if (error != null || result?.isFinal() == true) {
					restartRecognitionTask()
				}
			}
		}
	}

	private fun scheduleRestart() {
		restartJob?.cancel()
		restartJob = scope.launch {
			delay(RECOGNITION_RESTART_MILLIS)
			if (isActive) {
				restartRecognitionTask()
			}
		}
	}

	private fun restartRecognitionTask() {
		if (!isActive) {
			return
		}
		runCatching {
			startRecognitionTask()
			scheduleRestart()
		}.onFailure {
			fail(VoiceCommandStartFailure.UNAVAILABLE)
		}
	}

	private fun observeInterruptions() {
		if (interruptionObserver != null) {
			return
		}
		interruptionObserver = NSNotificationCenter.defaultCenter.addObserverForName(
			name = AVAudioSessionInterruptionNotification,
			`object` = null,
			queue = NSOperationQueue.mainQueue,
		) { _ ->
			if (isActive) {
				restartRecognitionTask()
			}
		}
	}

	private fun clearInterruptionObserver() {
		interruptionObserver?.let { observer ->
			NSNotificationCenter.defaultCenter.removeObserver(observer)
		}
		interruptionObserver = null
	}

	private fun fail(failure: VoiceCommandStartFailure) {
		val callback = onFailure
		stop()
		callback?.invoke(failure)
	}
}
