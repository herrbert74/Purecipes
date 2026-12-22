package app.purecipes.feature.review.data.repository

import app.purecipes.feature.review.data.datasource.ReviewPlatformDataSource
import app.purecipes.feature.review.data.datasource.ReviewPromptDataSource
import app.purecipes.shared.data.config.PurecipesBuildType
import app.purecipes.shared.data.config.PurecipesConfig
import io.kotest.matchers.shouldBe
import kotlinx.coroutines.test.runTest
import kotlin.test.Test

class ReviewPromptAccessorTest {

	@Test
	fun `in-app review is skipped before five completed cooks`() = runTest {
		val localDataSource = InMemoryReviewLocalDataSource()
		val accessor = accessor(localDataSource)

		repeat(4) {
			accessor.recordCompletedCook()
		}

		accessor.maybeRequestInAppReview() shouldBe false
		localDataSource.lastPromptedVersion() shouldBe null
		localDataSource.completedCookCount() shouldBe 4
	}

	@Test
	fun `in-app review is requested after five completed cooks`() = runTest {
		val localDataSource = InMemoryReviewLocalDataSource()
		val accessor = accessor(localDataSource)

		repeat(5) {
			accessor.recordCompletedCook()
		}

		accessor.maybeRequestInAppReview() shouldBe true
		localDataSource.lastPromptedVersion() shouldBe "0.19.0"
		localDataSource.completedCookCount() shouldBe 5
	}

	@Test
	fun `in-app review is skipped before three created cookbooks`() = runTest {
		val localDataSource = InMemoryReviewLocalDataSource()
		val accessor = accessor(localDataSource)

		repeat(2) {
			accessor.recordCreatedCookbook()
		}

		accessor.maybeRequestInAppReview() shouldBe false
		localDataSource.createdCookbookCount() shouldBe 2
	}

	@Test
	fun `in-app review is requested after three created cookbooks`() = runTest {
		val localDataSource = InMemoryReviewLocalDataSource()
		val accessor = accessor(localDataSource)

		repeat(3) {
			accessor.recordCreatedCookbook()
		}

		accessor.maybeRequestInAppReview() shouldBe true
		localDataSource.createdCookbookCount() shouldBe 3
		localDataSource.completedCookCount() shouldBe 0
	}

	@Test
	fun `in-app review is skipped before ten added favorites`() = runTest {
		val localDataSource = InMemoryReviewLocalDataSource()
		val accessor = accessor(localDataSource)

		repeat(9) {
			accessor.recordAddedFavorite()
		}

		accessor.maybeRequestInAppReview() shouldBe false
		localDataSource.addedFavoriteCount() shouldBe 9
	}

	@Test
	fun `in-app review is requested after ten added favorites`() = runTest {
		val localDataSource = InMemoryReviewLocalDataSource()
		val accessor = accessor(localDataSource)

		repeat(10) {
			accessor.recordAddedFavorite()
		}

		accessor.maybeRequestInAppReview() shouldBe true
		localDataSource.addedFavoriteCount() shouldBe 10
		localDataSource.completedCookCount() shouldBe 0
	}

	@Test
	fun `mixed counts below every threshold do not request a review`() = runTest {
		val localDataSource = InMemoryReviewLocalDataSource()
		val accessor = accessor(localDataSource)

		repeat(4) {
			accessor.recordCompletedCook()
		}
		repeat(2) {
			accessor.recordCreatedCookbook()
		}
		repeat(9) {
			accessor.recordAddedFavorite()
		}

		accessor.maybeRequestInAppReview() shouldBe false
		localDataSource.completedCookCount() shouldBe 4
		localDataSource.createdCookbookCount() shouldBe 2
		localDataSource.addedFavoriteCount() shouldBe 9
	}

	@Test
	fun `prompting keeps existing cook cookbook and favorite counts`() = runTest {
		val localDataSource = InMemoryReviewLocalDataSource()
		val accessor = accessor(localDataSource)

		repeat(5) {
			accessor.recordCompletedCook()
		}
		repeat(2) {
			accessor.recordCreatedCookbook()
		}
		repeat(5) {
			accessor.recordAddedFavorite()
		}

		accessor.maybeRequestInAppReview() shouldBe true
		localDataSource.completedCookCount() shouldBe 5
		localDataSource.createdCookbookCount() shouldBe 2
		localDataSource.addedFavoriteCount() shouldBe 5
		localDataSource.lastPromptedVersion() shouldBe "0.19.0"
	}

	@Test
	fun `counts stay frozen for the rest of the prompted version`() = runTest {
		val localDataSource = InMemoryReviewLocalDataSource()
		val accessor = accessor(localDataSource)

		repeat(5) {
			accessor.recordCompletedCook()
		}
		repeat(2) {
			accessor.recordCreatedCookbook()
		}
		repeat(5) {
			accessor.recordAddedFavorite()
		}
		accessor.maybeRequestInAppReview() shouldBe true

		accessor.recordCompletedCook()
		accessor.recordCreatedCookbook()
		accessor.recordAddedFavorite()

		localDataSource.completedCookCount() shouldBe 5
		localDataSource.createdCookbookCount() shouldBe 2
		localDataSource.addedFavoriteCount() shouldBe 5
		accessor.maybeRequestInAppReview() shouldBe false
	}

