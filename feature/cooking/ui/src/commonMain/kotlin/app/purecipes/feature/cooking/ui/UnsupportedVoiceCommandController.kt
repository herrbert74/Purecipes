package app.purecipes.feature.cooking.ui

internal object UnsupportedVoiceCommandController : VoiceCommandController {

	override val isSupported: Boolean = false

	override fun start(
		onTranscript: (String) -> Unit,
		onStarted: () -> Unit,
		onFailure: (VoiceCommandStartFailure) -> Unit,
	) {
		onFailure(VoiceCommandStartFailure.UNAVAILABLE)
	}

	override fun stop() = Unit
}
