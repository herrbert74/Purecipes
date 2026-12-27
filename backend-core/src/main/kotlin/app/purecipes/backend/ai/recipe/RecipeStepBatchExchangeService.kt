package app.purecipes.backend.ai.recipe

import com.github.michaelbull.result.Err
import com.github.michaelbull.result.Ok
import com.github.michaelbull.result.Result
import com.github.michaelbull.result.get
import com.github.michaelbull.result.getError
import com.github.michaelbull.result.mapError
import com.github.michaelbull.result.runCatching
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import java.nio.file.Files
import java.nio.file.Path

private const val DEFAULT_OFFLINE_MODEL_LABEL = "antigravity"
private val superfluousGroupNames = setOf("ingredients", "ingredient list")

@Serializable
data class ExportedStepPromptItem(
	val draftId: Int,
	val rawTitle: String,
	val factualPrompt: String,
)

@Serializable
data class ExportedStepPromptBatch(
	val systemInstruction: String,
	val items: List<ExportedStepPromptItem>,
)

@Serializable
data class ImportedGeneratedStepItem(
	val draftId: Int,
	val content: StandardizedRecipeContent,
	val model: String? = null,
)

@Serializable
private data class ImportedGeneratedStepBatch(
	val items: List<ImportedGeneratedStepItem>,
)

data class StepPromptExportSummary(
	val exportedCount: Int,
	val outputPath: String,
)

internal fun normalizeStandardizedContent(raw: StandardizedRecipeContent): StandardizedRecipeContent =
	raw.copy(
		title = raw.title.trim(),
		description = raw.description.trim(),
		ingredientGroups = normalizeIngredientGroups(raw.ingredientGroups),
		steps = raw.steps.map { step -> RecipeUnitNormalizer.normalize(step) }.filter(String::isNotBlank),
		imageBrief = normalizeImageBrief(raw.imageBrief),
	)

private fun normalizeIngredientGroups(groups: List<DraftIngredientGroup>): List<DraftIngredientGroup> =
	groups.mapNotNull { group ->
		val normalizedItems = group.ingredients.mapNotNull { item ->
			val text = RecipeUnitNormalizer.normalize(item.text)
			if (text.isBlank()) {
				null
			} else {
				item.copy(
					text = text,
					requirement = item.requirement.trim().ifBlank { "REQUIRED" }.uppercase(),
				)
			}
		}
		if (normalizedItems.isEmpty()) {
			null
		} else {
			val trimmedName = group.name.trim()
			val cleanedName = if (trimmedName.lowercase() in superfluousGroupNames) "" else trimmedName
			group.copy(name = cleanedName, ingredients = normalizedItems)
		}
	}

private fun normalizeImageBrief(brief: RecipeImageBrief?): RecipeImageBrief? {
	if (brief == null) return null
	val normalized = RecipeImageBrief(
		heroIngredients = brief.heroIngredients.map(String::trim).filter(String::isNotBlank).distinct(),
		platingNotes = brief.platingNotes.trim(),
		portionScale = brief.portionScale.trim(),
	)
	return normalized.takeIf(RecipeImageBrief::isNotBlank)
}