	@Test
	fun `reaching a later threshold in the same version does not reset counts`() = runTest {
		val localDataSource = InMemoryReviewLocalDataSource()
		val accessor = accessor(localDataSource)

		repeat(5) {
			accessor.recordCompletedCook()
		}
		accessor.maybeRequestInAppReview() shouldBe true

		repeat(3) {
			accessor.recordCreatedCookbook()
		}
		repeat(10) {
			accessor.recordAddedFavorite()
		}
		repeat(5) {
			accessor.recordCompletedCook()
		}

		accessor.maybeRequestInAppReview() shouldBe false
		localDataSource.completedCookCount() shouldBe 5
		localDataSource.createdCookbookCount() shouldBe 0
		localDataSource.addedFavoriteCount() shouldBe 0
		localDataSource.lastPromptedVersion() shouldBe "0.19.0"
	}

	@Test
	fun `a skipped request does not pause counting or store a prompted version`() = runTest {
		val localDataSource = InMemoryReviewLocalDataSource()
		val accessor = accessor(localDataSource)

		repeat(4) {
			accessor.recordCompletedCook()
		}
		accessor.maybeRequestInAppReview() shouldBe false

		accessor.recordCompletedCook()

		localDataSource.completedCookCount() shouldBe 5
		localDataSource.lastPromptedVersion() shouldBe null
		accessor.maybeRequestInAppReview() shouldBe true
	}

	@Test
	fun `counting resumes in the next version from the stored totals`() = runTest {
		val localDataSource = InMemoryReviewLocalDataSource()
		val config = FakePurecipesConfig(currentVersionName = "0.19.0")
		val accessor = accessor(localDataSource, config)

		repeat(5) {
			accessor.recordCompletedCook()
		}
		repeat(2) {
			accessor.recordCreatedCookbook()
		}
		repeat(5) {
			accessor.recordAddedFavorite()
		}
		accessor.maybeRequestInAppReview() shouldBe true

		accessor.recordCompletedCook()
		localDataSource.completedCookCount() shouldBe 5

		config.currentVersionName = "0.20.0"
		accessor.recordCompletedCook()
		accessor.recordCreatedCookbook()
		accessor.recordAddedFavorite()

		localDataSource.completedCookCount() shouldBe 6
		localDataSource.createdCookbookCount() shouldBe 3
		localDataSource.addedFavoriteCount() shouldBe 6
	}

	@Test
	fun `a new version can request a review again without resetting counts`() = runTest {
		val localDataSource = InMemoryReviewLocalDataSource()
		val config = FakePurecipesConfig(currentVersionName = "0.19.0")
		val accessor = accessor(localDataSource, config)

		repeat(5) {
			accessor.recordCompletedCook()
		}
		accessor.maybeRequestInAppReview() shouldBe true
		accessor.maybeRequestInAppReview() shouldBe false

		config.currentVersionName = "0.20.0"
		accessor.maybeRequestInAppReview() shouldBe true
		localDataSource.lastPromptedVersion() shouldBe "0.20.0"
		localDataSource.completedCookCount() shouldBe 5
	}

	@Test
	fun `cookbook threshold reached after a cook prompt can request in the next version`() = runTest {
		val localDataSource = InMemoryReviewLocalDataSource()
		val config = FakePurecipesConfig(currentVersionName = "0.19.0")
		val accessor = accessor(localDataSource, config)

		repeat(5) {
			accessor.recordCompletedCook()
		}
		repeat(2) {
			accessor.recordCreatedCookbook()
		}
		accessor.maybeRequestInAppReview() shouldBe true

		config.currentVersionName = "0.20.0"
		accessor.recordCreatedCookbook()

		localDataSource.createdCookbookCount() shouldBe 3
		accessor.maybeRequestInAppReview() shouldBe true
		localDataSource.completedCookCount() shouldBe 5
		localDataSource.createdCookbookCount() shouldBe 3
	}

	private fun accessor(
		localDataSource: ReviewPromptDataSource.Local,
		config: PurecipesConfig = FakePurecipesConfig(),
	): ReviewPromptAccessor {
		return ReviewPromptAccessor(
			localDataSource = localDataSource,
			platformDataSource = ReviewPlatformDataSource(),
			purecipesConfig = config,
		)
	}

	private class InMemoryReviewLocalDataSource : ReviewPromptDataSource.Local {

		private var cookCount = 0

		private var cookbookCount = 0

		private var favoriteCount = 0

		private var promptedVersion: String? = null

		override fun completedCookCount(): Int = cookCount

		override fun setCompletedCookCount(count: Int) {
			cookCount = count
		}

		override fun createdCookbookCount(): Int = cookbookCount

		override fun setCreatedCookbookCount(count: Int) {
			cookbookCount = count
		}

		override fun addedFavoriteCount(): Int = favoriteCount

		override fun setAddedFavoriteCount(count: Int) {
			favoriteCount = count
		}

		override fun lastPromptedVersion(): String? = promptedVersion

		override fun setLastPromptedVersion(versionName: String) {
			promptedVersion = versionName
		}
	}

	private class FakePurecipesConfig(
		var currentVersionName: String = "0.19.0",
	) : PurecipesConfig {

		override fun buildType(): PurecipesBuildType = PurecipesBuildType.DEBUG

		override fun versionName(): String = currentVersionName

		override fun versionCode(): Long = 1L
	}
}
