package app.purecipes.adminportal

import app.purecipes.backend.ai.recipe.DraftGenerationOutcome
import app.purecipes.backend.ai.recipe.DraftIngredientGroup
import app.purecipes.backend.ai.recipe.DraftIngredientItem
import app.purecipes.backend.ai.recipe.ImageGenerationItemResult
import app.purecipes.backend.ai.recipe.ImageGenerationTarget
import app.purecipes.backend.ai.recipe.RecipeDraftAiRepository
import app.purecipes.backend.ai.recipe.RecipeImageBrief
import app.purecipes.backend.ai.recipe.StandardizedRecipeContent
import app.purecipes.backend.ai.recipe.StepGenerationDraftResult
import app.purecipes.backend.db.Db
import app.purecipes.backend.db.RecipeDraftStatus
import app.purecipes.backend.drafts.RecipeDraftPublishService
import app.purecipes.backend.drafts.RecipeDraftReviewRepository
import app.purecipes.backend.feature.nutrition.RecipeNutritionPersistResult
import com.zaxxer.hikari.HikariConfig
import com.zaxxer.hikari.HikariDataSource
import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.nulls.shouldBeNull
import io.kotest.matchers.nulls.shouldNotBeNull
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import io.ktor.client.request.delete
import io.ktor.client.request.forms.submitForm
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.request.post
import io.ktor.client.statement.bodyAsText
import io.ktor.http.HttpStatusCode
import io.ktor.http.parameters
import io.ktor.server.testing.testApplication
import java.nio.file.Files
import java.sql.Statement
import java.util.UUID
import javax.sql.DataSource
import kotlin.test.Test

class DraftEditorRoutesTest {

	@Test
	fun `editor page renders raw reference editable fields and returns 404 for unknown draft`() = testApplication {
		val db = createPortalTestDb()
		val draftId = insertDraft(db.dataSource, rawTitle = "Classic Pasta", generatedTitle = "Garlic Herb Pasta")
		application {
			adminPortalModule(
				services = createTestServices(db.dataSource),
				uploadDirectory = Files.createTempDirectory("editor-get"),
			)
		}

		val response = client.get("/drafts/$draftId")
		response.status shouldBe HttpStatusCode.OK
		val html = response.bodyAsText()
		html shouldContain "Garlic Herb Pasta"
		html shouldContain "Classic Pasta"
		html shouldContain "Raw Scraped Reference"
		html shouldContain "Purecipes Draft Editor"
		html shouldContain "id=\"workspace-loading\""
		html shouldContain "id=\"image-loading\""
		html shouldContain "hx-indicator=\"#workspace-loading\""
		html shouldContain "hx-indicator=\"#image-loading\""
		html shouldContain "Approve (Hold)"
		html shouldContain ":recipe-pipeline:enrich"
		html shouldContain """type="checkbox" name="dietaryPreferences""""
		html shouldContain """type="checkbox" name="appliances""""

		html shouldContain "Side-by-Side Comparison"
		html shouldContain """href="/drafts""""

		val filteredResponse = client.get(
			"/drafts/$draftId?returnTo=%2Fdrafts%3Fstatus%3DAI_GENERATED%26image%3DMISSING_IMAGE",
		)
		filteredResponse.status shouldBe HttpStatusCode.OK
		filteredResponse.bodyAsText() shouldContain """href="/drafts?status=AI_GENERATED&amp;image=MISSING_IMAGE""""

		client.get("/drafts/99999").status shouldBe HttpStatusCode.NotFound
	}

	@Test
	fun `save route persists edited ingredients steps metadata and status`() = testApplication {
		val db = createPortalTestDb()
		val draftId = insertDraft(db.dataSource, rawTitle = "Tomato Soup")
		val repository = RecipeDraftReviewRepository(db.dataSource)
		application {
			adminPortalModule(
				services = createTestServices(db.dataSource),
				uploadDirectory = Files.createTempDirectory("editor-save"),
			)
		}

		val response = client.submitForm(
			url = "/drafts/$draftId/save",
			formParameters = parameters {
				append("generatedTitle", "Roasted Tomato Basil Soup")
				append("generatedDescription", "Smooth roasted tomato soup.")
				append("ingredientGroups", "## Soup\n800 g tomatoes\n[OPTIONAL] Fresh basil")
				append("generatedSteps", "Roast tomatoes.\nBlend until smooth.")
				append("imageBriefHeroIngredients", "roasted tomato soup, fresh basil leaves")
				append("imageBriefPlatingNotes", "Served steaming in a deep ceramic bowl with olive oil swirl.")
				append("imageBriefPortionScale", "Single generous bowl.")
				append("cuisine", "ITALIAN")
				append("dietaryPreferences", "VEGETARIAN")
				append("dietaryPreferences", "GLUTEN_FREE")
				append("appliances", "OVEN")
				append("appliances", "BLENDER")
				append("editorNotes", "Looks great")
				append("status", "IN_REVIEW")
			},
		)
		response.status shouldBe HttpStatusCode.OK
		response.bodyAsText() shouldContain "Saved draft #$draftId (IN_REVIEW)."

		val saved = repository.findById(draftId).shouldNotBeNull()
		saved.record.generatedTitle shouldBe "Roasted Tomato Basil Soup"
		saved.record.status shouldBe RecipeDraftStatus.IN_REVIEW
		saved.record.ingredientGroups.single().ingredients.single().text shouldBe "1 cup water"
		saved.record.generatedIngredientGroups.single().name shouldBe "Soup"
		saved.record.generatedIngredientGroups.single().ingredients.map { it.requirement } shouldContainExactly listOf(
			"REQUIRED",
			"OPTIONAL",
		)
		saved.record.generatedInstructionSteps shouldContainExactly listOf(
			"Roast tomatoes.",
			"Blend until smooth.",
		)
		saved.record.imageBrief?.heroIngredients shouldContainExactly listOf(
			"roasted tomato soup",
			"fresh basil leaves",
		)
		saved.record.imageBrief?.platingNotes shouldBe "Served steaming in a deep ceramic bowl with olive oil swirl."
		saved.record.imageBrief?.portionScale shouldBe "Single generous bowl."
		saved.record.dietaryPreferences shouldContainExactly listOf("VEGETARIAN", "GLUTEN_FREE")
		saved.record.appliances shouldContainExactly listOf("OVEN", "BLENDER")
		saved.editorNotes shouldBe "Looks great"
	}

