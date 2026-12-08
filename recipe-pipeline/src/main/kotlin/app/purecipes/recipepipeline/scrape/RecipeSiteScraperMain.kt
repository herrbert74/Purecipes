package app.purecipes.recipepipeline.scrape

import app.purecipes.backend.db.Db
import app.purecipes.backend.feature.nutrition.ParsedIngredientLinesLoader
import app.purecipes.backend.feature.nutrition.RecipeNutritionService
import app.purecipes.recipepipeline.parse.ParseScrapedIngredientsTool
import kotlinx.serialization.json.JsonObject
import java.io.File
import java.net.URI
import java.nio.file.Path
import java.util.Locale

private const val SLUG_MAX_LENGTH = 100

fun parseIngredientsWithNlp(recipesDir: File, recipeIds: List<Int>) {
	if (recipeIds.isEmpty()) {
		return
	}
	val outputPath = ParsedIngredientLinesLoader.resolveDefaultParsedLinesPath()
		?: Path.of("backend/data/ingredients/${ParsedIngredientLinesLoader.PARSED_LINES_FILE_NAME}")
	val summary = ParseScrapedIngredientsTool().parseFromJsonDirectory(
		jsonDir = recipesDir.toPath(),
		outputPath = outputPath,
		minRecipeId = recipeIds.min(),
		maxRecipeId = recipeIds.max(),
	)
	println(
		"Parsed scraped ingredients via NLP: files=${summary.scannedFiles}, " +
			"newlyParsed=${summary.newlyParsedLines}, skippedCached=${summary.skippedCachedLines}",
	)
}

fun calculateNutritionForRecipes(config: Config, recipeIds: List<Int>) {
	if (recipeIds.isEmpty()) {
		return
	}
	println("Calculating nutrition for ${recipeIds.size} imported recipes...")
	val db = Db.create(
		url = buildJdbcUrl(config),
		user = config.dbUser ?: "postgres",
		password = config.dbPassword ?: "postgres",
	)
	RecipeNutritionService(db.dataSource).calculateAndPersistRecipeIds(recipeIds)
}

fun main(args: Array<String>) {
	val config = parseOptions(args)
	val outputRoot = File(expandPath(config.outputDir)).apply { mkdirs() }
	if (config.mode == "json") {
		println("Import mode: reading JSON files from ${outputRoot.path} into database")
		importJsonFilesToDb(config, outputRoot)
	} else {
		val recipesDir = File(outputRoot, "recipes").apply { mkdirs() }
		runWebScrapeMode(config, recipesDir)
	}
}

private fun runWebScrapeMode(config: Config, recipesDir: File) {
	val websiteUrl = normalizeWebsite(config.website)
	println("Discovering URLs from $websiteUrl")
	val discovered = extractUrls(config, websiteUrl)
	println("Discovered ${discovered.size} candidate URLs")
	val filtered = filterRecipeUrls(discovered, websiteUrl, config.recipeUrlPattern)
	println("Filtered to ${filtered.size} recipe URLs after host/pattern filtering")
	val selected = selectUrlsAfterPrecheck(config, filtered)
	println("Processing ${selected.size} filtered recipe URLs")

	val scraped = executeScrapeQueue(config, recipesDir, selected)
	println("Successfully scraped ${scraped.size} recipes")

	val importedRecipeIds = scraped.mapNotNull { (_, recipeId) -> recipeId }
	val duplicates = scraped.size - importedRecipeIds.size
	println("Database import complete. Imported=${importedRecipeIds.size} Duplicates=$duplicates")

	if (config.parseNlp) {
		parseIngredientsWithNlp(recipesDir, importedRecipeIds)
	}
	if (config.calculateNutrition) {
		calculateNutritionForRecipes(config, importedRecipeIds)
	}
}

private fun selectUrlsAfterPrecheck(config: Config, filtered: List<String>): List<String> {
	val candidates = if (config.precheckDb && !config.upsertExisting) {
		val existing = precheckExistingUrls(config, filtered)
		if (existing.isNotEmpty()) {
			println("Pre-check: skipping ${existing.size} URLs already in database")
		}
		filtered.filterNot { existing.contains(it) }
	} else {
		filtered
	}
	return if (config.maxUrls > 0) candidates.take(config.maxUrls) else candidates
}

private fun executeScrapeQueue(
	config: Config,
	recipesDir: File,
	initialUrls: List<String>,
): List<Pair<RecipeData, Int?>> {
	val queue = ArrayDeque(initialUrls)
	val processed = mutableSetOf<String>()
	val scraped = mutableListOf<Pair<RecipeData, Int?>>()
	ensureSchema(config)
	openConnection(config).use { dbConnection ->
		dbConnection.autoCommit = false
		while (queue.isNotEmpty() && !reachedMaxUrls(config, scraped.size)) {
			val url = queue.removeFirst()
			if (processed.add(url)) {
				processQueueUrl(config, dbConnection, recipesDir, url, processed, queue, scraped)
			}
		}
	}
	return scraped
}

private fun reachedMaxUrls(config: Config, scrapedCount: Int): Boolean {
	val reached = config.maxUrls > 0 && scrapedCount >= config.maxUrls
	if (reached) {
		println("Reached --max-urls limit (${config.maxUrls})")
	}
	return reached
}

private fun processQueueUrl(
	config: Config,
	dbConnection: java.sql.Connection,
	recipesDir: File,
	url: String,
	processed: Set<String>,
	queue: ArrayDeque<String>,
	scraped: MutableList<Pair<RecipeData, Int?>>,
) {
	val recipe = scrapeRecipeWithPython(url)
	if (recipe == null) {
		expandCollectionUrl(url, config.simpleScraperTimeoutSeconds, processed, queue)
	} else {
		val dbId = saveRecipe(dbConnection, recipe, config.upsertExisting)
		scraped += (recipe to dbId)
		persistScrapedRecipeFile(recipesDir, recipe, dbId)
	}
	if (config.sleepMillis > 0) {
		Thread.sleep(config.sleepMillis)
	}
}

private fun expandCollectionUrl(
	url: String,
	timeoutSeconds: Long,
	processed: Set<String>,
	queue: ArrayDeque<String>,
) {
	val extraLinks = extractRecipeLinksFromCollectionPage(url, timeoutSeconds)
		.filterNot { processed.contains(it) }
	if (extraLinks.isNotEmpty()) {
		println("Expanded listing URL -> found ${extraLinks.size} recipe links: $url")
		extraLinks.forEach(queue::addLast)
	} else {
		println("Skipped: $url")
	}
}

private fun persistScrapedRecipeFile(recipesDir: File, recipe: RecipeData, dbId: Int?) {
	if (dbId == null) {
		println("Duplicate in DB, skipped file: ${recipe.sourceUrl}")
		return
	}
	val siteName = runCatching {
		URI(recipe.sourceUrl).host?.removePrefix("www.")?.lowercase(Locale.getDefault())?.ifBlank { null }
	}.getOrNull() ?: "unknown"
	val siteDir = File(recipesDir, siteName).apply { mkdirs() }
	val name = "%05d-%s.json".format(dbId, slugify(recipe.title).take(SLUG_MAX_LENGTH))
	val file = File(siteDir, name)
	file.writeText(json.encodeToString(JsonObject.serializer(), recipe.toJsonObject()))
	println("Saved [db=$dbId]: ${file.path}")
}
