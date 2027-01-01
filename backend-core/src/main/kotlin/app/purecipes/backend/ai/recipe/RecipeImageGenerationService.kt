package app.purecipes.backend.ai.recipe

import app.purecipes.backend.ai.gemini.GeminiApiClient
import app.purecipes.backend.ai.gemini.GeminiImageRequest
import com.github.michaelbull.result.get
import com.github.michaelbull.result.getError

private const val PERCENT_MULTIPLIER = 100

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
					recipes.mapIndexed { index, recipe ->
						val result = processOpenSourceImage(
							recipe = recipe,
							regenerate = options.regenerate,
							model = options.model,
							dryRun = options.dryRun,
						)
						logProgress(index + 1, recipes.size, "recipe", result)
						result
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
					drafts.mapIndexed { index, draft ->
						val result = processDraftImage(
							draft = draft,
							regenerate = options.regenerate,
							model = options.model,
							dryRun = options.dryRun,
						)
						logProgress(index + 1, drafts.size, "draft", result)
						result
					},
				)
			}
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

	private fun logProgress(
		current: Int,
		total: Int,
		kind: String,
		result: ImageGenerationItemResult,
	) {
		val percent = if (total > 0) current * PERCENT_MULTIPLIER / total else PERCENT_MULTIPLIER
		val detail = result.errorMessage?.let { " — $it" }.orEmpty()
		val label = kind.replaceFirstChar(Char::uppercase)
		logger("[$current/$total ($percent%)] $label #${result.id} ${result.title}: ${result.outcome}$detail")
	}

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
