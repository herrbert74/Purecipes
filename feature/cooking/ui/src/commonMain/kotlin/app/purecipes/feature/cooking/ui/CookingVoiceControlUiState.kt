package app.purecipes.feature.cooking.ui

data class CookingVoiceControlUiState(
	val isSupported: Boolean = false,
	val isListening: Boolean = false,
	val failure: VoiceCommandStartFailure? = null,
) {

	companion object {

		val Hidden = CookingVoiceControlUiState()
	}
}
