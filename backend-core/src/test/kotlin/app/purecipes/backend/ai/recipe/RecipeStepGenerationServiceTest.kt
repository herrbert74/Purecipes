package app.purecipes.backend.ai.recipe

import app.purecipes.backend.ai.gemini.GeminiApiClient
import app.purecipes.backend.ai.gemini.GeminiApiError
import app.purecipes.backend.ai.gemini.GeminiBatchItemResponse
import app.purecipes.backend.ai.gemini.GeminiBatchJobStatus
import app.purecipes.backend.ai.gemini.GeminiBatchTextItem
import app.purecipes.backend.ai.gemini.GeminiImageRequest
import app.purecipes.backend.ai.gemini.GeminiImageResponse
import app.purecipes.backend.ai.gemini.GeminiTextRequest
import app.purecipes.backend.ai.gemini.GeminiTextResponse
import app.purecipes.backend.createInMemoryDb
import app.purecipes.backend.db.RecipeDraftStatus
import com.github.michaelbull.result.Ok
import com.github.michaelbull.result.Result
import io.kotest.matchers.collections.shouldHaveSize
import io.kotest.matchers.shouldBe
import java.sql.Statement
import javax.sql.DataSource
import kotlin.test.Test

class RecipeStepGenerationServiceTest {

	@Test
	fun `generateBatch is resumable respects limit and persists generated steps and warnings`() {
		val db = createInMemoryDb("step_gen_batch")
		val firstId = insertDraft(
			db.dataSource,
			title = "Garlic Pasta",
			ingredientsJson = """
				[{"name":"","ingredients":[
					{"text":"200 g pasta","requirement":"REQUIRED"},
					{"text":"2 cloves garlic","requirement":"REQUIRED"}
				]}]
			""".trimIndent(),
		)
		val secondId = insertDraft(
			db.dataSource,
			title = "Tomato Soup",
			ingredientsJson = """[{"name":"","ingredients":[{"text":"500 g tomatoes","requirement":"REQUIRED"}]}]""",
		)

		var calls = 0
		val fakeClient = FakeGeminiApiClient(
			onGenerateText = {
				calls += 1
				Ok(
					GeminiTextResponse(
						text = """
							{
								"title": "Garlic Pasta",
								"description": "Quick weeknight garlic pasta.",
								"steps": ["Boil the pasta until al dente.", "Toss with sautéed garlic and serve."]
							}
						""".trimIndent(),
						model = "gemini-4-neon",
					),
				)
			},
		)

		val repository = RecipeDraftAiRepository(db.dataSource)
		val service = RecipeStepGenerationService(repository, fakeClient)

		val firstRun = service.generateBatch(StepGenerationOptions(limit = 1))
		firstRun.scannedCount shouldBe 1
		firstRun.generatedCount shouldBe 1
		firstRun.failedCount shouldBe 0
		calls shouldBe 1

		val firstDraft = requireNotNull(repository.findById(firstId))
		firstDraft.status shouldBe RecipeDraftStatus.AI_GENERATED
		firstDraft.generatedTitle shouldBe "Garlic Pasta"
		firstDraft.generatedInstructionSteps shouldHaveSize 2
		firstDraft.aiTextModel shouldBe "gemini-4-neon"
		firstDraft.validationWarnings shouldHaveSize 0

		val secondRun = service.generateBatch(StepGenerationOptions(limit = 5))
		secondRun.scannedCount shouldBe 1
		secondRun.generatedCount shouldBe 1
		secondRun.results.single().draftId shouldBe secondId
		calls shouldBe 2

		val thirdRun = service.generateBatch(StepGenerationOptions(limit = 5))
		thirdRun.scannedCount shouldBe 0
		calls shouldBe 2

		val regeneratedRun = service.generateBatch(StepGenerationOptions(limit = 5, regenerate = true))
		regeneratedRun.scannedCount shouldBe 2
		regeneratedRun.generatedCount shouldBe 2
		calls shouldBe 4
	}

	@Test
	fun `generateForDraft preserves IN_REVIEW status when editor triggers regeneration`() {
		val db = createInMemoryDb("step_gen_ondemand")
		val draftId = insertDraft(
			db.dataSource,
			title = "Herb Omelette",
			status = RecipeDraftStatus.IN_REVIEW,
			ingredientsJson = """
				[{"name":"","ingredients":[
					{"text":"3 eggs","requirement":"REQUIRED"},
					{"text":"1 tbsp chives","requirement":"REQUIRED"}
				]}]
			""".trimIndent(),
		)

		val fakeClient = FakeGeminiApiClient(
			onGenerateText = {
				Ok(
					GeminiTextResponse(
						text = """
							{
								"title": "Fresh Herb Omelette",
								"description": "Fluffy omelette folded with fresh chives.",
								"ingredientGroups": [
									{
										"name": "",
										"ingredients": [
											{"text": "3 eggs", "requirement": "REQUIRED"},
											{"text": "1 tbsp fresh chives", "requirement": "REQUIRED"}
										]
									}
								],
								"steps": ["Whisk the eggs.", "Cook in a skillet, scatter chives over top, and fold."],
								"imageBrief": {
									"heroIngredients": ["golden folded omelette", "chopped green chives"],
									"platingNotes": "Folded neatly on a matte stoneware breakfast plate.",
									"portionScale": "One single-serving folded omelette on a small plate."
								}
							}
						""".trimIndent(),
						model = "gemini-4-neon",
					),
				)
			},
		)

		val repository = RecipeDraftAiRepository(db.dataSource)
		val service = RecipeStepGenerationService(repository, fakeClient)

		val result = service.generateForDraft(draftId)
		result.outcome shouldBe DraftGenerationOutcome.GENERATED

		val updated = requireNotNull(repository.findById(draftId))
		updated.status shouldBe RecipeDraftStatus.IN_REVIEW
		updated.generatedTitle shouldBe "Fresh Herb Omelette"
		updated.generatedIngredientGroups shouldHaveSize 1
		updated.generatedIngredientGroups.single().ingredients.map { it.text } shouldBe listOf(
			"3 eggs",
			"1 tbsp fresh chives",
		)
		updated.imageBrief?.heroIngredients shouldBe listOf("golden folded omelette", "chopped green chives")
		updated.imageBrief?.portionScale shouldBe "One single-serving folded omelette on a small plate."
	}

