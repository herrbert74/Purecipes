package app.purecipes.feature.cooking.domain.usecase

import app.purecipes.feature.cooking.domain.repository.CookingVoiceOnboardingRepository
import dev.zacsweers.metro.Inject

@Inject
class CompleteCookingVoiceOnboardingUseCase(
	private val repository: CookingVoiceOnboardingRepository,
) {

	suspend operator fun invoke() {
		repository.completeCookingVoiceOnboarding()
	}
}
