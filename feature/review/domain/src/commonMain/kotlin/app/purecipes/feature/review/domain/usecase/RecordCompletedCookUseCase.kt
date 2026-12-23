package app.purecipes.feature.review.domain.usecase

import app.purecipes.feature.review.domain.repository.ReviewPromptRepository
import dev.zacsweers.metro.Inject

@Inject
class RecordCompletedCookUseCase(
	private val repository: ReviewPromptRepository,
) {

	suspend operator fun invoke() {
		repository.recordCompletedCook()
	}
}
