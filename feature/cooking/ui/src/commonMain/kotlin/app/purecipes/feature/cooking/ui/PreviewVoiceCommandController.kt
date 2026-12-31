package app.purecipes.feature.cooking.ui

internal object PreviewVoiceCommandController : VoiceCommandController {

	override val isSupported: Boolean = true

	override fun start(
		onTranscript: (String) -> Unit,
		onStarted: () -> Unit,
		onFailure: (VoiceCommandStartFailure) -> Unit,
	) {
		onStarted()
	}

	override fun stop() = Unit
}
