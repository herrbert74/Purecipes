package app.purecipes.editorial.portal

import app.purecipes.backend.ai.gemini.GeminiConfig
import app.purecipes.backend.ai.gemini.HttpGeminiApiClient
import app.purecipes.backend.ai.recipe.DraftGenerationOutcome
import app.purecipes.backend.ai.recipe.ImageGenerationItemResult
import app.purecipes.backend.ai.recipe.ImageGenerationTarget
import app.purecipes.backend.ai.recipe.LocalDirectoryImageStorage
import app.purecipes.backend.ai.recipe.OpenSourceRecipeImageRepository
import app.purecipes.backend.ai.recipe.RecipeDraftAiRepository
import app.purecipes.backend.ai.recipe.RecipeImageGenerationService
import app.purecipes.backend.ai.recipe.RecipeStepGenerationService
import app.purecipes.backend.ai.recipe.StepGenerationDraftResult
import app.purecipes.backend.editorial.EditorialDraftRepository
import app.purecipes.backend.editorial.RecipeDraftPublishService
import java.nio.file.Path
import javax.sql.DataSource

data class EditorialPortalServices(
	val draftRepository: EditorialDraftRepository,
	val publishService: RecipeDraftPublishService,
	val generateSteps: (Int) -> StepGenerationDraftResult,
	val generateImage: (Int) -> ImageGenerationItemResult,
) {

	companion object {

		fun create(
			dataSource: DataSource,
			uploadDirectory: Path = LocalDirectoryImageStorage.defaultUploadDirectory(),
		): EditorialPortalServices {
			val draftRepository = EditorialDraftRepository(dataSource)
			val publishService = RecipeDraftPublishService(
				dataSource = dataSource,
				draftRepository = draftRepository,
			)
			val aiRepository = RecipeDraftAiRepository(dataSource)
			val openSourceRepository = OpenSourceRecipeImageRepository(dataSource)
			val geminiConfig = GeminiConfig.fromEnvironment()
			val hasApiKey = geminiConfig.apiKey.isNotBlank()
			val geminiClient = if (hasApiKey) HttpGeminiApiClient(geminiConfig) else null
			val stepService = geminiClient?.let { client ->
				RecipeStepGenerationService(repository = aiRepository, geminiClient = client)
			}
			val imageService = geminiClient?.let { client ->
				RecipeImageGenerationService(
					draftRepository = aiRepository,
					openSourceRepository = openSourceRepository,
					geminiClient = client,
					imageStorage = LocalDirectoryImageStorage(uploadDirectory = uploadDirectory),
				)
			}
			return EditorialPortalServices(
				draftRepository = draftRepository,
				publishService = publishService,
				generateSteps = { draftId ->
					stepService?.generateForDraft(draftId = draftId, force = true)
						?: StepGenerationDraftResult(
							draftId = draftId,
							outcome = DraftGenerationOutcome.FAILED,
							errorMessage = "GEMINI_API_KEY is not configured in the environment.",
						)
				},
				generateImage = { draftId ->
					imageService?.generateForDraft(draftId = draftId, force = true)
						?: ImageGenerationItemResult(
							id = draftId,
							title = "",
							target = ImageGenerationTarget.STAGING_DRAFTS,
							outcome = DraftGenerationOutcome.FAILED,
							errorMessage = "GEMINI_API_KEY is not configured in the environment.",
						)
				},
			)
		}
	}
}
