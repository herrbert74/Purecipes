package app.purecipes.backend.drafts

import app.purecipes.backend.ai.recipe.DraftIngredientGroup
import app.purecipes.backend.ai.recipe.DraftIngredientItem
import app.purecipes.backend.ai.recipe.RecipeImageBrief
import app.purecipes.backend.createInMemoryDb
import app.purecipes.backend.db.RecipeDraftStatus
import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.collections.shouldHaveSize
import io.kotest.matchers.nulls.shouldBeNull
import io.kotest.matchers.nulls.shouldNotBeNull
import io.kotest.matchers.shouldBe
import java.sql.Statement
import javax.sql.DataSource
import kotlin.test.Test

class RecipeDraftReviewRepositoryTest {

	@Test
	fun `listDrafts filters by status search cuisine image and warnings`() {
		val db = createInMemoryDb("editorial_repo_filters")
		val pastaId = insertDraft(
			dataSource = db.dataSource,
			rawTitle = "Classic Garlic Pasta",
			generatedTitle = "Garlic Olive Oil Pasta",
			cuisine = "Italian",
			status = RecipeDraftStatus.AI_GENERATED,
			generatedStepsJson = """["Boil pasta.", "Toss with garlic."]""",
			generatedImageUrl = "http://localhost:8080/uploads/recipes/ai-draft-1.webp",
			warningsJson = """[{"category":"MISSING_INGREDIENT","severity":"WARNING","message":"Missing parsley"}]""",
			sourceUrl = "https://example.com/garlic-pasta",
		)
		val curryId = insertDraft(
			dataSource = db.dataSource,
			rawTitle = "Weeknight Chickpea Curry",
			generatedTitle = null,
			cuisine = "Indian",
			status = RecipeDraftStatus.RAW,
			generatedStepsJson = null,
			generatedImageUrl = null,
			warningsJson = "[]",
			sourceUrl = "https://example.com/chickpea-curry",
		)
		val repository = RecipeDraftReviewRepository(db.dataSource)

		val allPage = repository.listDrafts()
		allPage.totalCount shouldBe 2
		allPage.statusCounts[RecipeDraftStatus.AI_GENERATED] shouldBe 1
		allPage.statusCounts[RecipeDraftStatus.RAW] shouldBe 1
		allPage.cuisines shouldContainExactly listOf("Indian", "Italian")

		val byStatus = repository.listDrafts(RecipeDraftQuery(status = RecipeDraftStatus.AI_GENERATED))
		byStatus.items.map(RecipeDraftSummary::id) shouldContainExactly listOf(pastaId)
		byStatus.items.single().warningCount shouldBe 1
		byStatus.items.single().hasGeneratedImage shouldBe true

		val bySearch = repository.listDrafts(RecipeDraftQuery(searchQuery = "chickpea"))
		bySearch.items.map(RecipeDraftSummary::id) shouldContainExactly listOf(curryId)

		val byCuisine = repository.listDrafts(RecipeDraftQuery(cuisine = "italian"))
		byCuisine.items.map(RecipeDraftSummary::id) shouldContainExactly listOf(pastaId)

		val missingImage = repository.listDrafts(
			RecipeDraftQuery(imageFilter = DraftImageFilter.MISSING_IMAGE),
		)
		missingImage.items.map(RecipeDraftSummary::id) shouldContainExactly listOf(curryId)

		val hasWarnings = repository.listDrafts(
			RecipeDraftQuery(warningFilter = DraftWarningFilter.HAS_WARNINGS),
		)
		hasWarnings.items.map(RecipeDraftSummary::id) shouldContainExactly listOf(pastaId)

		val noWarnings = repository.listDrafts(
			RecipeDraftQuery(warningFilter = DraftWarningFilter.NO_WARNINGS),
		)
		noWarnings.items.map(RecipeDraftSummary::id) shouldContainExactly listOf(curryId)
	}

