package app.purecipes.recipepipeline.release

import app.purecipes.backend.db.Db
import app.purecipes.backend.db.RecipeContentStatus
import app.purecipes.recipepipeline.parse.IngredientDataRebuilder
import app.purecipes.recipepipeline.staging.IngestionTarget
import java.nio.file.Path

private const val ARG_JSON_DIR_PREFIX = "--json-dir="
private const val ARG_TARGET_PREFIX = "--target="
private const val ARG_CONTENT_STATUS_PREFIX = "--content-status="
private const val ARG_UPSERT_EXISTING = "--upsert-existing"
private const val ARG_CALCULATE_NUTRITION = "--calculate-nutrition"

fun main(args: Array<String>) {
	val explicitJsonDir = args.firstOrNull { it.startsWith(ARG_JSON_DIR_PREFIX) }
		?.removePrefix(ARG_JSON_DIR_PREFIX)
		?.takeIf(String::isNotBlank)
	val target = parseTargetArg(args)
	val contentStatus = parseContentStatusArg(args)
	val upsertExisting = args.contains(ARG_UPSERT_EXISTING)
	val calculateNutrition = args.contains(ARG_CALCULATE_NUTRITION)

	val jsonDir = explicitJsonDir?.let(::expandHomePath)
		?: IngredientDataRebuilder.defaultJsonArchiveDir()
		?: error("JSON archive directory not found. Pass --json-dir=<path> or -PimportJson.dir=<path>.")

	val importer = ScrapedRecipeJsonImporter(Db.create().dataSource)
	val summary = importer.importDirectory(
		jsonArchiveDir = jsonDir,
		upsertExisting = upsertExisting,
		calculateImportedNutrition = calculateNutrition,
		target = target,
		contentStatus = contentStatus,
	)

	val targetLabel = if (target == IngestionTarget.STAGING) "staging (recipe_drafts)" else "direct (recipes)"
	println(
		"Scraped JSON import [$targetLabel] complete: " +
			"files=${summary.totalFileCount}, " +
			"imported=${summary.importedCount}, " +
			"skippedExisting=${summary.skippedExistingCount}, " +
			"errors=${summary.errorCount}",
	)
}

private fun parseTargetArg(args: Array<String>): IngestionTarget {
	val raw = args.firstOrNull { it.startsWith(ARG_TARGET_PREFIX) }
		?.removePrefix(ARG_TARGET_PREFIX)
		?.takeIf(String::isNotBlank)
		?: return IngestionTarget.DIRECT
	return IngestionTarget.parseOrNull(raw) ?: error("Invalid --target value: $raw (expected direct or staging)")
}

private fun parseContentStatusArg(args: Array<String>): RecipeContentStatus {
	val raw = args.firstOrNull { it.startsWith(ARG_CONTENT_STATUS_PREFIX) }
		?.removePrefix(ARG_CONTENT_STATUS_PREFIX)
		?.takeIf(String::isNotBlank)
		?: return RecipeContentStatus.LEGACY_SCRAPED
	return RecipeContentStatus.parseOrNull(raw)
		?: error("Invalid --content-status value: $raw (expected ${RecipeContentStatus.entries.joinToString()})")
}

private fun expandHomePath(rawPath: String): Path {
	if (!rawPath.startsWith("~/")) {
		return Path.of(rawPath)
	}
	val userHome = System.getProperty("user.home").orEmpty()
	return Path.of(userHome, rawPath.removePrefix("~/"))
}
