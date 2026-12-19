package app.purecipes.recipepipeline.ai

import app.purecipes.backend.ai.recipe.DraftGenerationOutcome
import app.purecipes.backend.ai.recipe.ImageGenerationOptions
import app.purecipes.backend.ai.recipe.ImageGenerationTarget
import app.purecipes.backend.ai.recipe.LocalDirectoryImageStorage
import app.purecipes.backend.ai.recipe.OpenSourceRecipeImageRepository
import app.purecipes.backend.ai.recipe.RecipeDraftAiRepository
import app.purecipes.backend.ai.recipe.RecipeImageClientFactory
import app.purecipes.backend.ai.recipe.RecipeImageGenerationService
import app.purecipes.backend.db.Db
import java.nio.file.Path

private const val ARG_DRY_RUN = "--dry-run"
private const val ARG_REGENERATE = "--regenerate"
private const val ARG_TARGET_PREFIX = "--target="
private const val ARG_PROVIDER_PREFIX = "--provider="
private const val ARG_LIMIT_PREFIX = "--limit="
private const val ARG_DRAFT_ID_PREFIX = "--draft-id="
private const val ARG_RECIPE_ID_PREFIX = "--recipe-id="
private const val ARG_MODEL_PREFIX = "--model="
private const val ARG_IMAGE_SIZE_PREFIX = "--image-size="
private const val ARG_ASPECT_RATIO_PREFIX = "--aspect-ratio="
private const val ARG_THINKING_LEVEL_PREFIX = "--thinking-level="
private const val ARG_OUTPUT_DIR_PREFIX = "--output-dir="
private const val ARG_PUBLIC_BASE_URL_PREFIX = "--public-base-url="

internal data class ImageGenerationCliConfig(
	val options: ImageGenerationOptions,
	val providerOverride: String?,
	val imageSizeOverride: String?,
	val aspectRatioOverride: String?,
	val thinkingLevelOverride: String?,
	val outputDirOverride: Path?,
	val publicBaseUrlOverride: String?,
)

fun main(args: Array<String>) {
	val cli = parseImageGenerationCliConfig(args)
	val provider = RecipeImageClientFactory.resolveProvider(providerOverride = cli.providerOverride)
	val imageClient = RecipeImageClientFactory.createFromEnvironment(
		provider = provider,
		imageModelOverride = cli.options.model,
		imageSizeOverride = cli.imageSizeOverride,
		imageAspectRatioOverride = cli.aspectRatioOverride,
		imageThinkingLevelOverride = cli.thinkingLevelOverride,
	)
	val storage = LocalDirectoryImageStorage(
		uploadDirectory = cli.outputDirOverride ?: LocalDirectoryImageStorage.defaultUploadDirectory(),
		publicBaseUrl = cli.publicBaseUrlOverride ?: LocalDirectoryImageStorage.defaultPublicBaseUrl(),
	)
	val db = Db.create()
	val service = RecipeImageGenerationService(
		draftRepository = RecipeDraftAiRepository(db.dataSource),
		openSourceRepository = OpenSourceRecipeImageRepository(db.dataSource),
		imageClient = imageClient,
		imageStorage = storage,
	)
	println("Using image provider: ${provider.name}")

	val summary = service.generateBatch(cli.options)
	val modeLabel = if (cli.options.dryRun) " (dry-run)" else ""
	println(
		"Generate recipe images$modeLabel [${cli.options.target.name}] complete: " +
			"scanned=${summary.scannedCount}, " +
			"generated=${summary.generatedCount}, " +
			"skipped=${summary.skippedCount}, " +
			"failed=${summary.failedCount}",
	)
	summary.results
		.filter { it.outcome == DraftGenerationOutcome.FAILED }
		.forEach { failed ->
			println("FAILED #${failed.id} (${failed.title}): ${failed.errorMessage}")
		}
}

internal fun parseImageGenerationCliConfig(args: Array<String>): ImageGenerationCliConfig {
	val rawTarget = parseOptionalStringArg(args, ARG_TARGET_PREFIX)
	val target = if (rawTarget == null) {
		ImageGenerationTarget.STAGING_DRAFTS
	} else {
		ImageGenerationTarget.parseOrNull(rawTarget)
			?: error("Invalid --target=$rawTarget (expected drafts or open-source)")
	}
	val options = ImageGenerationOptions(
		target = target,
		limit = parseOptionalIntArg(args, ARG_LIMIT_PREFIX),
		regenerate = hasFlag(args, ARG_REGENERATE),
		dryRun = hasFlag(args, ARG_DRY_RUN),
		model = parseOptionalStringArg(args, ARG_MODEL_PREFIX),
		draftId = parseOptionalIntArg(args, ARG_DRAFT_ID_PREFIX),
		recipeId = parseOptionalIntArg(args, ARG_RECIPE_ID_PREFIX),
	)
	return ImageGenerationCliConfig(
		options = options,
		providerOverride = parseOptionalStringArg(args, ARG_PROVIDER_PREFIX),
		imageSizeOverride = parseOptionalStringArg(args, ARG_IMAGE_SIZE_PREFIX),
		aspectRatioOverride = parseOptionalStringArg(args, ARG_ASPECT_RATIO_PREFIX),
		thinkingLevelOverride = parseOptionalStringArg(args, ARG_THINKING_LEVEL_PREFIX),
		outputDirOverride = parseOptionalStringArg(args, ARG_OUTPUT_DIR_PREFIX)?.let(Path::of),
		publicBaseUrlOverride = parseOptionalStringArg(args, ARG_PUBLIC_BASE_URL_PREFIX),
	)
}
