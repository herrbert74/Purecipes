package app.purecipes.feature.review.data.repository

import app.purecipes.feature.review.data.datasource.ReviewPlatformDataSource
import app.purecipes.feature.review.data.datasource.ReviewPromptDataSource
import app.purecipes.feature.review.domain.repository.ReviewPromptRepository
import app.purecipes.shared.data.config.PurecipesConfig
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesBinding
import dev.zacsweers.metro.Inject

@Inject
@ContributesBinding(AppScope::class)
internal class ReviewPromptAccessor(
	private val localDataSource: ReviewPromptDataSource.Local,
	private val platformDataSource: ReviewPlatformDataSource,
	private val purecipesConfig: PurecipesConfig,
) : ReviewPromptRepository {

	override suspend fun recordCompletedCook() {
		if (isCountingPaused()) {
			return
		}
		localDataSource.setCompletedCookCount(localDataSource.completedCookCount() + 1)
	}

	override suspend fun recordCreatedCookbook() {
		if (isCountingPaused()) {
			return
		}
		localDataSource.setCreatedCookbookCount(localDataSource.createdCookbookCount() + 1)
	}

	override suspend fun recordAddedFavorite() {
		if (isCountingPaused()) {
			return
		}
		localDataSource.setAddedFavoriteCount(localDataSource.addedFavoriteCount() + 1)
	}

	override suspend fun maybeRequestInAppReview(): Boolean {
		val versionName = purecipesConfig.versionName()
		val isEligible = hasReachedThreshold() &&
			localDataSource.lastPromptedVersion() != versionName
		if (!isEligible) {
			return false
		}
		platformDataSource.requestReview()
		localDataSource.setLastPromptedVersion(versionName)
		return true
	}

	private fun hasReachedThreshold(): Boolean {
		return localDataSource.completedCookCount() >= MINIMUM_COMPLETED_COOKS ||
			localDataSource.createdCookbookCount() >= MINIMUM_CREATED_COOKBOOKS ||
			localDataSource.addedFavoriteCount() >= MINIMUM_ADDED_FAVORITES
	}

	private fun isCountingPaused(): Boolean {
		return localDataSource.lastPromptedVersion() == purecipesConfig.versionName()
	}

	private companion object {

		const val MINIMUM_COMPLETED_COOKS = 5

		const val MINIMUM_CREATED_COOKBOOKS = 3

		const val MINIMUM_ADDED_FAVORITES = 10
	}
}
