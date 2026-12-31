package app.purecipes.feature.cooking.ui

interface VoiceCommandController {

	val isSupported: Boolean

	fun start(
		onTranscript: (String) -> Unit,
		onStarted: () -> Unit,
		onFailure: (VoiceCommandStartFailure) -> Unit,
	)

	fun stop()
}