	@Test
	fun `ai trigger routes regenerate steps and image on demand`() = testApplication {
		val db = createPortalTestDb()
		val draftId = insertDraft(db.dataSource, rawTitle = "Herb Omelette")
		val aiRepository = RecipeDraftAiRepository(db.dataSource)
		application {
			adminPortalModule(
				services = createTestServices(
					dataSource = db.dataSource,
					onGenerateSteps = { id ->
						aiRepository.saveGeneratedSteps(
							draftId = id,
							content = StandardizedRecipeContent(
								title = "Fluffy Herb Omelette",
								description = "Light folded omelette with chives.",
								ingredientGroups = listOf(
									DraftIngredientGroup(
										name = "",
										ingredients = listOf(
											DraftIngredientItem(text = "3 large eggs"),
											DraftIngredientItem(text = "1 tbsp chopped fresh chives"),
										),
									),
								),
								steps = listOf("Whisk eggs with herbs.", "Cook gently and fold."),
								imageBrief = RecipeImageBrief(
									heroIngredients = listOf("folded golden omelette", "fresh chopped chives"),
									platingNotes = "Folded neatly on a warm stoneware breakfast plate.",
									portionScale = "Single-serving omelette occupying half the plate.",
								),
							),
							warnings = emptyList(),
							model = "gemini-4-neon",
						)
						StepGenerationDraftResult(draftId = id, outcome = DraftGenerationOutcome.GENERATED)
					},
					onGenerateImage = { id ->
						aiRepository.saveGeneratedImage(
							draftId = id,
							imageUrl = "http://localhost:8080/uploads/recipes/ai-draft-$id-omelette.webp",
							model = "gemini-nano-banana-3",
						)
						ImageGenerationItemResult(
							id = id,
							title = "Fluffy Herb Omelette",
							target = ImageGenerationTarget.STAGING_DRAFTS,
							outcome = DraftGenerationOutcome.GENERATED,
							imageUrl = "http://localhost:8080/uploads/recipes/ai-draft-$id-omelette.webp",
						)
					},
				),
				uploadDirectory = Files.createTempDirectory("editor-ai"),
			)
		}

		val stepsResponse = client.post("/drafts/$draftId/generate-steps")
		stepsResponse.status shouldBe HttpStatusCode.OK
		val stepsHtml = stepsResponse.bodyAsText()
		stepsHtml shouldContain "Fluffy Herb Omelette"
		stepsHtml shouldContain "3 large eggs"
		stepsHtml shouldContain "AI Visual Plating Brief"
		stepsHtml shouldContain "folded golden omelette"
		stepsHtml shouldContain "Generated standardized steps"
		stepsHtml shouldContain "Side-by-Side Comparison"

		val imageResponse = client.post("/drafts/$draftId/generate-image")
		imageResponse.status shouldBe HttpStatusCode.OK
		imageResponse.bodyAsText() shouldContain "id=\"image-panel\""
		imageResponse.bodyAsText() shouldContain "/uploads/recipes/ai-draft-$draftId-omelette.webp"
		imageResponse.bodyAsText() shouldContain "Generated dish photo."
	}

