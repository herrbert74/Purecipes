package app.purecipes.feature.review.domain.usecase

import app.purecipes.feature.review.domain.repository.ReviewPromptRepository
import io.kotest.matchers.shouldBe
import kotlinx.coroutines.test.runTest
import kotlin.test.Test

class RecordAddedFavoriteUseCaseTest {

	@Test
	fun `recording an added favorite delegates to the repository`() = runTest {
		val repository = FakeReviewPromptRepository()

		RecordAddedFavoriteUseCase(repository)()

		repository.recordedFavoriteCount shouldBe 1
	}

	private class FakeReviewPromptRepository : ReviewPromptRepository {

		var recordedFavoriteCount = 0
			private set

		override suspend fun recordCompletedCook() = Unit

		override suspend fun recordCreatedCookbook() = Unit

		override suspend fun recordAddedFavorite() {
			recordedFavoriteCount += 1
		}

		override suspend fun maybeRequestInAppReview(): Boolean = false
	}
}
