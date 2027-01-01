package app.purecipes.feature.cooking.domain.usecase

import app.purecipes.feature.cooking.domain.repository.CookingVoiceOnboardingRepository
import dev.zacsweers.metro.Inject

@Inject
class IsCookingVoiceOnboardingCompletedUseCase(
	private val repository: CookingVoiceOnboardingRepository,
) {

	operator fun invoke(): Boolean = repository.isCookingVoiceOnboardingCompleted()
}
