package app.purecipes.feature.review.data.datasource

import io.kotest.matchers.shouldBe
import kotlin.random.Random
import kotlin.test.Test

class ReviewLocalDataSourceTest {

	@Test
	fun `review counters start at zero`() {
		val dataSource = ReviewLocalDataSource(
			cookCountKey = uniqueKey("count"),
			cookbookCountKey = uniqueKey("cookbooks"),
			favoriteCountKey = uniqueKey("favorites"),
			promptedVersionKey = uniqueKey("version"),
		)

		dataSource.completedCookCount() shouldBe 0
		dataSource.createdCookbookCount() shouldBe 0
		dataSource.addedFavoriteCount() shouldBe 0
		dataSource.lastPromptedVersion() shouldBe null
	}

	@Test
	fun `review counters and prompted version are visible to other datasource instances`() {
		val cookCountKey = uniqueKey("count")
		val cookbookCountKey = uniqueKey("cookbooks")
		val favoriteCountKey = uniqueKey("favorites")
		val promptedVersionKey = uniqueKey("version")
		val firstDataSource = ReviewLocalDataSource(
			cookCountKey = cookCountKey,
			cookbookCountKey = cookbookCountKey,
			favoriteCountKey = favoriteCountKey,
			promptedVersionKey = promptedVersionKey,
		)
		val secondDataSource = ReviewLocalDataSource(
			cookCountKey = cookCountKey,
			cookbookCountKey = cookbookCountKey,
			favoriteCountKey = favoriteCountKey,
			promptedVersionKey = promptedVersionKey,
		)

		firstDataSource.setCompletedCookCount(5)
		firstDataSource.setCreatedCookbookCount(2)
		firstDataSource.setAddedFavoriteCount(5)
		firstDataSource.setLastPromptedVersion("0.19.0")

		secondDataSource.completedCookCount() shouldBe 5
		secondDataSource.createdCookbookCount() shouldBe 2
		secondDataSource.addedFavoriteCount() shouldBe 5
		secondDataSource.lastPromptedVersion() shouldBe "0.19.0"
	}

	private fun uniqueKey(suffix: String): String = "review.test.$suffix.${Random.nextInt()}"
}
