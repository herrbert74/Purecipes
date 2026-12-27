package app.purecipes.recipepipeline.ai

import app.purecipes.backend.ai.recipe.RecipeDraftAiRepository
import app.purecipes.backend.ai.recipe.RecipeStepBatchExchangeService
import app.purecipes.backend.db.Db
import java.nio.file.Path

private const val ARG_OUTPUT_PREFIX = "--output="
private const val ARG_LIMIT_PREFIX = "--limit="
private const val ARG_DRAFT_ID_PREFIX = "--draft-id="
private const val ARG_REGENERATE = "--regenerate"
private const val DEFAULT_EXPORT_FILE = "build/step-prompts/batch.json"

internal data class ExportStepPromptsCliConfig(
	val outputPath: Path,
	val limit: Int?,
	val draftId: Int?,
	val regenerate: Boolean,
)

fun main(args: Array<String>) {
	val cli = parseExportStepPromptsCliConfig(args)
	val db = Db.create()
	val service = RecipeStepBatchExchangeService(
		repository = RecipeDraftAiRepository(db.dataSource),
	)
	val summary = service.exportStepPrompts(
		outputPath = cli.outputPath,
		limit = cli.limit,
		regenerate = cli.regenerate,
		draftId = cli.draftId,
	)
	println("Export complete: count=${summary.exportedCount}, output=${summary.outputPath}")
}

internal fun parseExportStepPromptsCliConfig(args: Array<String>): ExportStepPromptsCliConfig {
	val outputPath = parseOptionalStringArg(args, ARG_OUTPUT_PREFIX)?.let(Path::of)
		?: Path.of(System.getProperty("user.dir"), DEFAULT_EXPORT_FILE)
	return ExportStepPromptsCliConfig(
		outputPath = outputPath,
		limit = parseOptionalIntArg(args, ARG_LIMIT_PREFIX),
		draftId = parseOptionalIntArg(args, ARG_DRAFT_ID_PREFIX),
		regenerate = hasFlag(args, ARG_REGENERATE),
	)
}
