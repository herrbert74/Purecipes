package app.purecipes.feature.cooking.ui

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import androidx.core.content.ContextCompat
import java.util.Locale

private const val RESTART_DELAY_MILLIS = 400L

private const val MAX_RECOGNITION_RESULTS = 3

private const val COMPLETE_SILENCE_LENGTH_MILLIS = 1_500L

private const val POSSIBLY_COMPLETE_SILENCE_LENGTH_MILLIS = 1_500L

private const val MAX_CONSECUTIVE_HARD_ERRORS = 3

private val VOICE_COMMAND_BIASING_STRINGS = listOf(
	"next",
	"next step",
	"forward",
	"back",
	"go back",
	"previous",
	"previous step",
)

internal class AndroidVoiceCommandController(
	private val context: Context,
	private val requestPermission: () -> Unit,
) : VoiceCommandController {

	private val mainHandler = Handler(Looper.getMainLooper())

	private var speechRecognizer: SpeechRecognizer? = null

	private var onTranscript: ((String) -> Unit)? = null

	private var onStarted: (() -> Unit)? = null

	private var onFailure: ((VoiceCommandStartFailure) -> Unit)? = null

	private var isActive = false

	private var usingOnDeviceRecognizer = false

	private var didFallBackFromOnDevice = false

	private var consecutiveHardErrors = 0

	override val isSupported: Boolean = true

	fun onPermissionResult(granted: Boolean) {
		if (!isActive) {
			return
		}
		if (granted) {
			startListeningInternal()
			return
		}
		val activity = context.findActivity()
		val permanentlyDenied = activity != null &&
			!activity.shouldShowRequestPermissionRationale(Manifest.permission.RECORD_AUDIO)
		fail(
			if (permanentlyDenied) {
				VoiceCommandStartFailure.PERMISSION_PERMANENTLY_DENIED
			} else {
				VoiceCommandStartFailure.PERMISSION_DENIED
			},
		)
	}

	override fun start(
		onTranscript: (String) -> Unit,
		onStarted: () -> Unit,
		onFailure: (VoiceCommandStartFailure) -> Unit,
	) {
		this.onTranscript = onTranscript
		this.onStarted = onStarted
		this.onFailure = onFailure
		isActive = true
		consecutiveHardErrors = 0
		if (!SpeechRecognizer.isRecognitionAvailable(context)) {
			fail(VoiceCommandStartFailure.UNAVAILABLE)
			return
		}
		if (!hasRecordPermission()) {
			requestPermission()
			return
		}
		startListeningInternal()
	}

	override fun stop() {
		isActive = false
		mainHandler.removeCallbacksAndMessages(null)
		releaseRecognizer()
		onTranscript = null
		onStarted = null
		onFailure = null
		consecutiveHardErrors = 0
	}

	private fun startListeningInternal() {
		if (!isActive) {
			return
		}
		val recognizer = speechRecognizer ?: createRecognizer().also { created ->
			speechRecognizer = created
		}
		runCatching {
			recognizer.startListening(recognitionIntent())
			onStarted?.invoke()
		}.onFailure {
			fail(VoiceCommandStartFailure.UNAVAILABLE)
		}
	}

	private fun createRecognizer(): SpeechRecognizer {
		val recognizer = if (
			!didFallBackFromOnDevice &&
			Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
			SpeechRecognizer.isOnDeviceRecognitionAvailable(context)
		) {
			usingOnDeviceRecognizer = true
			SpeechRecognizer.createOnDeviceSpeechRecognizer(context)
		} else {
			usingOnDeviceRecognizer = false
			SpeechRecognizer.createSpeechRecognizer(context)
		}
		recognizer.setRecognitionListener(createListener())
		return recognizer
	}

	private fun createListener(): RecognitionListener {
		return object : RecognitionListener {
			override fun onReadyForSpeech(params: Bundle?) {
				consecutiveHardErrors = 0
			}

			override fun onBeginningOfSpeech() = Unit

			override fun onRmsChanged(rmsdB: Float) = Unit

			override fun onBufferReceived(buffer: ByteArray?) = Unit

			override fun onEndOfSpeech() = Unit

			override fun onError(error: Int) {
				if (!isActive) {
					return
				}
				when (error) {
					SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> {
						fail(VoiceCommandStartFailure.PERMISSION_DENIED)
					}

					SpeechRecognizer.ERROR_LANGUAGE_NOT_SUPPORTED,
					SpeechRecognizer.ERROR_LANGUAGE_UNAVAILABLE,
						-> handleLanguageError()

					SpeechRecognizer.ERROR_NO_MATCH,
					SpeechRecognizer.ERROR_SPEECH_TIMEOUT,
						-> {
						consecutiveHardErrors = 0
						restartListening(recreateRecognizer = false)
					}

					SpeechRecognizer.ERROR_CLIENT,
					SpeechRecognizer.ERROR_RECOGNIZER_BUSY,
					SpeechRecognizer.ERROR_SERVER,
					SpeechRecognizer.ERROR_SERVER_DISCONNECTED,
						-> handleRecoverableEngineError()

					else -> handleUnexpectedError()
				}
			}

			override fun onResults(results: Bundle?) {
				consecutiveHardErrors = 0
				emitTranscripts(results)
				restartListening(recreateRecognizer = false)
			}

			override fun onPartialResults(partialResults: Bundle?) {
				emitTranscripts(partialResults)
			}

			override fun onEvent(eventType: Int, params: Bundle?) = Unit
		}
	}

	private fun handleLanguageError() {
		if (usingOnDeviceRecognizer && !didFallBackFromOnDevice) {
			fallBackFromOnDeviceRecognizer()
			return
		}
		fail(VoiceCommandStartFailure.UNAVAILABLE)
	}

	private fun handleRecoverableEngineError() {
		if (usingOnDeviceRecognizer && !didFallBackFromOnDevice) {
			fallBackFromOnDeviceRecognizer()
			return
		}
		handleHardError(recreateRecognizer = true)
	}

	private fun handleUnexpectedError() {
		if (usingOnDeviceRecognizer && !didFallBackFromOnDevice) {
			fallBackFromOnDeviceRecognizer()
			return
		}
		handleHardError()
	}

	private fun handleHardError(recreateRecognizer: Boolean = false) {
		consecutiveHardErrors += 1
		if (consecutiveHardErrors >= MAX_CONSECUTIVE_HARD_ERRORS) {
			fail(VoiceCommandStartFailure.UNAVAILABLE)
			return
		}
		restartListening(recreateRecognizer = recreateRecognizer)
	}

	private fun fallBackFromOnDeviceRecognizer() {
		didFallBackFromOnDevice = true
		consecutiveHardErrors = 0
		restartListening(recreateRecognizer = true)
	}

	private fun emitTranscripts(results: Bundle?) {
		val transcripts = results
			?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
			.orEmpty()
		transcripts.forEach { transcript ->
			onTranscript?.invoke(transcript)
		}
	}

	private fun restartListening(recreateRecognizer: Boolean) {
		if (!isActive) {
			return
		}
		mainHandler.removeCallbacksAndMessages(null)
		mainHandler.postDelayed(
			{
				if (!isActive) {
					return@postDelayed
				}
				if (recreateRecognizer) {
					releaseRecognizer()
				}
				runCatching {
					val recognizer = speechRecognizer ?: createRecognizer().also { created ->
						speechRecognizer = created
					}
					recognizer.startListening(recognitionIntent())
				}.onFailure {
					fail(VoiceCommandStartFailure.UNAVAILABLE)
				}
			},
			RESTART_DELAY_MILLIS,
		)
	}

	private fun fail(failure: VoiceCommandStartFailure) {
		val callback = onFailure
		stop()
		callback?.invoke(failure)
	}

	private fun releaseRecognizer() {
		speechRecognizer?.cancel()
		speechRecognizer?.destroy()
		speechRecognizer = null
		usingOnDeviceRecognizer = false
	}

	private fun hasRecordPermission(): Boolean =
		ContextCompat.checkSelfPermission(
			context,
			Manifest.permission.RECORD_AUDIO,
		) == PackageManager.PERMISSION_GRANTED

	private fun recognitionIntent(): Intent =
		Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
			putExtra(
				RecognizerIntent.EXTRA_LANGUAGE_MODEL,
				RecognizerIntent.LANGUAGE_MODEL_WEB_SEARCH,
			)
			putExtra(RecognizerIntent.EXTRA_LANGUAGE, Locale.getDefault().toLanguageTag())
			putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
			putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, MAX_RECOGNITION_RESULTS)
			putExtra(RecognizerIntent.EXTRA_CALLING_PACKAGE, context.packageName)
			putExtra(
				RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS,
				COMPLETE_SILENCE_LENGTH_MILLIS,
			)
			putExtra(
				RecognizerIntent.EXTRA_SPEECH_INPUT_POSSIBLY_COMPLETE_SILENCE_LENGTH_MILLIS,
				POSSIBLY_COMPLETE_SILENCE_LENGTH_MILLIS,
			)
			if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
				putStringArrayListExtra(
					RecognizerIntent.EXTRA_BIASING_STRINGS,
					ArrayList(VOICE_COMMAND_BIASING_STRINGS),
				)
			}
			if (!usingOnDeviceRecognizer) {
				putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, false)
			}
		}
}

private fun Context.findActivity(): Activity? {
	var current: Context? = this
	while (current is android.content.ContextWrapper) {
		if (current is Activity) {
			return current
		}
		current = current.baseContext
	}
	return current as? Activity
}
