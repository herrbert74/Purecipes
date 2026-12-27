package app.purecipes.backend.ai.recipe

import app.purecipes.backend.createInMemoryDb
import app.purecipes.backend.db.RecipeDraftStatus
import com.github.michaelbull.result.get
import io.kotest.matchers.collections.shouldHaveSize
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import java.nio.file.Files
import java.sql.Statement
import javax.sql.DataSource
import kotlin.test.Test

class RecipeStepBatchExchangeServiceTest {

	@Test
	fun `exportStepPrompts writes systemInstruction and factual prompts for RAW drafts`() {
		val db = createInMemoryDb("step_exchange_export")
		val rawId = insertDraft(
			dataSource = db.dataSource,
			title = "Jamie Oliver's Tomato Soup",
			ingredientsJson = """
				[{"name":"","ingredients":[{"text":"500 g ripe tomatoes","requirement":"REQUIRED"}]}]
			""".trimIndent(),
		)
		val tempDir = Files.createTempDirectory("purecipes-export-steps-")
		try {
			val outputFile = tempDir.resolve("batch.json")
			val service = RecipeStepBatchExchangeService(
				repository = RecipeDraftAiRepository(db.dataSource),
				logger = {},
			)

			val summary = service.exportStepPrompts(outputPath = outputFile, limit = 10)
			summary.exportedCount shouldBe 1
			val content = Files.readString(outputFile)
			content shouldContain "systemInstruction"
			content shouldContain "Standardize every ingredient line"
			content shouldContain "\"draftId\": $rawId"
			content shouldContain "Dish name: Tomato Soup"
			content shouldContain "500 g ripe tomatoes"
		} finally {
			tempDir.toFile().deleteRecursively()
		}
	}

	@Test
	fun `importGeneratedSteps validates normalizes persists and supports dryRun`() {
		val db = createInMemoryDb("step_exchange_import")
		val draftId = insertDraft(
			dataSource = db.dataSource,
			title = "Roasted Vegetables with California Walnuts",
			ingredientsJson = """
				[{"name":"","ingredients":[
					{"text":"4 ounces baby portabella mushrooms, halved","requirement":"REQUIRED"},
					{"text":"1/2 cup California walnuts, coarsely chopped","requirement":"REQUIRED"}
				]}]
			""".trimIndent(),
		)
		val tempDir = Files.createTempDirectory("purecipes-import-steps-")
		try {
			val inputFile = tempDir.resolve("generated.json")
			Files.writeString(
				inputFile,
				"""
				{
					"items": [
						{
							"draftId": $draftId,
							"content": {
								"title": "  Roasted Vegetables with Walnuts  ",
								"description": "  Crisp-tender mushrooms with toasted walnuts. ",
								"ingredientGroups": [
									{
										"name": "Ingredients",
										"ingredients": [
											{"text": "4 ounces baby portobello mushrooms, halved", "requirement": "required"},
											{"text": "1/2 cup walnuts, coarsely chopped", "requirement": "REQUIRED"}
										]
									}
								],
								"steps": [
									"Roast the baby portobello mushrooms until browned.",
									"Toss with chopped walnuts and serve warm."
								],
								"imageBrief": {
									"heroIngredients": ["roasted portobello mushrooms", "toasted walnuts"],
									"platingNotes": "Served in a wide ceramic dish.",
									"portionScale": "Single side-dish serving."
								}
							}
						},
						{
							"draftId": 9999,
							"content": {
								"title": "Ghost Recipe",
								"description": "Missing draft.",
								"steps": ["Cook."]
							}
						}
					]
				}
				""".trimIndent(),
			)
			val repository = RecipeDraftAiRepository(db.dataSource)
			val service = RecipeStepBatchExchangeService(repository = repository, logger = {})

			val dryRun = service.importGeneratedSteps(inputPath = inputFile, dryRun = true)
			dryRun.isOk shouldBe true
			dryRun.get()?.generatedCount shouldBe 1
			dryRun.get()?.failedCount shouldBe 1
			requireNotNull(repository.findById(draftId)).status shouldBe RecipeDraftStatus.RAW

			val liveRun = service.importGeneratedSteps(inputPath = inputFile, defaultModel = "cursor")
			liveRun.isOk shouldBe true
			liveRun.get()?.generatedCount shouldBe 1
			liveRun.get()?.failedCount shouldBe 1

			val saved = requireNotNull(repository.findById(draftId))
			saved.status shouldBe RecipeDraftStatus.AI_GENERATED
			saved.generatedTitle shouldBe "Roasted Vegetables with Walnuts"
			saved.generatedIngredientGroups shouldHaveSize 1
			saved.generatedIngredientGroups.single().name shouldBe ""
			saved.generatedIngredientGroups.single().ingredients.first().requirement shouldBe "REQUIRED"
			saved.imageBrief?.heroIngredients shouldBe listOf("roasted portobello mushrooms", "toasted walnuts")
			saved.aiTextModel shouldBe "cursor"
		} finally {
			tempDir.toFile().deleteRecursively()
		}
	}

	private fun insertDraft(
		dataSource: DataSource,
		title: String,
		ingredientsJson: String,
	): Int = dataSource.connection.use { connection ->
		connection.prepareStatement(
			"""
			INSERT INTO recipe_drafts (raw_title, raw_ingredients_json, status)
			VALUES (?, ?, 'RAW')
			""".trimIndent(),
			Statement.RETURN_GENERATED_KEYS,
		).use { statement ->
			statement.setString(1, title)
			statement.setString(2, ingredientsJson)
			statement.executeUpdate()
			statement.generatedKeys.use { keys ->
				keys.next()
				keys.getInt(1)
			}
		}
	}
}
