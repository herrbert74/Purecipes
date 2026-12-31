package app.purecipes.feature.cooking.ui

import androidx.compose.runtime.Composable

@Composable
internal fun CookingVoiceOnboardingHost(
	showVoiceOnboarding: Boolean,
	isVoiceControlSupported: Boolean,
	isFinishPage: Boolean,
	onDismissVoiceOnboarding: () -> Unit,
) {
	if (showVoiceOnboarding && isVoiceControlSupported && !isFinishPage) {
		CookingVoiceOnboardingDialog(
			onConfirm = onDismissVoiceOnboarding,
		)
	}
}
