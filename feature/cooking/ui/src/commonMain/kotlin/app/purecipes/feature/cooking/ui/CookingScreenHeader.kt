package app.purecipes.feature.cooking.ui

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier

@Composable
internal fun CookingScreenHeader(
	isFinishPage: Boolean,
	currentPageIndex: Int,
	stepCount: Int,
	voiceControl: CookingVoiceControlUiState,
	onToggleVoiceControl: () -> Unit,
	onOpenVoiceControlSettings: () -> Unit,
	showVoiceControlIdleHint: Boolean,
) {
	if (isFinishPage) {
		return
	}
	CookingStepProgressBar(
		currentPageIndex = currentPageIndex,
		stepCount = stepCount,
		modifier = Modifier.fillMaxWidth(),
	)
	CookingVoiceControlBar(
		uiState = voiceControl,
		onToggle = onToggleVoiceControl,
		onOpenSettings = onOpenVoiceControlSettings,
		showIdleHint = showVoiceControlIdleHint,
	)
}
