package app.purecipes.recipepipeline.parse

import app.purecipes.backend.feature.nutrition.ParsedIngredientLinesLoader
import java.nio.file.Path

private data class ParseScrapedIngredientsConfig(
	val jsonDir: Path,
	val outputPath: Path,
	val minRecipeId: Int?,
	val maxRecipeId: Int?,
	val force: Boolean,
	val dryRun: Boolean,
)

private fun parseArgs(args: Array<String>): ParseScrapedIngredientsConfig {
	val home = System.getProperty("user.home").orEmpty()
	var jsonDir = Path.of(home, "Purecipes", "recipeoutput", "recipes")
	var outputPath = ParsedIngredientLinesLoader.resolveDefaultParsedLinesPath()
		?: Path.of("backend/data/ingredients/${ParsedIngredientLinesLoader.PARSED_LINES_FILE_NAME}")
	var minRecipeId: Int? = null
	var maxRecipeId: Int? = null
	var force = false
	var dryRun = false
	args.forEach { arg ->
		when {
			arg.startsWith("--json-dir=") -> jsonDir = Path.of(arg.substringAfter('='))
			arg.startsWith("--output=") -> outputPath = Path.of(arg.substringAfter('='))
			arg.startsWith("--min-recipe-id=") -> minRecipeId = arg.substringAfter('=').toIntOrNull()
			arg.startsWith("--max-recipe-id=") -> maxRecipeId = arg.substringAfter('=').toIntOrNull()
			arg == "--force" -> force = true
			arg == "--dry-run" -> dryRun = true
		}
	}
	return ParseScrapedIngredientsConfig(
		jsonDir = jsonDir,
		outputPath = outputPath,
		minRecipeId = minRecipeId,
		maxRecipeId = maxRecipeId,
		force = force,
		dryRun = dryRun,
	)
}

fun main(args: Array<String>) {
	val config = parseArgs(args)
	val summary = ParseScrapedIngredientsTool().parseFromJsonDirectory(
		jsonDir = config.jsonDir,
		outputPath = config.outputPath,
		minRecipeId = config.minRecipeId,
		maxRecipeId = config.maxRecipeId,
		force = config.force,
		dryRun = config.dryRun,
	)
	println(
		"Parsed scraped ingredients: files=${summary.scannedFiles}, " +
			"uniqueRawLines=${summary.totalUniqueRawLines}, " +
			"skippedCached=${summary.skippedCachedLines}, " +
			"newlyParsed=${summary.newlyParsedLines}, " +
			"skippedEmptyName=${summary.skippedEmptyNameLines}, " +
			"output=${summary.outputPath}",
	)
}
