package app.purecipes.shared.testfixtures.fake

import app.purecipes.feature.review.domain.repository.ReviewPromptRepository

class FakeReviewPromptRepository(
	private val requestResult: Boolean = false,
) : ReviewPromptRepository {

	var recordedCookCount = 0
		private set

	var recordedCookbookCount = 0
		private set

	var recordedFavoriteCount = 0
		private set

	var requestCount = 0
		private set

	override suspend fun recordCompletedCook() {
		recordedCookCount += 1
	}

	override suspend fun recordCreatedCookbook() {
		recordedCookbookCount += 1
	}

	override suspend fun recordAddedFavorite() {
		recordedFavoriteCount += 1
	}

	override suspend fun maybeRequestInAppReview(): Boolean {
		requestCount += 1
		return requestResult
	}
}
