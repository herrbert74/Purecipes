package app.purecipes.feature.cooking.domain.usecase

import app.purecipes.feature.cooking.domain.repository.CookingVoiceControlUsageRepository
import dev.zacsweers.metro.Inject

@Inject
class MarkCookingVoiceControlUsedUseCase(
	private val repository: CookingVoiceControlUsageRepository,
) {

	suspend operator fun invoke() {
		repository.markCookingVoiceControlUsed()
	}
}
