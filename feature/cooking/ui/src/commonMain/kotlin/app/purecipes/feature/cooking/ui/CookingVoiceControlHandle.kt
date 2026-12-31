package app.purecipes.feature.cooking.ui

internal data class CookingVoiceControlHandle(
	val uiState: CookingVoiceControlUiState,
	val onToggle: () -> Unit,
	val onOpenSettings: () -> Unit,
)