	@Test
	fun `publish reject and delete routes update draft and live recipe state`() = testApplication {
		val db = createPortalTestDb()
		val draftId = insertDraft(
			dataSource = db.dataSource,
			rawTitle = "Lemon Risotto",
			generatedTitle = "Creamy Lemon Risotto",
			generatedStepsJson = """["Warm stock.", "Stir rice with stock until creamy."]""",
		)
		val rejectId = insertDraft(db.dataSource, rawTitle = "Bad Draft")
		val repository = RecipeDraftReviewRepository(db.dataSource)
		application {
			adminPortalModule(
				services = createTestServices(db.dataSource),
				uploadDirectory = Files.createTempDirectory("editor-actions"),
			)
		}

		val approveResponse = client.post("/drafts/$draftId/approve")
		approveResponse.status shouldBe HttpStatusCode.OK
		approveResponse.bodyAsText() shouldContain "marked APPROVED"
		repository.findById(draftId).shouldNotBeNull().record.status shouldBe RecipeDraftStatus.APPROVED

		val publishResponse = client.post("/drafts/$draftId/publish")
		publishResponse.status shouldBe HttpStatusCode.OK
		publishResponse.bodyAsText() shouldContain "Published to local recipes"
		val publishedDraft = repository.findById(draftId).shouldNotBeNull()
		publishedDraft.record.status shouldBe RecipeDraftStatus.PUBLISHED
		publishedDraft.record.publishedRecipeId.shouldNotBeNull()

		val batchDraftId = insertDraft(
			dataSource = db.dataSource,
			rawTitle = "Batch Soup",
			generatedTitle = "Roasted Batch Soup",
			generatedStepsJson = """["Simmer soup."]""",
		)
		client.post("/drafts/$batchDraftId/approve").status shouldBe HttpStatusCode.OK
		val batchPublishResponse = client.post("/drafts/publish-approved")
		batchPublishResponse.status shouldBe HttpStatusCode.OK
		batchPublishResponse.bodyAsText() shouldContain "Published 1 approved draft(s)."
		repository.findById(batchDraftId).shouldNotBeNull().record.status shouldBe RecipeDraftStatus.PUBLISHED

		val rejectResponse = client.submitForm(
			url = "/drafts/$rejectId/reject",
			formParameters = parameters { append("editorNotes", "Low quality source") },
		)
		rejectResponse.status shouldBe HttpStatusCode.OK
		rejectResponse.bodyAsText() shouldContain "marked REJECTED"
		repository.findById(rejectId).shouldNotBeNull().record.status shouldBe RecipeDraftStatus.REJECTED

		val deleteResponse = client.delete("/drafts/$rejectId") {
			header("HX-Request", "true")
		}
		deleteResponse.status shouldBe HttpStatusCode.OK
		deleteResponse.headers["HX-Redirect"] shouldBe "/drafts"
		repository.findById(rejectId).shouldBeNull()
	}

	private fun createTestServices(
		dataSource: DataSource,
		onGenerateSteps: (Int) -> StepGenerationDraftResult = { id ->
			StepGenerationDraftResult(draftId = id, outcome = DraftGenerationOutcome.SKIPPED)
		},
		onGenerateImage: (Int) -> ImageGenerationItemResult = { id ->
			ImageGenerationItemResult(
				id = id,
				title = "",
				target = ImageGenerationTarget.STAGING_DRAFTS,
				outcome = DraftGenerationOutcome.SKIPPED,
			)
		},
	): AdminPortalServices {
		val draftRepository = RecipeDraftReviewRepository(dataSource)
		val publishService = RecipeDraftPublishService(
			dataSource = dataSource,
			draftRepository = draftRepository,
			nutritionCalculator = { recipeId ->
				RecipeNutritionPersistResult(
					recipeId = recipeId,
					totals = null,
					ingredientCount = 1,
					issues = emptyList(),
				)
			},
		)
		return AdminPortalServices(
			draftRepository = draftRepository,
			publishService = publishService,
			generateSteps = onGenerateSteps,
			generateImage = onGenerateImage,
		)
	}

	private fun createPortalTestDb(): Db {
		val dbName = "editor_${UUID.randomUUID().toString().replace("-", "_")}"
		val config = HikariConfig().apply {
			jdbcUrl = "jdbc:h2:mem:$dbName;MODE=PostgreSQL;DATABASE_TO_LOWER=TRUE;DB_CLOSE_DELAY=-1"
			username = "sa"
			password = ""
			maximumPoolSize = 2
		}
		return Db.fromDataSource(HikariDataSource(config))
	}

	private fun insertDraft(
		dataSource: DataSource,
		rawTitle: String,
		generatedTitle: String? = null,
		generatedStepsJson: String? = null,
	): Int = dataSource.connection.use { connection ->
		connection.prepareStatement(
			"""
			INSERT INTO recipe_drafts (
				status,
				raw_title,
				raw_ingredients_json,
				generated_title,
				generated_instruction_steps_json
			) VALUES ('AI_GENERATED', ?, ?, ?, ?)
			""".trimIndent(),
			Statement.RETURN_GENERATED_KEYS,
		).use { statement ->
			statement.setString(1, rawTitle)
			statement.setString(2, """[{"name":"","ingredients":[{"text":"1 cup water","requirement":"REQUIRED"}]}]""")
			statement.setString(3, generatedTitle)
			statement.setString(4, generatedStepsJson)
			statement.executeUpdate()
			statement.generatedKeys.use { rs ->
				rs.next()
				rs.getInt(1)
			}
		}
	}
}
