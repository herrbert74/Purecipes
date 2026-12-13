package app.purecipes.recipepipeline.scrape

import app.purecipes.backend.db.Db
import app.purecipes.backend.feature.nutrition.ParsedIngredientLinesLoader
import app.purecipes.backend.feature.nutrition.RecipeNutritionService
import app.purecipes.recipepipeline.parse.ParseScrapedIngredientsTool
import app.purecipes.recipepipeline.staging.IngestionTarget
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
	val limitLabel = if (config.maxUrls > 0) " (max new imports=${config.maxUrls})" else ""
	println("Queued ${selected.size} filtered recipe URLs$limitLabel")

	val scraped = executeScrapeQueue(config, recipesDir, selected)
	println("Successfully scraped ${scraped.size} recipes")

	val importedRecipeIds = scraped.mapNotNull { (_, recipeId) -> recipeId }
	val duplicates = scraped.size - importedRecipeIds.size
	val targetLabel = if (config.target == IngestionTarget.STAGING) "staging (recipe_drafts)" else "direct (recipes)"
	println("Database import complete [$targetLabel]. Imported=${importedRecipeIds.size} Duplicates=$duplicates")

	if (config.target == IngestionTarget.DIRECT) {
		if (config.parseNlp) {
			parseIngredientsWithNlp(recipesDir, importedRecipeIds)
		}
		if (config.calculateNutrition) {
			calculateNutritionForRecipes(config, importedRecipeIds)
		}
	}
}

internal fun selectUrlsAfterPrecheck(
	config: Config,
	filtered: List<String>,
	findExistingUrls: (List<String>) -> Set<String> = { urls -> precheckExistingUrls(config, urls) },
): List<String> =
	if (config.precheckDb && !config.upsertExisting) {
		val existing = findExistingUrls(filtered)
		if (existing.isNotEmpty()) {
			println("Pre-check: skipping ${existing.size} URLs already in database")
		}
		filtered.filterNot { existing.contains(it) }
	} else {
		filtered
	}

private fun executeScrapeQueue(
	config: Config,
	recipesDir: File,
	initialUrls: List<String>,
): List<Pair<RecipeData, Int?>> {
	ensureSchema(config)
	return openConnection(config).use { dbConnection ->
		dbConnection.autoCommit = false
		drainScrapeQueue(
			initialUrls = initialUrls,
			maxUrls = config.maxUrls,
		) { url, processed, queue ->
			processQueueUrl(config, dbConnection, recipesDir, url, processed, queue)
		}
	}
}

internal fun drainScrapeQueue(
	initialUrls: List<String>,
	maxUrls: Int,
	processUrl: (url: String, processed: Set<String>, queue: ArrayDeque<String>) -> Pair<RecipeData, Int?>?,
): List<Pair<RecipeData, Int?>> {
	val queue = ArrayDeque(initialUrls)
	val processed = mutableSetOf<String>()
	val scraped = mutableListOf<Pair<RecipeData, Int?>>()
	var importedCount = 0
	while (queue.isNotEmpty() && !reachedMaxUrls(maxUrls, importedCount)) {
		val url = queue.removeFirst()
		if (processed.add(url)) {
			val result = processUrl(url, processed, queue)
			if (result != null) {
				scraped += result
				if (result.second != null) {
					importedCount++
				}
			}
		}
	}
	return scraped
}

private fun reachedMaxUrls(maxUrls: Int, importedCount: Int): Boolean {
	val reached = maxUrls > 0 && importedCount >= maxUrls
	if (reached) {
		println("Reached --max-urls limit ($maxUrls)")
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
): Pair<RecipeData, Int?>? {
	val recipe = scrapeRecipeWithPython(url)
	val result = if (recipe == null) {
		expandCollectionUrl(url, config.simpleScraperTimeoutSeconds, processed, queue)
		null
	} else {
		val dbId = when (config.target) {
			IngestionTarget.STAGING -> saveRecipeToDrafts(dbConnection, recipe, config.upsertExisting)
			IngestionTarget.DIRECT -> saveRecipe(dbConnection, recipe, config.upsertExisting, config.contentStatus)
		}
		persistScrapedRecipeFile(recipesDir, recipe, dbId, config.target)
		recipe to dbId
	}
	if (config.sleepMillis > 0) {
		Thread.sleep(config.sleepMillis)
	}
	return result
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

private fun persistScrapedRecipeFile(
	recipesDir: File,
	recipe: RecipeData,
	dbId: Int?,
	target: IngestionTarget,
) {
	if (dbId == null) {
		println("Duplicate in DB, skipped file: ${recipe.sourceUrl}")
		return
	}
	val siteName = runCatching {
		URI(recipe.sourceUrl).host?.removePrefix("www.")?.lowercase(Locale.getDefault())?.ifBlank { null }
	}.getOrNull() ?: "unknown"
	val siteDir = File(recipesDir, siteName).apply { mkdirs() }
	val slug = slugify(recipe.title).take(SLUG_MAX_LENGTH)
	val name = if (target == IngestionTarget.STAGING) {
		"draft-%05d-%s.json".format(dbId, slug)
	} else {
		"%05d-%s.json".format(dbId, slug)
	}
	val file = File(siteDir, name)
	file.writeText(json.encodeToString(JsonObject.serializer(), recipe.toJsonObject()))
	val idPrefix = if (target == IngestionTarget.STAGING) "draft" else "db"
	println("Saved [$idPrefix=$dbId]: ${file.path}")
}
