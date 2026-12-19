package app.purecipes.recipepipeline.ai

import app.purecipes.backend.ai.recipe.OpenSourceRecipeImageRepository
import app.purecipes.backend.ai.recipe.RecipeDraftAiRepository
import app.purecipes.backend.ai.recipe.RecipeImageClientFactory
import app.purecipes.backend.ai.recipe.RecipeImageGenerationService
import app.purecipes.backend.db.Db
import java.nio.file.Path

private const val DEFAULT_CALIBRATION_COUNT = 12
private const val ARG_DRY_RUN = "--dry-run"
private const val ARG_COUNT_PREFIX = "--count="
private const val ARG_PROVIDER_PREFIX = "--provider="
private const val ARG_OUTPUT_DIR_PREFIX = "--output-dir="
private const val ARG_MODEL_PREFIX = "--model="
private const val ARG_IMAGE_SIZE_PREFIX = "--image-size="
private const val ARG_ASPECT_RATIO_PREFIX = "--aspect-ratio="
private const val ARG_THINKING_LEVEL_PREFIX = "--thinking-level="

internal data class CalibrateImagesCliConfig(
	val outputDir: Path,
	val count: Int,
	val providerOverride: String?,
	val modelOverride: String?,
	val imageSizeOverride: String?,
	val aspectRatioOverride: String?,
	val thinkingLevelOverride: String?,
	val dryRun: Boolean,
)

fun main(args: Array<String>) {
	val cli = parseCalibrateImagesCliConfig(args)
	val provider = RecipeImageClientFactory.resolveProvider(providerOverride = cli.providerOverride)
	val imageClient = RecipeImageClientFactory.createFromEnvironment(
		provider = provider,
		imageModelOverride = cli.modelOverride,
		imageSizeOverride = cli.imageSizeOverride,
		imageAspectRatioOverride = cli.aspectRatioOverride,
		imageThinkingLevelOverride = cli.thinkingLevelOverride,
	)
	val db = Db.create()
	val service = RecipeImageGenerationService(
		draftRepository = RecipeDraftAiRepository(db.dataSource),
		openSourceRepository = OpenSourceRecipeImageRepository(db.dataSource),
		imageClient = imageClient,
	)
	println("Using image provider: ${provider.name}")

	val summary = service.generateCalibrationBatch(
		outputDir = cli.outputDir,
		count = cli.count,
		model = cli.modelOverride,
		dryRun = cli.dryRun,
	)
	val modeLabel = if (cli.dryRun) " (dry-run)" else ""
	println(
		"Image calibration batch$modeLabel complete: " +
			"selected=${summary.selectedCount}, " +
			"generated=${summary.generatedCount}, " +
			"failed=${summary.failedCount}, " +
			"outputDir=${summary.outputDir}",
	)
	summary.contactSheetPath?.let { path ->
		println("Contact sheet: $path")
	}
	summary.manifestPath?.let { path ->
		println("Manifest: $path")
	}
}

internal fun parseCalibrateImagesCliConfig(args: Array<String>): CalibrateImagesCliConfig {
	val outputDir = parseOptionalStringArg(args, ARG_OUTPUT_DIR_PREFIX)?.let(Path::of)
		?: Path.of(System.getProperty("user.dir"), "build", "image-calibration")
	val count = parseOptionalIntArg(args, ARG_COUNT_PREFIX) ?: DEFAULT_CALIBRATION_COUNT
	return CalibrateImagesCliConfig(
		outputDir = outputDir,
		count = count,
		providerOverride = parseOptionalStringArg(args, ARG_PROVIDER_PREFIX),
		modelOverride = parseOptionalStringArg(args, ARG_MODEL_PREFIX),
		imageSizeOverride = parseOptionalStringArg(args, ARG_IMAGE_SIZE_PREFIX),
		aspectRatioOverride = parseOptionalStringArg(args, ARG_ASPECT_RATIO_PREFIX),
		thinkingLevelOverride = parseOptionalStringArg(args, ARG_THINKING_LEVEL_PREFIX),
		dryRun = hasFlag(args, ARG_DRY_RUN),
	)
}
