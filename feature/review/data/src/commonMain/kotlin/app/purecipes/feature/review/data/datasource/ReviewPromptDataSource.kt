package app.purecipes.feature.review.data.datasource

interface ReviewPromptDataSource {

	interface Local {

		fun completedCookCount(): Int

		fun setCompletedCookCount(count: Int)

		fun createdCookbookCount(): Int

		fun setCreatedCookbookCount(count: Int)

		fun addedFavoriteCount(): Int

		fun setAddedFavoriteCount(count: Int)

		fun lastPromptedVersion(): String?

		fun setLastPromptedVersion(versionName: String)
	}
}
