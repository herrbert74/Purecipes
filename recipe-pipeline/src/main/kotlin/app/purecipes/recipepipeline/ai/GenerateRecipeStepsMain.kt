package app.purecipes.recipepipeline.ai

import app.purecipes.backend.ai.gemini.GeminiConfig
import app.purecipes.backend.ai.gemini.HttpGeminiApiClient
import app.purecipes.backend.ai.recipe.DraftGenerationOutcome
import app.purecipes.backend.ai.recipe.RecipeDraftAiRepository
import app.purecipes.backend.ai.recipe.RecipeStepGenerationService
import app.purecipes.backend.ai.recipe.StepGenerationOptions
import app.purecipes.backend.db.Db

private const val ARG_DRY_RUN = "--dry-run"
private const val ARG_REGENERATE = "--regenerate"
private const val ARG_BATCH_API = "--batch-api"
private const val ARG_LIMIT_PREFIX = "--limit="
private const val ARG_DRAFT_ID_PREFIX = "--draft-id="
private const val ARG_MODEL_PREFIX = "--model="

fun main(args: Array<String>) {
	val options = parseStepGenerationOptions(args)
	val config = GeminiConfig.fromEnvironment(textModelOverride = options.model)
	val db = Db.create()
	val service = RecipeStepGenerationService(
		repository = RecipeDraftAiRepository(db.dataSource),
		geminiClient = HttpGeminiApiClient(config),
	)

	val summary = service.generateBatch(options)
	val modeLabel = buildString {
		if (options.dryRun) append(" (dry-run)")
		if (options.useBatchApi) append(" [batch-api]")
	}
	println(
		"Generate recipe steps$modeLabel complete: " +
			"scanned=${summary.scannedCount}, " +
			"generated=${summary.generatedCount}, " +
			"skipped=${summary.skippedCount}, " +
			"failed=${summary.failedCount}, " +
			"warnings=${summary.warningCount}",
	)
	summary.batchJobName?.let { jobName ->
		println("Batch job: $jobName")
	}
	summary.results
		.filter { it.outcome == DraftGenerationOutcome.FAILED }
		.forEach { failed ->
			println("FAILED draft #${failed.draftId}: ${failed.errorMessage}")
		}
}

internal fun parseStepGenerationOptions(args: Array<String>): StepGenerationOptions =
	StepGenerationOptions(
		limit = parseOptionalIntArg(args, ARG_LIMIT_PREFIX),
		regenerate = hasFlag(args, ARG_REGENERATE),
		dryRun = hasFlag(args, ARG_DRY_RUN),
		useBatchApi = hasFlag(args, ARG_BATCH_API),
		model = parseOptionalStringArg(args, ARG_MODEL_PREFIX),
		draftId = parseOptionalIntArg(args, ARG_DRAFT_ID_PREFIX),
	)
