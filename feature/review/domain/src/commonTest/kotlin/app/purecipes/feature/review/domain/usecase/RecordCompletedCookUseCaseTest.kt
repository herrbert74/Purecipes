package app.purecipes.feature.review.domain.usecase

import app.purecipes.feature.review.domain.repository.ReviewPromptRepository
import io.kotest.matchers.shouldBe
import kotlinx.coroutines.test.runTest
import kotlin.test.Test

class RecordCompletedCookUseCaseTest {

	@Test
	fun `recording a completed cook delegates to the repository`() = runTest {
		val repository = FakeReviewPromptRepository()

		RecordCompletedCookUseCase(repository)()

		repository.recordedCookCount shouldBe 1
	}

	private class FakeReviewPromptRepository : ReviewPromptRepository {

		var recordedCookCount = 0
			private set

		override suspend fun recordCompletedCook() {
			recordedCookCount += 1
		}

		override suspend fun recordCreatedCookbook() = Unit

		override suspend fun recordAddedFavorite() = Unit

		override suspend fun maybeRequestInAppReview(): Boolean = false
	}
}
