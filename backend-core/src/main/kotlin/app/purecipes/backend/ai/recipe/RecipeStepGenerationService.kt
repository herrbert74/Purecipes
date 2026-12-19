package app.purecipes.backend.ai.recipe

import app.purecipes.backend.ai.gemini.DEFAULT_GEMINI_TEXT_MODEL
import app.purecipes.backend.ai.gemini.GeminiApiClient
import app.purecipes.backend.ai.gemini.GeminiBatchItemResponse
import app.purecipes.backend.ai.gemini.GeminiBatchJobStatus
import app.purecipes.backend.ai.gemini.GeminiBatchTextItem
import com.github.michaelbull.result.Err
import com.github.michaelbull.result.Ok
import com.github.michaelbull.result.Result
import com.github.michaelbull.result.get
import com.github.michaelbull.result.getError
import com.github.michaelbull.result.mapError
import com.github.michaelbull.result.runCatching
import kotlinx.serialization.json.Json

private const val BATCH_STATE_FAILED = "JOB_STATE_FAILED"
private const val BATCH_STATE_CANCELLED = "JOB_STATE_CANCELLED"
private const val BATCH_KEY_PREFIX = "draft-"

class RecipeStepGenerationService(
	private val repository: RecipeDraftAiRepository,
	private val geminiClient: GeminiApiClient,
	private val sleeper: (Long) -> Unit = Thread::sleep,
	private val logger: (String) -> Unit = ::println,
) {

	private val json = Json {
		ignoreUnknownKeys = true
	}

	fun generateForDraft(
		draftId: Int,
		regenerate: Boolean = true,
		model: String? = null,
		dryRun: Boolean = false,
	): StepGenerationDraftResult {
		val draft = repository.findById(draftId)
			?: return StepGenerationDraftResult(
				draftId = draftId,
				outcome = DraftGenerationOutcome.FAILED,
				errorMessage = "Draft $draftId not found",
			)
		return processSingleDraft(draft, regenerate = regenerate, model = model, dryRun = dryRun)
	}

	fun generateBatch(options: StepGenerationOptions = StepGenerationOptions()): StepGenerationSummary =
		if (options.draftId != null) {
			logger("Selected 1 draft (#${options.draftId}, regenerate=${options.regenerate})")
			val result = generateForDraft(
				draftId = options.draftId,
				regenerate = options.regenerate,
				model = options.model,
				dryRun = options.dryRun,
			)
			summarize(results = listOf(result))
		} else {
			val drafts = repository.findDraftsForStepGeneration(
				limit = options.limit,
				regenerate = options.regenerate,
			)
			val limitLabel = options.limit?.toString() ?: "none"
			logger("Selected ${drafts.size} draft(s) (regenerate=${options.regenerate}, limit=$limitLabel)")
			when {
				drafts.isEmpty() -> summarize(results = emptyList())
				options.dryRun -> summarize(
					results = drafts.map { draft ->
						StepGenerationDraftResult(
							draftId = draft.id,
							outcome = DraftGenerationOutcome.DRY_RUN,
						)
					},
				)

				options.useBatchApi -> runBatchApiGeneration(drafts, options)
				else -> summarize(
					results = drafts.map { draft ->
						processSingleDraft(
							draft = draft,
							regenerate = options.regenerate,
							model = options.model,
							dryRun = false,
						)
					},
				)
			}
		}

	private fun processSingleDraft(
		draft: RecipeDraftRecord,
		regenerate: Boolean,
		model: String?,
		dryRun: Boolean,
	): StepGenerationDraftResult = when {
		!regenerate && draft.generatedInstructionSteps.isNotEmpty() -> StepGenerationDraftResult(
			draftId = draft.id,
			outcome = DraftGenerationOutcome.SKIPPED,
		)

		dryRun -> StepGenerationDraftResult(
			draftId = draft.id,
			outcome = DraftGenerationOutcome.DRY_RUN,
		)

		else -> {
			val request = RecipeStepPromptBuilder.buildRequest(draft, model = model)
			val apiResult = geminiClient.generateText(request)
			val response = apiResult.get()
			if (response == null) {
				StepGenerationDraftResult(
					draftId = draft.id,
					outcome = DraftGenerationOutcome.FAILED,
					errorMessage = apiResult.getError()?.message ?: "Unknown Gemini API error",
				)
			} else {
				persistParsedResponse(
					draft = draft,
					rawJsonText = response.text,
					model = response.model,
				)
			}
		}
	}

	private fun runBatchApiGeneration(
		drafts: List<RecipeDraftRecord>,
		options: StepGenerationOptions,
	): StepGenerationSummary {
		val items = drafts.map { draft ->
			GeminiBatchTextItem(
				key = "$BATCH_KEY_PREFIX${draft.id}",
				request = RecipeStepPromptBuilder.buildRequest(draft, model = options.model),
			)
		}
		val displayName = "purecipes-steps-${System.currentTimeMillis()}"
		val submitResult = geminiClient.submitTextBatch(
			displayName = displayName,
			items = items,
			model = options.model,
		)
		val initialStatus = submitResult.get()
		return if (initialStatus == null) {
			val err = submitResult.getError()?.message ?: "Batch submission failed"
			summarize(results = drafts.map { failedResult(it.id, err) })
		} else {
			logger("Submitted Gemini batch job ${initialStatus.name} for ${drafts.size} drafts")
			val finalStatus = pollBatchJob(initialStatus, options)
			if (isBatchFailure(finalStatus)) {
				val err = finalStatus?.errorMessage ?: "Batch job ${initialStatus.name} did not succeed"
				summarize(
					results = drafts.map { failedResult(it.id, err) },
					batchJobName = initialStatus.name,
				)
			} else {
				val completed = requireNotNull(finalStatus)
				val responseByKey = completed.responses.associateBy { it.key }
				val resolvedModel = options.model ?: DEFAULT_GEMINI_TEXT_MODEL
				val results = drafts.map { draft ->
					mapBatchDraftResult(draft, responseByKey["$BATCH_KEY_PREFIX${draft.id}"], resolvedModel)
				}
				summarize(results = results, batchJobName = completed.name)
			}
		}
	}

	private fun isBatchFailure(status: GeminiBatchJobStatus?): Boolean =
		status == null ||
			!status.done ||
			status.state in setOf(BATCH_STATE_FAILED, BATCH_STATE_CANCELLED)

	private fun mapBatchDraftResult(
		draft: RecipeDraftRecord,
		itemResponse: GeminiBatchItemResponse?,
		resolvedModel: String,
	): StepGenerationDraftResult = when {
		itemResponse == null -> failedResult(draft.id, "Missing batch response for draft ${draft.id}")
		!itemResponse.errorMessage.isNullOrBlank() -> failedResult(draft.id, itemResponse.errorMessage)
		itemResponse.text.isNullOrBlank() -> failedResult(draft.id, "Empty batch response for draft ${draft.id}")
		else -> persistParsedResponse(
			draft = draft,
			rawJsonText = itemResponse.text,
			model = resolvedModel,
		)
	}

	private fun failedResult(draftId: Int, message: String): StepGenerationDraftResult =
		StepGenerationDraftResult(
			draftId = draftId,
			outcome = DraftGenerationOutcome.FAILED,
			errorMessage = message,
		)

	private fun pollBatchJob(
		initialStatus: GeminiBatchJobStatus,
		options: StepGenerationOptions,
	): GeminiBatchJobStatus? {
		var current = initialStatus
		var pollCount = 0
		while (!current.done && pollCount < options.batchMaxPolls) {
			if (options.batchPollIntervalMs > 0L) {
				sleeper(options.batchPollIntervalMs)
			}
			pollCount += 1
			val polled = geminiClient.getBatchJob(current.name).get() ?: return null
			current = polled
		}
		return current
	}

	private fun persistParsedResponse(
		draft: RecipeDraftRecord,
		rawJsonText: String,
		model: String,
	): StepGenerationDraftResult {
		val parsedResult = parseStandardizedContent(rawJsonText)
		val content = parsedResult.get()
		if (content == null) {
			return StepGenerationDraftResult(
				draftId = draft.id,
				outcome = DraftGenerationOutcome.FAILED,
				errorMessage = parsedResult.getError() ?: "Invalid JSON output from Gemini",
			)
		}

		val warnings = RecipeGenerationValidator.validate(draft, content)
		repository.saveGeneratedSteps(
			draftId = draft.id,
			content = content,
			warnings = warnings,
			model = model,
		)
		return StepGenerationDraftResult(
			draftId = draft.id,
			outcome = DraftGenerationOutcome.GENERATED,
			warnings = warnings,
		)
	}

	internal fun parseStandardizedContent(rawText: String): Result<StandardizedRecipeContent, String> {
		val cleaned = stripMarkdownCodeFence(rawText)
		return runCatching {
			val decoded = json.decodeFromString(StandardizedRecipeContent.serializer(), cleaned)
			decoded.copy(
				title = decoded.title.trim(),
				description = decoded.description.trim(),
				ingredientGroups = normalizeIngredientGroups(decoded.ingredientGroups),
				steps = decoded.steps.map(String::trim).filter(String::isNotBlank),
				imageBrief = normalizeImageBrief(decoded.imageBrief),
			)
		}.mapError { throwable ->
			"Failed to parse standardized recipe JSON: ${throwable.message}"
		}.let { result ->
			val value = result.get()
			when {
				value == null -> result
				value.title.isBlank() -> Err("Generated recipe title is blank")
				value.steps.isEmpty() -> Err("Generated recipe steps list is empty")
				else -> Ok(value)
			}
		}
	}

	private fun normalizeIngredientGroups(groups: List<DraftIngredientGroup>): List<DraftIngredientGroup> =
		groups.mapNotNull { group ->
			val normalizedItems = group.ingredients.mapNotNull { item ->
				val text = item.text.trim()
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
				group.copy(name = group.name.trim(), ingredients = normalizedItems)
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

	private fun stripMarkdownCodeFence(rawText: String): String {
		val trimmed = rawText.trim()
		if (!trimmed.startsWith("```")) {
			return trimmed
		}
		return trimmed
			.removePrefix("```json")
			.removePrefix("```")
			.removeSuffix("```")
			.trim()
	}

	private fun summarize(
		results: List<StepGenerationDraftResult>,
		batchJobName: String? = null,
	): StepGenerationSummary = StepGenerationSummary(
		scannedCount = results.size,
		generatedCount = results.count {
			it.outcome == DraftGenerationOutcome.GENERATED || it.outcome == DraftGenerationOutcome.DRY_RUN
		},
		skippedCount = results.count { it.outcome == DraftGenerationOutcome.SKIPPED },
		failedCount = results.count { it.outcome == DraftGenerationOutcome.FAILED },
		warningCount = results.sumOf { it.warnings.size },
		batchJobName = batchJobName,
		results = results,
	)
}
