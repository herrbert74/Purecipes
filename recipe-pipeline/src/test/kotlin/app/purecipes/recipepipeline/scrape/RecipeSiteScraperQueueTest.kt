package app.purecipes.recipepipeline.scrape

import app.purecipes.backend.db.RecipeContentStatus
import app.purecipes.recipepipeline.staging.IngestionTarget
import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.shouldBe
import kotlin.test.Test

class RecipeSiteScraperQueueTest {

	@Test
	fun `duplicates do not count towards max urls limit`() {
		val urls = listOf(
			"https://example.com/recipe/dup-1",
			"https://example.com/recipe/new-1",
			"https://example.com/recipe/dup-2",
			"https://example.com/recipe/new-2",
			"https://example.com/recipe/new-3",
		)
		val dbIdsByUrl = mapOf(
			"https://example.com/recipe/dup-1" to null,
			"https://example.com/recipe/new-1" to 101,
			"https://example.com/recipe/dup-2" to null,
			"https://example.com/recipe/new-2" to 102,
			"https://example.com/recipe/new-3" to 103,
		)
		val visited = mutableListOf<String>()

		val results = drainScrapeQueue(initialUrls = urls, maxUrls = 2) { url, _, _ ->
			visited += url
			dummyRecipe(url) to dbIdsByUrl[url]
		}

		visited shouldContainExactly urls.take(4)
		results.mapNotNull { (_, id) -> id } shouldContainExactly listOf(101, 102)
		results.count { (_, id) -> id == null } shouldBe 2
	}

	@Test
	fun `selectUrlsAfterPrecheck does not truncate candidates to maxUrls`() {
		val config = parseOptions(
			arrayOf("allrecipes", "/tmp/out", "--max-urls", "2"),
		)
		val filtered = listOf(
			"https://example.com/recipe/1",
			"https://example.com/recipe/2",
			"https://example.com/recipe/3",
			"https://example.com/recipe/4",
		)

		val selected = selectUrlsAfterPrecheck(
			config = config,
			filtered = filtered,
			findExistingUrls = { setOf("https://example.com/recipe/2") },
		)

		selected shouldContainExactly listOf(
			"https://example.com/recipe/1",
			"https://example.com/recipe/3",
			"https://example.com/recipe/4",
		)
	}

	@Test
	fun `parseOptions defaults to staging target and supports direct open source override`() {
		val defaultConfig = parseOptions(arrayOf("allrecipes", "/tmp/out"))
		defaultConfig.target shouldBe IngestionTarget.STAGING
		defaultConfig.contentStatus shouldBe RecipeContentStatus.LEGACY_SCRAPED

		val directConfig = parseOptions(
			arrayOf(
				"allrecipes",
				"/tmp/out",
				"--target",
				"direct",
				"--content-status",
				"OPEN_SOURCE",
			),
		)
		directConfig.target shouldBe IngestionTarget.DIRECT
		directConfig.contentStatus shouldBe RecipeContentStatus.OPEN_SOURCE
	}

	private fun dummyRecipe(url: String): RecipeData = RecipeData(
		title = "Recipe $url",
		ingredientGroups = emptyList(),
		instructionList = listOf("Mix and bake."),
		instructions = "Mix and bake.",
		totalTime = null,
		prepTime = null,
		cookTime = null,
		yields = null,
		image = null,
		nutrients = emptyMap(),
		language = "en",
		cuisine = null,
		category = null,
		links = emptyMap(),
		sourceUrl = url,
	)
}
