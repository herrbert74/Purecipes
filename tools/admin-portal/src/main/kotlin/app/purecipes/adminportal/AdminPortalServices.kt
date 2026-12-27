package app.purecipes.adminportal

import app.purecipes.backend.ai.gemini.GeminiConfig
import app.purecipes.backend.ai.gemini.HttpGeminiApiClient
import app.purecipes.backend.ai.recipe.DraftGenerationOutcome
import app.purecipes.backend.ai.recipe.ImageGenerationItemResult
import app.purecipes.backend.ai.recipe.ImageGenerationTarget
import app.purecipes.backend.ai.recipe.LocalDirectoryImageStorage
import app.purecipes.backend.ai.recipe.OpenSourceRecipeImageRepository
import app.purecipes.backend.ai.recipe.RecipeDraftAiRepository
import app.purecipes.backend.ai.recipe.RecipeImageClientFactory
import app.purecipes.backend.ai.recipe.RecipeImageGenerationService
import app.purecipes.backend.ai.recipe.RecipeImageProvider
import app.purecipes.backend.ai.recipe.RecipeStepGenerationService
import app.purecipes.backend.ai.recipe.StepGenerationDraftResult
import app.purecipes.backend.drafts.RecipeDraftPublishService
import app.purecipes.backend.drafts.RecipeDraftReviewRepository
import java.nio.file.Path
import javax.sql.DataSource

data class AdminPortalServices(
	val draftRepository: RecipeDraftReviewRepository,
	val publishService: RecipeDraftPublishService,
	val generateSteps: (Int) -> StepGenerationDraftResult,
	val generateImage: (Int) -> ImageGenerationItemResult,
	val imageProviderLabel: String = "Gemini",
) {

	companion object {

		fun create(
			dataSource: DataSource,
			uploadDirectory: Path = LocalDirectoryImageStorage.defaultUploadDirectory(),
		): AdminPortalServices {
			val draftRepository = RecipeDraftReviewRepository(dataSource)
			val publishService = RecipeDraftPublishService(
				dataSource = dataSource,
				draftRepository = draftRepository,
			)
			val aiRepository = RecipeDraftAiRepository(dataSource)
			val openSourceRepository = OpenSourceRecipeImageRepository(dataSource)
			val geminiConfig = GeminiConfig.fromEnvironment()
			val hasGeminiKey = geminiConfig.apiKey.isNotBlank()
			val geminiClient = if (hasGeminiKey) HttpGeminiApiClient(geminiConfig) else null
			val stepService = geminiClient?.let { client ->
				RecipeStepGenerationService(repository = aiRepository, geminiClient = client)
			}
			val imageProvider = RecipeImageClientFactory.resolveProvider()
			val hasImageKey = RecipeImageClientFactory.hasConfiguredApiKey(imageProvider)
			val imageService = if (hasImageKey) {
				RecipeImageGenerationService(
					draftRepository = aiRepository,
					openSourceRepository = openSourceRepository,
					imageClient = RecipeImageClientFactory.createFromEnvironment(provider = imageProvider),
					imageStorage = LocalDirectoryImageStorage(uploadDirectory = uploadDirectory),
				)
			} else {
				null
			}
			val imageProviderLabel = when (imageProvider) {
				RecipeImageProvider.GEMINI -> "Gemini"
				RecipeImageProvider.OPENROUTER -> "OpenRouter"
				RecipeImageProvider.GAMMA -> "Gamma"
			}
			return AdminPortalServices(
				draftRepository = draftRepository,
				publishService = publishService,
				generateSteps = { draftId ->
					stepService?.generateForDraft(draftId = draftId, regenerate = true)
						?: StepGenerationDraftResult(
							draftId = draftId,
							outcome = DraftGenerationOutcome.FAILED,
							errorMessage = "GEMINI_API_KEY is not configured in the environment.",
						)
				},
				generateImage = { draftId ->
					imageService?.generateForDraft(draftId = draftId, regenerate = true)
						?: ImageGenerationItemResult(
							id = draftId,
							title = "",
							target = ImageGenerationTarget.STAGING_DRAFTS,
							outcome = DraftGenerationOutcome.FAILED,
							errorMessage = "API key for image provider $imageProviderLabel is not configured.",
						)
				},
				imageProviderLabel = imageProviderLabel,
			)
		}
	}
}
