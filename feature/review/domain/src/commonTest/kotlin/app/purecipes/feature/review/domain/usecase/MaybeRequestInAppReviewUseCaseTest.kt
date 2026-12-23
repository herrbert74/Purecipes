package app.purecipes.feature.review.domain.usecase

import app.purecipes.feature.review.domain.repository.ReviewPromptRepository
import io.kotest.matchers.shouldBe
import kotlinx.coroutines.test.runTest
import kotlin.test.Test

class MaybeRequestInAppReviewUseCaseTest {

	@Test
	fun `requesting an in-app review returns the repository result`() = runTest {
		val repository = FakeReviewPromptRepository(requestResult = true)

		MaybeRequestInAppReviewUseCase(repository)() shouldBe true
		repository.requestCount shouldBe 1
	}

	private class FakeReviewPromptRepository(
		private val requestResult: Boolean,
	) : ReviewPromptRepository {

		var requestCount = 0
			private set

		override suspend fun recordCompletedCook() = Unit

		override suspend fun recordCreatedCookbook() = Unit

		override suspend fun recordAddedFavorite() = Unit

		override suspend fun maybeRequestInAppReview(): Boolean {
			requestCount += 1
			return requestResult
		}
	}
}
