package app.purecipes.feature.review.domain.usecase

import app.purecipes.feature.review.domain.repository.ReviewPromptRepository
import io.kotest.matchers.shouldBe
import kotlinx.coroutines.test.runTest
import kotlin.test.Test

class RecordCreatedCookbookUseCaseTest {

	@Test
	fun `recording a created cookbook delegates to the repository`() = runTest {
		val repository = FakeReviewPromptRepository()

		RecordCreatedCookbookUseCase(repository)()

		repository.recordedCookbookCount shouldBe 1
	}

	private class FakeReviewPromptRepository : ReviewPromptRepository {

		var recordedCookbookCount = 0
			private set

		override suspend fun recordCompletedCook() = Unit

		override suspend fun recordCreatedCookbook() {
			recordedCookbookCount += 1
		}

		override suspend fun recordAddedFavorite() = Unit

		override suspend fun maybeRequestInAppReview(): Boolean = false
	}
}
