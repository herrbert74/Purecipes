package app.purecipes.feature.cooking.domain.usecase

import app.purecipes.feature.cooking.domain.repository.CookingVoiceControlUsageRepository
import dev.zacsweers.metro.Inject

@Inject
class IsCookingVoiceControlUsedUseCase(
	private val repository: CookingVoiceControlUsageRepository,
) {

	operator fun invoke(): Boolean = repository.isCookingVoiceControlUsed()
}
