package app.purecipes.feature.cooking.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

class CookingVoiceControlSession(
	private val phraseMatcher: VoiceCommandPhraseMatcher = VoiceCommandPhraseMatcher(),
	private val debouncer: VoiceCommandDebouncer = VoiceCommandDebouncer(),
) {

	var isListening by mutableStateOf(false)
		private set

	var failure by mutableStateOf<VoiceCommandStartFailure?>(null)
		private set

	fun markListening() {
		isListening = true
		failure = null
	}

	fun markStopped() {
		isListening = false
		debouncer.reset()
	}

	fun onStartFailure(startFailure: VoiceCommandStartFailure) {
		isListening = false
		failure = startFailure
		debouncer.reset()
	}

	fun consumeTranscript(transcript: String, nowMillis: Long): VoiceCommand? {
		val command = phraseMatcher.match(transcript)
		return if (isListening && command != null && debouncer.shouldAccept(nowMillis)) {
			command
		} else {
			null
		}
	}

	fun clearFailure() {
		failure = null
	}
}
