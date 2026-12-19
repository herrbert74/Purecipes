package app.purecipes.backend.ai.recipe

import app.purecipes.backend.ai.gemini.GeminiApiClient
import app.purecipes.backend.ai.gemini.GeminiImageRequest
import com.github.michaelbull.result.get
import com.github.michaelbull.result.getError
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import java.nio.file.Files
import java.nio.file.Path

private const val DEFAULT_CALIBRATION_COUNT = 12
private const val CALIBRATION_CANDIDATE_POOL_LIMIT = 500
private const val BYTES_PER_KB = 1024.0

class RecipeImageGenerationService(
	private val draftRepository: RecipeDraftAiRepository,
	private val openSourceRepository: OpenSourceRecipeImageRepository,
	private val imageClient: RecipeImageClient,
	private val webpConverter: WebpImageConverter = CliWebpImageConverter(),
	private val imageStorage: GeneratedImageStorage = LocalDirectoryImageStorage(),
	private val conversionOptions: WebpConversionOptions = WebpConversionOptions(),
	private val logger: (String) -> Unit = ::println,
) {

	constructor(
		draftRepository: RecipeDraftAiRepository,
		openSourceRepository: OpenSourceRecipeImageRepository,
		geminiClient: GeminiApiClient,
		webpConverter: WebpImageConverter = CliWebpImageConverter(),
		imageStorage: GeneratedImageStorage = LocalDirectoryImageStorage(),
		conversionOptions: WebpConversionOptions = WebpConversionOptions(),
		logger: (String) -> Unit = ::println,
	) : this(
		draftRepository = draftRepository,
		openSourceRepository = openSourceRepository,
		imageClient = RecipeImageClient { request -> geminiClient.generateImage(request) },
		webpConverter = webpConverter,
		imageStorage = imageStorage,
		conversionOptions = conversionOptions,
		logger = logger,
	)

	private val json = Json {
		prettyPrint = true
	}

	fun generateForDraft(
		draftId: Int,
		regenerate: Boolean = true,
		model: String? = null,
		dryRun: Boolean = false,
	): ImageGenerationItemResult {
		val draft = draftRepository.findById(draftId)
		return if (draft == null) {
			ImageGenerationItemResult(
				id = draftId,
				title = "",
				target = ImageGenerationTarget.STAGING_DRAFTS,
				outcome = DraftGenerationOutcome.FAILED,
				errorMessage = "Draft $draftId not found",
			)
		} else {
			processDraftImage(draft, regenerate = regenerate, model = model, dryRun = dryRun)
		}
	}

	fun generateForOpenSourceRecipe(
		recipeId: Int,
		regenerate: Boolean = true,
		model: String? = null,
		dryRun: Boolean = false,
	): ImageGenerationItemResult {
		val recipe = openSourceRepository.findById(recipeId)
		return if (recipe == null) {
			ImageGenerationItemResult(
				id = recipeId,
				title = "",
				target = ImageGenerationTarget.OPEN_SOURCE_RECIPES,
				outcome = DraftGenerationOutcome.FAILED,
				errorMessage = "OPEN_SOURCE recipe $recipeId not found",
			)
		} else {
			processOpenSourceImage(recipe, regenerate = regenerate, model = model, dryRun = dryRun)
		}
	}

	fun generateBatch(options: ImageGenerationOptions = ImageGenerationOptions()): ImageGenerationSummary =
		when {
			options.draftId != null -> {
				logger("Selected 1 draft (#${options.draftId}, regenerate=${options.regenerate})")
				summarize(
					listOf(
						generateForDraft(
							draftId = options.draftId,
							regenerate = options.regenerate,
							model = options.model,
							dryRun = options.dryRun,
						),
					),
				)
			}

			options.recipeId != null -> {
				logger("Selected 1 open-source recipe (#${options.recipeId}, regenerate=${options.regenerate})")
				summarize(
					listOf(
						generateForOpenSourceRecipe(
							recipeId = options.recipeId,
							regenerate = options.regenerate,
							model = options.model,
							dryRun = options.dryRun,
						),
					),
				)
			}

			options.target == ImageGenerationTarget.OPEN_SOURCE_RECIPES -> {
				val recipes = openSourceRepository.findRecipesForImageGeneration(
					limit = options.limit,
					regenerate = options.regenerate,
				)
				val limitLabel = options.limit?.toString() ?: "none"
				logger(
					"Selected ${recipes.size} open-source recipe(s) " +
						"(regenerate=${options.regenerate}, limit=$limitLabel)",
				)
				summarize(
					recipes.map { recipe ->
						processOpenSourceImage(
							recipe = recipe,
							regenerate = options.regenerate,
							model = options.model,
							dryRun = options.dryRun,
						)
					},
				)
			}

			else -> {
				val drafts = draftRepository.findDraftsForImageGeneration(
					limit = options.limit,
					regenerate = options.regenerate,
				)
				val limitLabel = options.limit?.toString() ?: "none"
				logger("Selected ${drafts.size} draft(s) (regenerate=${options.regenerate}, limit=$limitLabel)")
				summarize(
					drafts.map { draft ->
						processDraftImage(
							draft = draft,
							regenerate = options.regenerate,
							model = options.model,
							dryRun = options.dryRun,
						)
					},
				)
			}
		}

	fun generateCalibrationBatch(
		outputDir: Path,
		count: Int = DEFAULT_CALIBRATION_COUNT,
		model: String? = null,
		dryRun: Boolean = false,
	): CalibrationBatchSummary {
		val candidates = draftRepository.findDraftsForImageGeneration(
			limit = CALIBRATION_CANDIDATE_POOL_LIMIT,
			regenerate = true,
		)
		val prioritizedCandidates = candidates.sortedByDescending { draft ->
			draft.imageBrief?.isNotBlank() == true
		}
		val selected = selectDiverseCalibrationDrafts(prioritizedCandidates, count)
		val missingBriefCount = selected.count { (_, draft) -> draft.imageBrief?.isNotBlank() != true }
		if (missingBriefCount > 0) {
			logger(
				"Warning: $missingBriefCount of ${selected.size} calibration draft(s) have no ai_image_brief_json; " +
					"run :recipe-pipeline:generateSteps -PgenSteps.regenerate=true first " +
					"for accurate assembly/plating.",
			)
		}
		if (!dryRun) {
			Files.createDirectories(outputDir)
		}
		val entries = selected.mapIndexed { index, (category, draft) ->
			runCalibrationEntry(
				index = index + 1,
				category = category,
				draft = draft,
				outputDir = outputDir,
				model = model,
				dryRun = dryRun,
			)
		}

		val manifestPath = if (dryRun) null else writeCalibrationManifest(outputDir, entries)
		val contactSheetPath = if (dryRun) null else writeCalibrationHtml(outputDir, entries)
		return CalibrationBatchSummary(
			selectedCount = selected.size,
			generatedCount = entries.count { it.status == "GENERATED" || it.status == "DRY_RUN" },
			failedCount = entries.count { it.status == "FAILED" },
			outputDir = outputDir.toAbsolutePath().toString(),
			contactSheetPath = contactSheetPath?.toAbsolutePath()?.toString(),
			manifestPath = manifestPath?.toAbsolutePath()?.toString(),
			entries = entries,
		)
	}

	internal fun selectDiverseCalibrationDrafts(
		candidates: List<RecipeDraftRecord>,
		targetCount: Int,
	): List<Pair<DishPhotoCategory, RecipeDraftRecord>> {
		if (candidates.isEmpty() || targetCount <= 0) {
			return emptyList()
		}
		val coreCategories = listOf(
			DishPhotoCategory.SOUP,
			DishPhotoCategory.BREAD_SOURDOUGH,
			DishPhotoCategory.CURRY,
			DishPhotoCategory.PASTA,
			DishPhotoCategory.SALAD,
			DishPhotoCategory.DESSERT,
			DishPhotoCategory.FINGER_FOOD,
			DishPhotoCategory.HANDHELD,
		)
		val buckets = candidates
			.groupBy { draft ->
				val title = draft.generatedTitle?.takeIf(String::isNotBlank) ?: draft.rawTitle
				RecipeImagePromptBuilder.classifyCategory(title, draft.mealType, draft.cuisine)
			}
			.mapValues { (_, list) -> ArrayDeque(list) }

		val selected = mutableListOf<Pair<DishPhotoCategory, RecipeDraftRecord>>()
		var addedInRound = true
		while (selected.size < targetCount && addedInRound) {
			addedInRound = false
			coreCategories.forEach { category ->
				if (selected.size < targetCount) {
					buckets[category]?.removeFirstOrNull()?.let { draft ->
						selected += category to draft
						addedInRound = true
					}
				}
			}
		}

		val generalQueue = buckets[DishPhotoCategory.GENERAL]
		while (selected.size < targetCount && generalQueue != null && generalQueue.isNotEmpty()) {
			selected += DishPhotoCategory.GENERAL to generalQueue.removeFirst()
		}
		return selected
	}

	private fun processDraftImage(
		draft: RecipeDraftRecord,
		regenerate: Boolean,
		model: String?,
		dryRun: Boolean,
	): ImageGenerationItemResult {
		val title = draft.generatedTitle?.takeIf(String::isNotBlank)
			?: RecipeStepPromptBuilder.cleanDishTitle(draft.rawTitle)
		val category = RecipeImagePromptBuilder.classifyCategory(title, draft.mealType, draft.cuisine)
		return when {
			!regenerate && !draft.generatedImageUrl.isNullOrBlank() -> ImageGenerationItemResult(
				id = draft.id,
				title = title,
				target = ImageGenerationTarget.STAGING_DRAFTS,
				outcome = DraftGenerationOutcome.SKIPPED,
				imageUrl = draft.generatedImageUrl,
				category = category,
			)

			dryRun -> ImageGenerationItemResult(
				id = draft.id,
				title = title,
				target = ImageGenerationTarget.STAGING_DRAFTS,
				outcome = DraftGenerationOutcome.DRY_RUN,
				category = category,
			)

			else -> {
				val request = RecipeImagePromptBuilder.buildRequestForDraft(draft, model = model)
				generateConvertAndStore(
					id = draft.id,
					title = title,
					target = ImageGenerationTarget.STAGING_DRAFTS,
					category = category,
					keyPrefix = "ai-draft-${draft.id}",
					request = request,
					onStored = { stored, resolvedModel ->
						draftRepository.saveGeneratedImage(draft.id, stored.publicUrl, resolvedModel)
					},
				)
			}
		}
	}

	private fun processOpenSourceImage(
		recipe: OpenSourceRecipeImageRecord,
		regenerate: Boolean,
		model: String?,
		dryRun: Boolean,
	): ImageGenerationItemResult {
		val title = RecipeStepPromptBuilder.cleanDishTitle(recipe.title)
		val category = RecipeImagePromptBuilder.classifyCategory(title, recipe.mealType, recipe.cuisine)
		return when {
			!regenerate && !recipe.imageUrl.isNullOrBlank() -> ImageGenerationItemResult(
				id = recipe.recipeId,
				title = title,
				target = ImageGenerationTarget.OPEN_SOURCE_RECIPES,
				outcome = DraftGenerationOutcome.SKIPPED,
				imageUrl = recipe.imageUrl,
				category = category,
			)

			dryRun -> ImageGenerationItemResult(
				id = recipe.recipeId,
				title = title,
				target = ImageGenerationTarget.OPEN_SOURCE_RECIPES,
				outcome = DraftGenerationOutcome.DRY_RUN,
				category = category,
			)

			else -> {
				val request = RecipeImagePromptBuilder.buildRequestForOpenSourceRecipe(recipe, model = model)
				generateConvertAndStore(
					id = recipe.recipeId,
					title = title,
					target = ImageGenerationTarget.OPEN_SOURCE_RECIPES,
					category = category,
					keyPrefix = "ai-recipe-${recipe.recipeId}",
					request = request,
					onStored = { stored, _ ->
						openSourceRepository.saveRecipeImageUrl(recipe.recipeId, stored.publicUrl)
					},
				)
			}
		}
	}

	private fun generateConvertAndStore(
		id: Int,
		title: String,
		target: ImageGenerationTarget,
		category: DishPhotoCategory,
		keyPrefix: String,
		request: GeminiImageRequest,
		onStored: (StoredGeneratedImage, String) -> Unit,
	): ImageGenerationItemResult {
		val apiResult = imageClient.generateImage(request)
		val imageResponse = apiResult.get()
		val webpResult = imageResponse?.let { response ->
			webpConverter.convertToWebp(response.bytes, response.mimeType, conversionOptions)
		}
		val webpBytes = webpResult?.get()
		val storeResult = webpBytes?.let { bytes ->
			imageStorage.storeWebp(keyPrefix = keyPrefix, slugSource = title, webpBytes = bytes)
		}
		val stored = storeResult?.get()

		return when {
			imageResponse == null -> failedImageResult(
				id = id,
				title = title,
				target = target,
				category = category,
				message = apiResult.getError()?.message ?: "Image generation failed",
			)

			webpBytes == null -> failedImageResult(
				id = id,
				title = title,
				target = target,
				category = category,
				message = webpResult?.getError() ?: "WebP conversion failed",
			)

			stored == null -> failedImageResult(
				id = id,
				title = title,
				target = target,
				category = category,
				message = storeResult?.getError() ?: "Image storage failed",
			)

			else -> {
				onStored(stored, imageResponse.model)
				ImageGenerationItemResult(
					id = id,
					title = title,
					target = target,
					outcome = DraftGenerationOutcome.GENERATED,
					imageUrl = stored.publicUrl,
					sizeBytes = stored.sizeBytes,
					category = category,
				)
			}
		}
	}

	private fun runCalibrationEntry(
		index: Int,
		category: DishPhotoCategory,
		draft: RecipeDraftRecord,
		outputDir: Path,
		model: String?,
		dryRun: Boolean,
	): CalibrationDishEntry {
		val title = draft.generatedTitle?.takeIf(String::isNotBlank)
			?: RecipeStepPromptBuilder.cleanDishTitle(draft.rawTitle)
		val request = RecipeImagePromptBuilder.buildRequestForDraft(draft, model = model)
		return if (dryRun) {
			CalibrationDishEntry(
				draftId = draft.id,
				title = title,
				category = category,
				prompt = request.prompt,
				fileName = null,
				sizeBytes = null,
				status = "DRY_RUN",
			)
		} else {
			val apiResult = imageClient.generateImage(request)
			val imageResponse = apiResult.get()
			val webpResult = imageResponse?.let { response ->
				webpConverter.convertToWebp(response.bytes, response.mimeType, conversionOptions)
			}
			val webpBytes = webpResult?.get()
			when {
				imageResponse == null -> CalibrationDishEntry(
					draftId = draft.id,
					title = title,
					category = category,
					prompt = request.prompt,
					fileName = null,
					sizeBytes = null,
					status = "FAILED",
					errorMessage = apiResult.getError()?.message ?: "Image generation failed",
				)

				webpBytes == null -> CalibrationDishEntry(
					draftId = draft.id,
					title = title,
					category = category,
					prompt = request.prompt,
					fileName = null,
					sizeBytes = null,
					status = "FAILED",
					errorMessage = webpResult?.getError() ?: "WebP conversion failed",
				)

				else -> {
					val slug = LocalDirectoryImageStorage.sanitizeSlug(title)
					val prefix = index.toString().padStart(2, '0')
					val fileName = "${prefix}_${category.name.lowercase()}_${draft.id}_$slug.webp"
					Files.write(outputDir.resolve(fileName), webpBytes)
					CalibrationDishEntry(
						draftId = draft.id,
						title = title,
						category = category,
						prompt = request.prompt,
						fileName = fileName,
						sizeBytes = webpBytes.size,
						status = "GENERATED",
					)
				}
			}
		}
	}

	private fun writeCalibrationManifest(
		outputDir: Path,
		entries: List<CalibrationDishEntry>,
	): Path {
		val path = outputDir.resolve("calibration-manifest.json")
		val encoded = json.encodeToString(ListSerializer(CalibrationDishEntry.serializer()), entries)
		Files.writeString(path, "$encoded\n")
		return path
	}

	private fun writeCalibrationHtml(
		outputDir: Path,
		entries: List<CalibrationDishEntry>,
	): Path {
		val path = outputDir.resolve("index.html")
		val cardsHtml = entries.joinToString("\n") { entry ->
			val kb = entry.sizeBytes?.let { bytes ->
				String.format("%.1f KB", bytes / BYTES_PER_KB)
			} ?: "n/a"
			val imageHtml = entry.fileName?.let { file ->
				"""<img src="${escapeHtml(file)}" alt="${escapeHtml(entry.title)}" />"""
			} ?: """<div class="error">${escapeHtml(entry.errorMessage ?: entry.status)}</div>"""
			"""
			<article class="card">
				$imageHtml
				<h3>${escapeHtml(entry.title)}</h3>
				<p class="meta">${escapeHtml(entry.category.label)} • Draft #${entry.draftId} • $kb</p>
				<p class="prompt">${escapeHtml(entry.prompt)}</p>
			</article>
			""".trimIndent()
		}
		val html = """
			<!DOCTYPE html>
			<html lang="en">
			<head>
				<meta charset="utf-8" />
				<title>Purecipes Image Style Calibration</title>
				<style>
					body { font-family: system-ui, sans-serif; margin: 24px; background: #faf8f5; color: #222; }
					.grid { display: grid; grid-template-columns: repeat(auto-fill, minmax(320px, 1fr)); gap: 20px; }
					.card { background: #fff; border-radius: 12px; padding: 12px; box-shadow: 0 2px 8px rgba(0,0,0,0.08); }
					.card img { width: 100%; aspect-ratio: 4/3; object-fit: cover; border-radius: 8px; }
					.meta { font-size: 13px; color: #666; margin: 4px 0 8px; }
					.prompt { font-size: 12px; color: #444; line-height: 1.4; }
					.error { padding: 24px; background: #fee; color: #900; border-radius: 8px; }
				</style>
			</head>
			<body>
				<h1>Purecipes Dish Photography Calibration (${entries.size} dishes)</h1>
				<section class="grid">
					$cardsHtml
				</section>
			</body>
			</html>
		""".trimIndent() + "\n"
		Files.writeString(path, html)
		return path
	}

	private fun escapeHtml(raw: String): String =
		raw.replace("&", "&amp;")
			.replace("<", "&lt;")
			.replace(">", "&gt;")
			.replace("\"", "&quot;")

	private fun failedImageResult(
		id: Int,
		title: String,
		target: ImageGenerationTarget,
		category: DishPhotoCategory,
		message: String,
	): ImageGenerationItemResult = ImageGenerationItemResult(
		id = id,
		title = title,
		target = target,
		outcome = DraftGenerationOutcome.FAILED,
		category = category,
		errorMessage = message,
	)

	private fun summarize(results: List<ImageGenerationItemResult>): ImageGenerationSummary =
		ImageGenerationSummary(
			scannedCount = results.size,
			generatedCount = results.count {
				it.outcome == DraftGenerationOutcome.GENERATED || it.outcome == DraftGenerationOutcome.DRY_RUN
			},
			skippedCount = results.count { it.outcome == DraftGenerationOutcome.SKIPPED },
			failedCount = results.count { it.outcome == DraftGenerationOutcome.FAILED },
			results = results,
		)
}
