package app.purecipes.recipepipeline.staging

import app.purecipes.backend.db.Db

private const val ARG_DRY_RUN = "--dry-run"
private const val ARG_LIMIT_PREFIX = "--limit="
private const val ARG_MIN_RECIPE_ID_PREFIX = "--min-recipe-id="
private const val ARG_MAX_RECIPE_ID_PREFIX = "--max-recipe-id="

fun main(args: Array<String>) {
	val dryRun = args.contains(ARG_DRY_RUN)
	val limit = parseOptionalIntArg(args, ARG_LIMIT_PREFIX)
	val minRecipeId = parseOptionalIntArg(args, ARG_MIN_RECIPE_ID_PREFIX)
	val maxRecipeId = parseOptionalIntArg(args, ARG_MAX_RECIPE_ID_PREFIX)

	val summary = SeedRecipeDraftsTool(Db.create().dataSource).seedLegacyRecipes(
		SeedRecipeDraftsOptions(
			dryRun = dryRun,
			limit = limit,
			minRecipeId = minRecipeId,
			maxRecipeId = maxRecipeId,
		),
	)
	val modeLabel = if (dryRun) " (dry-run)" else ""
	println(
		"Seed recipe drafts$modeLabel complete: " +
			"scannedLegacy=${summary.scannedLegacyRecipes}, " +
			"seeded=${summary.seededCount}, " +
			"skippedExisting=${summary.skippedExistingCount}",
	)
}

private fun parseOptionalIntArg(args: Array<String>, prefix: String): Int? {
	val raw = args.firstOrNull { it.startsWith(prefix) }?.removePrefix(prefix)?.trim() ?: return null
	return raw.toIntOrNull() ?: error("Invalid integer for $prefix: $raw")
}
