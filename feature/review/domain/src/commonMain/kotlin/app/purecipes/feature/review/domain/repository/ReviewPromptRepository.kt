package app.purecipes.feature.review.domain.repository

interface ReviewPromptRepository {

	suspend fun recordCompletedCook()

	suspend fun recordCreatedCookbook()

	suspend fun recordAddedFavorite()

	suspend fun maybeRequestInAppReview(): Boolean
}