	@Test
	fun `saveEdits rejectDraft and deleteDraft persist changes cleanly`() {
		val db = createInMemoryDb("editorial_repo_mutations")
		val draftId = insertDraft(
			dataSource = db.dataSource,
			rawTitle = "Raw Tomato Soup",
			cuisine = "French",
			status = RecipeDraftStatus.AI_GENERATED,
		)
		val repository = RecipeDraftReviewRepository(db.dataSource)

		val saved = repository.saveEdits(
			draftId = draftId,
			update = RecipeDraftUpdate(
				generatedTitle = "Roasted Tomato Basil Soup",
				generatedDescription = "Velvety roasted tomato soup with fresh basil.",
				ingredientGroups = listOf(
					DraftIngredientGroup(
						name = "Soup",
						ingredients = listOf(
							DraftIngredientItem(text = "800 g ripe tomatoes"),
							DraftIngredientItem(text = "2 tbsp olive oil"),
						),
					),
				),
				generatedInstructionSteps = listOf("Roast the tomatoes.", "Blend with basil until smooth."),
				generatedImageUrl = "http://localhost:8080/uploads/recipes/ai-draft-1-soup.webp",
				imageBrief = RecipeImageBrief(
					heroIngredients = listOf("velvety roasted tomato soup", "fresh basil leaves", "olive oil drizzle"),
					platingNotes = "Served steaming in a deep matte stoneware bowl.",
					portionScale = "One single-serving ceramic soup bowl.",
				),
				totalTime = 45,
				prepTime = 15,
				cookTime = 30,
				yields = "4 servings",
				language = "en",
				cuisine = "Italian",
				mealType = "Lunch",
				difficulty = "Easy",
				cookingMethod = "Roast",
				dietaryPreferences = listOf("Vegetarian", "Gluten-Free"),
				tags = listOf("soup", "tomato"),
				appliances = listOf("Oven", "Blender"),
				measurementSystem = "METRIC",
				editorNotes = "Checked seasoning and roasting time.",
				status = RecipeDraftStatus.IN_REVIEW,
			),
		)
		saved shouldBe true

		val detail = repository.findById(draftId).shouldNotBeNull()
		detail.record.generatedTitle shouldBe "Roasted Tomato Basil Soup"
		detail.record.generatedDescription shouldBe "Velvety roasted tomato soup with fresh basil."
		detail.record.ingredientGroups shouldHaveSize 1
		detail.record.ingredientGroups.single().ingredients.single().text shouldBe "1 cup water"
		detail.record.generatedIngredientGroups shouldHaveSize 1
		detail.record.generatedIngredientGroups.single().ingredients shouldHaveSize 2
		detail.record.effectiveIngredientGroups.single().ingredients shouldHaveSize 2
		detail.record.generatedInstructionSteps shouldContainExactly listOf(
			"Roast the tomatoes.",
			"Blend with basil until smooth.",
		)
		detail.record.imageBrief?.heroIngredients shouldContainExactly listOf(
			"velvety roasted tomato soup",
			"fresh basil leaves",
			"olive oil drizzle",
		)
		detail.record.imageBrief?.portionScale shouldBe "One single-serving ceramic soup bowl."
		detail.record.cuisine shouldBe "Italian"
		detail.record.dietaryPreferences shouldContainExactly listOf("Vegetarian", "Gluten-Free")
		detail.record.appliances shouldContainExactly listOf("Oven", "Blender")
		detail.record.status shouldBe RecipeDraftStatus.IN_REVIEW
		detail.editorNotes shouldBe "Checked seasoning and roasting time."

		repository.rejectDraft(draftId, "Duplicate dish") shouldBe true
		val rejected = repository.findById(draftId).shouldNotBeNull()
		rejected.record.status shouldBe RecipeDraftStatus.REJECTED
		rejected.editorNotes shouldBe "Duplicate dish"

		repository.deleteDraft(draftId) shouldBe true
		repository.findById(draftId).shouldBeNull()
	}

	private fun insertDraft(
		dataSource: DataSource,
		rawTitle: String,
		generatedTitle: String? = null,
		cuisine: String? = null,
		status: RecipeDraftStatus = RecipeDraftStatus.RAW,
		generatedStepsJson: String? = null,
		generatedImageUrl: String? = null,
		warningsJson: String? = null,
		sourceUrl: String? = null,
	): Int = dataSource.connection.use { connection ->
		connection.prepareStatement(
			"""
			INSERT INTO recipe_drafts (
				source_url,
				status,
				raw_title,
				raw_ingredients_json,
				cuisine,
				generated_title,
				generated_instruction_steps_json,
				generated_image_url,
				ai_validation_warnings_json
			) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)
			""".trimIndent(),
			Statement.RETURN_GENERATED_KEYS,
		).use { statement ->
			statement.setString(1, sourceUrl)
			statement.setString(2, status.name)
			statement.setString(3, rawTitle)
			statement.setString(4, """[{"name":"","ingredients":[{"text":"1 cup water","requirement":"REQUIRED"}]}]""")
			statement.setString(5, cuisine)
			statement.setString(6, generatedTitle)
			statement.setString(7, generatedStepsJson)
			statement.setString(8, generatedImageUrl)
			statement.setString(9, warningsJson)
			statement.executeUpdate()
			statement.generatedKeys.use { rs ->
				rs.next()
				rs.getInt(1)
			}
		}
	}
}
