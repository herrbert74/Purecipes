package app.purecipes.recipepipeline.ai

import app.purecipes.backend.ai.recipe.DraftGenerationOutcome
import app.purecipes.backend.ai.recipe.RecipeDraftAiRepository
import app.purecipes.backend.ai.recipe.RecipeStepBatchExchangeService
import app.purecipes.backend.db.Db
import com.github.michaelbull.result.get
import com.github.michaelbull.result.getError
import java.nio.file.Path

private const val ARG_INPUT_PREFIX = "--input="
private const val ARG_MODEL_PREFIX = "--model="
private const val ARG_DRY_RUN = "--dry-run"
private const val DEFAULT_MODEL_LABEL = "antigravity"

internal data class ImportGeneratedStepsCliConfig(
	val inputPath: Path,
	val modelLabel: String,
	val dryRun: Boolean,
)

fun main(args: Array<String>) {
	val cli = parseImportGeneratedStepsCliConfig(args)
	val db = Db.create()
	val service = RecipeStepBatchExchangeService(
		repository = RecipeDraftAiRepository(db.dataSource),
	)
	val result = service.importGeneratedSteps(
		inputPath = cli.inputPath,
		defaultModel = cli.modelLabel,
		dryRun = cli.dryRun,
	)
	val summary = result.get() ?: error(result.getError() ?: "Import failed")
	val modeLabel = if (cli.dryRun) " (dry-run)" else ""
	println(
		"Import generated steps$modeLabel complete: " +
			"scanned=${summary.scannedCount}, " +
			"imported=${summary.generatedCount}, " +
			"failed=${summary.failedCount}, " +
			"warnings=${summary.warningCount}",
	)
	summary.results
		.filter { it.outcome == DraftGenerationOutcome.FAILED }
		.forEach { failed ->
			println("FAILED draft #${failed.draftId}: ${failed.errorMessage}")
		}
	summary.results
		.filter { it.warnings.isNotEmpty() }
		.forEach { item ->
			println("WARN draft #${item.draftId}: ${item.warnings.joinToString("; ") { it.message }}")
		}
}

internal fun parseImportGeneratedStepsCliConfig(args: Array<String>): ImportGeneratedStepsCliConfig {
	val inputPath = parseOptionalStringArg(args, ARG_INPUT_PREFIX)?.let(Path::of)
		?: error("Missing required --input=<path> argument")
	val modelLabel = parseOptionalStringArg(args, ARG_MODEL_PREFIX) ?: DEFAULT_MODEL_LABEL
	return ImportGeneratedStepsCliConfig(
		inputPath = inputPath,
		modelLabel = modelLabel,
		dryRun = hasFlag(args, ARG_DRY_RUN),
	)
}
