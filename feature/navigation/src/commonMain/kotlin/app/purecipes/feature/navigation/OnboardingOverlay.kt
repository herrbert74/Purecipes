package app.purecipes.feature.navigation

import androidx.compose.runtime.Composable
import app.purecipes.feature.onboarding.domain.OnboardingOutcome

interface OnboardingOverlay {
	@Composable
	fun Content(onFinish: (OnboardingOutcome) -> Unit)
}
