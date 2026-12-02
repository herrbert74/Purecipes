package app.purecipes.feature.onboarding.ui

import androidx.compose.runtime.Composable
import app.purecipes.feature.navigation.OnboardingOverlay
import app.purecipes.feature.onboarding.domain.OnboardingOutcome
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesBinding
import dev.zacsweers.metro.Inject

@Inject
@ContributesBinding(AppScope::class)
internal class OnboardingOverlayImpl : OnboardingOverlay {

	@Composable
	override fun Content(onFinish: (OnboardingOutcome) -> Unit) {
		OnboardingScreen(onFinish = onFinish)
	}
}
