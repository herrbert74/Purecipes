package app.purecipes.recipepipeline.release

import app.purecipes.backend.db.Db
import app.purecipes.backend.db.RecipeContentStatus
import java.nio.file.Path

private const val ARG_SOURCE_URL_PREFIX = "--source-url="
private const val ARG_SOURCE_USER_PREFIX = "--source-user="
private const val ARG_SOURCE_PASSWORD_PREFIX = "--source-password="
private const val ARG_STATUSES_PREFIX = "--statuses="
private const val ARG_RECIPE_IDS_PREFIX = "--recipe-ids="
private const val ARG_PUBLIC_BASE_URL_PREFIX = "--public-base-url="
private const val ARG_IMAGE_MANIFEST_PREFIX = "--image-manifest="
private const val ARG_SKIP_NUTRITION = "--skip-nutrition"
private const val ARG_DRY_RUN = "--dry-run"
private const val DEFAULT_LOCAL_DB_URL = "jdbc:postgresql://localhost:5432/purecipes"
private const val DEFAULT_LOCAL_DB_USER = "postgres"
private const val DEFAULT_LOCAL_DB_PASSWORD = "postgres"

private data class SyncApprovedRecipesCliConfig(
	val sourceUrl: String,
	val sourceUser: String,
	val sourcePassword: String,
	val targetUrl: String,
	val options: ApprovedRecipeSyncOptions,
)

fun main(args: Array<String>) {
	val config = parseSyncCliConfig(args)
	if (config.sourceUrl == config.targetUrl && !config.options.dryRun) {
		error(
			"Source and target database URLs are identical (${config.targetUrl}). " +
				"Set PURECIPES_DB_URL to the target (for example release tunnel) database.",
		)
	}

	val sourceDb = Db.create(
		url = config.sourceUrl,
		user = config.sourceUser,
		password = config.sourcePassword,
	)
	val targetDb = Db.create()
	val dryRunLabel = if (config.options.dryRun) " (dry run)" else ""
	val statusLabel = config.options.statuses.joinToString(",") { it.name }
	println("Syncing approved recipes$dryRunLabel ($statusLabel) from ${config.sourceUrl} to ${config.targetUrl}")

	val summary = ApprovedRecipeSyncer(
		sourceDataSource = sourceDb.dataSource,
		targetDataSource = targetDb.dataSource,
	).sync(config.options)

	printSyncSummary(summary, config.options.imageManifestPath)
}

private fun parseSyncCliConfig(args: Array<String>): SyncApprovedRecipesCliConfig {
	val sourceUrl = readSyncPrefixArg(args, ARG_SOURCE_URL_PREFIX)
		?: System.getenv("PURECIPES_SOURCE_DB_URL")
		?: DEFAULT_LOCAL_DB_URL
	val sourceUser = readSyncPrefixArg(args, ARG_SOURCE_USER_PREFIX)
		?: System.getenv("PURECIPES_SOURCE_DB_USER")
		?: DEFAULT_LOCAL_DB_USER
	val sourcePassword = readSyncPrefixArg(args, ARG_SOURCE_PASSWORD_PREFIX)
		?: System.getenv("PURECIPES_SOURCE_DB_PASSWORD")
		?: DEFAULT_LOCAL_DB_PASSWORD
	val targetUrl = System.getenv("PURECIPES_DB_URL") ?: DEFAULT_LOCAL_DB_URL
	val publicBaseUrl = readSyncPrefixArg(args, ARG_PUBLIC_BASE_URL_PREFIX)
		?: System.getenv("PURECIPES_IMAGE_BASE_URL")
		?: System.getenv("PURECIPES_PUBLIC_BASE_URL")
	val options = ApprovedRecipeSyncOptions(
		statuses = parseStatusesArg(readSyncPrefixArg(args, ARG_STATUSES_PREFIX)),
		recipeIds = parseRecipeIdsArg(readSyncPrefixArg(args, ARG_RECIPE_IDS_PREFIX)),
		publicBaseUrl = publicBaseUrl,
		dryRun = args.contains(ARG_DRY_RUN),
		calculateNutrition = !args.contains(ARG_SKIP_NUTRITION),
		imageManifestPath = readSyncPrefixArg(args, ARG_IMAGE_MANIFEST_PREFIX)?.let(Path::of),
	)
	return SyncApprovedRecipesCliConfig(
		sourceUrl = sourceUrl,
		sourceUser = sourceUser,
		sourcePassword = sourcePassword,
		targetUrl = targetUrl,
		options = options,
	)
}

private fun printSyncSummary(summary: ApprovedRecipeSyncSummary, imageManifestPath: Path?) {
	println(
		"Approved recipe sync complete: scanned=${summary.scannedCount} " +
			"(+${summary.insertedCount} inserted, ~${summary.updatedCount} updated), " +
			"referencedImages=${summary.referencedImageFiles.size}",
	)
	if (imageManifestPath != null && summary.referencedImageFiles.isNotEmpty()) {
		println("Image manifest written to $imageManifestPath")
		val rsyncCommand = """rsync -av --files-from="$imageManifestPath" backend/uploads/recipes/ """ +
			""""${'$'}{PURECIPES_VPS_SSH_TARGET}:${'$'}{PURECIPES_VPS_UPLOAD_DIR:-/var/www/uploads/recipes}/""""
		println("Upload approved images with: $rsyncCommand")
	}
}

private fun readSyncPrefixArg(args: Array<String>, prefix: String): String? =
	args.firstOrNull { it.startsWith(prefix) }
		?.removePrefix(prefix)
		?.takeIf(String::isNotBlank)

private fun parseStatusesArg(raw: String?): Set<RecipeContentStatus> {
	if (raw.isNullOrBlank()) {
		return setOf(RecipeContentStatus.APPROVED, RecipeContentStatus.OPEN_SOURCE)
	}
	return raw.split(",")
		.mapNotNull { token -> RecipeContentStatus.parseOrNull(token) }
		.toSet()
		.ifEmpty { error("No valid content statuses in --statuses=$raw") }
}

private fun parseRecipeIdsArg(raw: String?): Set<Int> {
	if (raw.isNullOrBlank()) {
		return emptySet()
	}
	return raw.split(",")
		.mapNotNull { token -> token.trim().toIntOrNull() }
		.toSet()
}