	@Test
	fun `generateBatch supports Gemini Batch API submission and polling`() {
		val db = createInMemoryDb("step_gen_batch_api")
		val draftId = insertDraft(
			db.dataSource,
			title = "Simple Dal",
			ingredientsJson = """[{"name":"","ingredients":[{"text":"200 g red lentils","requirement":"REQUIRED"}]}]""",
		)

		var polls = 0
		val fakeClient = FakeGeminiApiClient(
			onSubmitBatch = { _, _, _ ->
				Ok(
					GeminiBatchJobStatus(
						name = "batches/test-job-1",
						state = "JOB_STATE_RUNNING",
						done = false,
					),
				)
			},
			onGetBatch = { jobName ->
				polls += 1
				Ok(
					GeminiBatchJobStatus(
						name = jobName,
						state = "JOB_STATE_SUCCEEDED",
						done = true,
						responses = listOf(
							GeminiBatchItemResponse(
								key = "draft-$draftId",
								text = """
									{
										"title": "Simple Red Lentil Dal",
										"description": "Comforting simmered red lentils.",
										"steps": ["Rinse the red lentils and simmer in water until tender."]
									}
								""".trimIndent(),
							),
						),
					),
				)
			},
		)

		val repository = RecipeDraftAiRepository(db.dataSource)
		val service = RecipeStepGenerationService(
			repository = repository,
			geminiClient = fakeClient,
			sleeper = {},
			logger = {},
		)

		val summary = service.generateBatch(
			StepGenerationOptions(
				useBatchApi = true,
				batchPollIntervalMs = 0L,
			),
		)

		summary.batchJobName shouldBe "batches/test-job-1"
		summary.generatedCount shouldBe 1
		summary.failedCount shouldBe 0
		polls shouldBe 1

		val saved = requireNotNull(repository.findById(draftId))
		saved.status shouldBe RecipeDraftStatus.AI_GENERATED
		saved.generatedTitle shouldBe "Simple Red Lentil Dal"
	}

	private fun insertDraft(
		dataSource: DataSource,
		title: String,
		ingredientsJson: String,
		status: RecipeDraftStatus = RecipeDraftStatus.RAW,
	): Int = dataSource.connection.use { connection ->
		connection.prepareStatement(
			"""
			INSERT INTO recipe_drafts (
				raw_title,
				raw_ingredients_json,
				status
			) VALUES (?, ?, ?)
			""".trimIndent(),
			Statement.RETURN_GENERATED_KEYS,
		).use { statement ->
			statement.setString(1, title)
			statement.setString(2, ingredientsJson)
			statement.setString(3, status.name)
			statement.executeUpdate()
			statement.generatedKeys.use { keys ->
				keys.next()
				keys.getInt(1)
			}
		}
	}

	private class FakeGeminiApiClient(
		private val onGenerateText: (GeminiTextRequest) -> Result<GeminiTextResponse, GeminiApiError> = {
			error("Unexpected generateText call")
		},
		private val onSubmitBatch: (
			String,
			List<GeminiBatchTextItem>,
			String?,
		) -> Result<GeminiBatchJobStatus, GeminiApiError> = { _, _, _ ->
			error("Unexpected submitTextBatch call")
		},
		private val onGetBatch: (String) -> Result<GeminiBatchJobStatus, GeminiApiError> = {
			error("Unexpected getBatchJob call")
		},
	) : GeminiApiClient {

		override fun generateText(request: GeminiTextRequest): Result<GeminiTextResponse, GeminiApiError> =
			onGenerateText(request)

		override fun generateImage(request: GeminiImageRequest): Result<GeminiImageResponse, GeminiApiError> =
			error("Unexpected generateImage call")

		override fun submitTextBatch(
			displayName: String,
			items: List<GeminiBatchTextItem>,
			model: String?,
		): Result<GeminiBatchJobStatus, GeminiApiError> = onSubmitBatch(displayName, items, model)

		override fun getBatchJob(jobName: String): Result<GeminiBatchJobStatus, GeminiApiError> =
			onGetBatch(jobName)
	}
}
