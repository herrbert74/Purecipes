package app.purecipes.feature.review.data.datasource

import com.russhwolf.settings.Settings
import com.russhwolf.settings.set
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesBinding
import dev.zacsweers.metro.Inject

@Inject
@ContributesBinding(AppScope::class)
internal class ReviewLocalDataSource(
	private val settings: Settings = Settings(),
	private val cookCountKey: String = DEFAULT_COOK_COUNT_KEY,
	private val cookbookCountKey: String = DEFAULT_COOKBOOK_COUNT_KEY,
	private val favoriteCountKey: String = DEFAULT_FAVORITE_COUNT_KEY,
	private val promptedVersionKey: String = DEFAULT_PROMPTED_VERSION_KEY,
) : ReviewPromptDataSource.Local {

	override fun completedCookCount(): Int =
		settings.getInt(cookCountKey, defaultValue = 0)

	override fun setCompletedCookCount(count: Int) {
		settings[cookCountKey] = count
	}

	override fun createdCookbookCount(): Int =
		settings.getInt(cookbookCountKey, defaultValue = 0)

	override fun setCreatedCookbookCount(count: Int) {
		settings[cookbookCountKey] = count
	}

	override fun addedFavoriteCount(): Int =
		settings.getInt(favoriteCountKey, defaultValue = 0)

	override fun setAddedFavoriteCount(count: Int) {
		settings[favoriteCountKey] = count
	}

	override fun lastPromptedVersion(): String? =
		settings.getStringOrNull(promptedVersionKey)

	override fun setLastPromptedVersion(versionName: String) {
		settings[promptedVersionKey] = versionName
	}

	private companion object {

		const val DEFAULT_COOK_COUNT_KEY = "purecipes.review.completedCookCount"

		const val DEFAULT_COOKBOOK_COUNT_KEY = "purecipes.review.createdCookbookCount"

		const val DEFAULT_FAVORITE_COUNT_KEY = "purecipes.review.addedFavoriteCount"

		const val DEFAULT_PROMPTED_VERSION_KEY = "purecipes.review.lastPromptedVersion"
	}
}