class RecipeStepBatchExchangeService(
	private val repository: RecipeDraftAiRepository,
	private val logger: (String) -> Unit = ::println,
) {

	private val prettyJson = Json {
		ignoreUnknownKeys = true
		prettyPrint = true
	}

	fun exportStepPrompts(
		outputPath: Path,
		limit: Int? = null,
		regenerate: Boolean = false,
		draftId: Int? = null,
	): StepPromptExportSummary {
		val drafts = if (draftId != null) {
			listOfNotNull(repository.findById(draftId))
		} else {
			repository.findDraftsForStepGeneration(limit = limit, regenerate = regenerate)
		}
		val systemInstruction = drafts.firstOrNull()
			?.let { draft -> RecipeStepPromptBuilder.buildRequest(draft).systemInstruction }
			.orEmpty()
		val batch = ExportedStepPromptBatch(
			systemInstruction = systemInstruction,
			items = drafts.map { draft ->
				ExportedStepPromptItem(
					draftId = draft.id,
					rawTitle = draft.rawTitle,
					factualPrompt = RecipeStepPromptBuilder.buildFactualSkeletonPrompt(draft),
				)
			},
		)
		outputPath.parent?.let(Files::createDirectories)
		val encoded = prettyJson.encodeToString(ExportedStepPromptBatch.serializer(), batch)
		Files.writeString(outputPath, "$encoded\n")
		val limitLabel = limit?.toString() ?: "none"
		logger(
			"Exported ${drafts.size} draft prompt(s) to ${outputPath.toAbsolutePath()} " +
				"(regenerate=$regenerate, limit=$limitLabel)",
		)
		return StepPromptExportSummary(
			exportedCount = drafts.size,
			outputPath = outputPath.toAbsolutePath().toString(),
		)
	}

	fun importGeneratedSteps(
		inputPath: Path,
		defaultModel: String = DEFAULT_OFFLINE_MODEL_LABEL,
		dryRun: Boolean = false,
	): Result<StepGenerationSummary, String> = runCatching {
		Files.readString(inputPath)
	}.mapError { throwable ->
		"Failed to read input file $inputPath: ${throwable.message}"
	}.let { readResult ->
		val rawJson = readResult.get()
		if (rawJson == null) {
			Err(readResult.getError() ?: "Failed to read input file $inputPath")
		} else {
			parseImportedItems(rawJson).let { parseResult ->
				val items = parseResult.get()
				if (items == null) {
					Err(parseResult.getError() ?: "Failed to parse imported step JSON")
				} else {
					logger("Loaded ${items.size} generated draft item(s) from ${inputPath.toAbsolutePath()}")
					val results = items.map { item ->
						importSingleItem(item = item, defaultModel = defaultModel, dryRun = dryRun)
					}
					Ok(summarize(results))
				}
			}
		}
	}

	private fun parseImportedItems(rawJson: String): Result<List<ImportedGeneratedStepItem>, String> = runCatching {
		val element = prettyJson.parseToJsonElement(rawJson.trim())
		when (element) {
			is JsonArray -> prettyJson.decodeFromJsonElement(
				ListSerializer(ImportedGeneratedStepItem.serializer()),
				element,
			)

			is JsonObject -> prettyJson.decodeFromJsonElement(
				ImportedGeneratedStepBatch.serializer(),
				element,
			).items

			else -> error("Expected a JSON array or an object with an 'items' array")
		}
	}.mapError { throwable ->
		"Invalid generated steps JSON format: ${throwable.message}"
	}

	private fun importSingleItem(
		item: ImportedGeneratedStepItem,
		defaultModel: String,
		dryRun: Boolean,
	): StepGenerationDraftResult {
		val draft = repository.findById(item.draftId)
		val normalized = normalizeStandardizedContent(item.content)
		val resolvedModel = item.model?.trim()?.takeIf(String::isNotBlank) ?: defaultModel
		return when {
			draft == null -> StepGenerationDraftResult(
				draftId = item.draftId,
				outcome = DraftGenerationOutcome.FAILED,
				errorMessage = "Draft ${item.draftId} not found",
			)

			normalized.title.isBlank() -> StepGenerationDraftResult(
				draftId = item.draftId,
				outcome = DraftGenerationOutcome.FAILED,
				errorMessage = "Generated recipe title is blank",
			)

			normalized.steps.isEmpty() -> StepGenerationDraftResult(
				draftId = item.draftId,
				outcome = DraftGenerationOutcome.FAILED,
				errorMessage = "Generated recipe steps list is empty",
			)

			else -> {
				val warnings = RecipeGenerationValidator.validate(draft, normalized)
				if (!dryRun) {
					repository.saveGeneratedSteps(
						draftId = draft.id,
						content = normalized,
						warnings = warnings,
						model = resolvedModel,
					)
				}
				StepGenerationDraftResult(
					draftId = draft.id,
					outcome = if (dryRun) DraftGenerationOutcome.DRY_RUN else DraftGenerationOutcome.GENERATED,
					warnings = warnings,
				)
			}
		}
	}

	private fun summarize(results: List<StepGenerationDraftResult>): StepGenerationSummary = StepGenerationSummary(
		scannedCount = results.size,
		generatedCount = results.count {
			it.outcome == DraftGenerationOutcome.GENERATED || it.outcome == DraftGenerationOutcome.DRY_RUN
		},
		skippedCount = results.count { it.outcome == DraftGenerationOutcome.SKIPPED },
		failedCount = results.count { it.outcome == DraftGenerationOutcome.FAILED },
		warningCount = results.sumOf { it.warnings.size },
		results = results,
	)
}
