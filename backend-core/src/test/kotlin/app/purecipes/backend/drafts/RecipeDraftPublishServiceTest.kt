package app.purecipes.backend.drafts

import app.purecipes.backend.createInMemoryDb
import app.purecipes.backend.db.RecipeContentStatus
import app.purecipes.backend.db.RecipeDraftStatus
import app.purecipes.backend.feature.nutrition.RecipeNutritionPersistResult
import com.github.michaelbull.result.get
import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.nulls.shouldBeNull
import io.kotest.matchers.nulls.shouldNotBeNull
import io.kotest.matchers.shouldBe
import java.sql.Statement
import javax.sql.DataSource
import kotlin.test.Test

class RecipeDraftPublishServiceTest {

	@Test
	fun `publishDraft inserts new approved recipe and links published_recipe_id`() {
		val db = createInMemoryDb("editorial_publish_new")
		val draftId = insertDraft(
			dataSource = db.dataSource,
			sourceUrl = "https://example.com/lemon-risotto",
			publishedRecipeId = null,
			rawTitle = "Original Lemon Risotto",
			rawDescription = "Original publisher blurb that must not be published.",
			rawImageUrl = "https://thirdparty.example.com/photo.jpg",
			generatedTitle = "Creamy Lemon Risotto",
			generatedDescription = "Bright, creamy risotto finished with lemon zest.",
			generatedStepsJson = """["Warm the stock.", "Toast arborio rice and stir in stock gradually."]""",
			generatedImageUrl = "http://localhost:8080/uploads/recipes/ai-draft-1-lemon-risotto.webp",
		)
		var nutritionRecipeId: Int? = null
		val service = RecipeDraftPublishService(
			dataSource = db.dataSource,
			nutritionCalculator = { recipeId ->
				nutritionRecipeId = recipeId
				RecipeNutritionPersistResult(
					recipeId = recipeId,
					totals = null,
					ingredientCount = 2,
					issues = emptyList(),
				)
			},
		)

		val outcome = service.publishDraft(draftId = draftId, calculateNutrition = true)
		outcome.isOk shouldBe true
		val result = outcome.get().shouldNotBeNull()
		result.updatedInPlace shouldBe false
		nutritionRecipeId shouldBe result.recipeId
		result.nutritionResult?.ingredientCount shouldBe 2

		val draft = RecipeDraftReviewRepository(db.dataSource).findById(draftId)!!
		draft.record.status shouldBe RecipeDraftStatus.PUBLISHED
		draft.record.publishedRecipeId shouldBe result.recipeId

		db.dataSource.connection.use { connection ->
			connection.prepareStatement(
				"SELECT title, description, image_url, content_status, source_url FROM recipes WHERE id = ?",
			).use { statement ->
				statement.setInt(1, result.recipeId)
				statement.executeQuery().use { rs ->
					rs.next() shouldBe true
					rs.getString("title") shouldBe "Creamy Lemon Risotto"
					rs.getString("description") shouldBe "Bright, creamy risotto finished with lemon zest."
					rs.getString("image_url") shouldBe
						"http://localhost:8080/uploads/recipes/ai-draft-1-lemon-risotto.webp"
					rs.getString("content_status") shouldBe RecipeContentStatus.APPROVED.name
					rs.getString("source_url") shouldBe "https://example.com/lemon-risotto"
				}
			}
			loadSteps(connection, result.recipeId) shouldContainExactly listOf(
				"Warm the stock.",
				"Toast arborio rice and stir in stock gradually.",
			)
			loadIngredients(connection, result.recipeId) shouldContainExactly listOf(
				"300 g arborio rice",
				"1 lemon",
			)
		}
	}

	@Test
	fun `publishDraft updates existing legacy recipe in place preserving recipe id`() {
		val db = createInMemoryDb("editorial_publish_inplace")
		val existingRecipeId = insertLegacyRecipe(
			dataSource = db.dataSource,
			title = "Legacy Scraped Soup",
			sourceUrl = "https://example.com/legacy-soup",
		)
		val draftId = insertDraft(
			dataSource = db.dataSource,
			sourceUrl = "https://example.com/legacy-soup",
			publishedRecipeId = existingRecipeId,
			rawTitle = "Legacy Scraped Soup",
			rawDescription = "Verbatim third-party headnote.",
			rawImageUrl = "https://thirdparty.example.com/legacy.jpg",
			generatedTitle = "Purecipes Roasted Tomato Soup",
			generatedDescription = null,
			generatedStepsJson = """["Roast tomatoes at 200C.", "Blend smooth and season."]""",
			generatedImageUrl = null,
		)
		val service = RecipeDraftPublishService(db.dataSource)

		val outcome = service.publishDraft(draftId = draftId, calculateNutrition = false)
		outcome.isOk shouldBe true
		val result = outcome.get().shouldNotBeNull()
		result.updatedInPlace shouldBe true
		result.recipeId shouldBe existingRecipeId

		db.dataSource.connection.use { connection ->
			connection.prepareStatement(
				"SELECT title, description, image_url, content_status FROM recipes WHERE id = ?",
			).use { statement ->
				statement.setInt(1, existingRecipeId)
				statement.executeQuery().use { rs ->
					rs.next() shouldBe true
					rs.getString("title") shouldBe "Purecipes Roasted Tomato Soup"
					rs.getString("description").shouldBeNull()
					rs.getString("image_url").shouldBeNull()
					rs.getString("content_status") shouldBe RecipeContentStatus.APPROVED.name
				}
			}
			loadSteps(connection, existingRecipeId) shouldContainExactly listOf(
				"Roast tomatoes at 200C.",
				"Blend smooth and season.",
			)
		}
	}

	@Test
	fun `publishDraft prefers generated ingredients over raw ingredients when present`() {
		val db = createInMemoryDb("editorial_publish_generated_ingredients")
		val draftId = insertDraft(
			dataSource = db.dataSource,
			sourceUrl = "https://example.com/roasted-walnut-veg",
			publishedRecipeId = null,
			rawTitle = "Roasted Vegetables with California Walnuts",
			generatedTitle = "Roasted Vegetables with Walnuts",
			generatedDescription = "Tender-crisp roasted vegetables tossed with toasted walnuts.",
			generatedIngredientsJson = """
				[{"name":"Main","ingredients":[
					{"text":"4 ounces baby portobello mushrooms, halved","requirement":"REQUIRED"},
					{"text":"1/2 cup walnuts, coarsely chopped","requirement":"REQUIRED"}
				]}]
			""".trimIndent(),
			generatedStepsJson = """["Roast vegetables.", "Toss with walnuts."]""",
			generatedImageUrl = "http://localhost:8080/uploads/recipes/ai-draft-2.webp",
		)
		val service = RecipeDraftPublishService(dataSource = db.dataSource)

		val outcome = service.publishDraft(draftId = draftId, calculateNutrition = false)
		outcome.isOk shouldBe true
		val result = outcome.get().shouldNotBeNull()

		db.dataSource.connection.use { connection ->
			loadIngredients(connection, result.recipeId) shouldContainExactly listOf(
				"4 ounces baby portobello mushrooms, halved",
				"1/2 cup walnuts, coarsely chopped",
			)
		}
	}

	@Test
	fun `publishDraft rejects drafts without generated steps or required image`() {
		val db = createInMemoryDb("editorial_publish_validation")
		val noStepsDraftId = insertDraft(
			dataSource = db.dataSource,
			sourceUrl = "https://example.com/no-steps",
			publishedRecipeId = null,
			rawTitle = "Unprocessed Recipe",
			generatedStepsJson = null,
			generatedImageUrl = null,
		)
		val noImageDraftId = insertDraft(
			dataSource = db.dataSource,
			sourceUrl = "https://example.com/no-image",
			publishedRecipeId = null,
			rawTitle = "No Image Recipe",
			generatedStepsJson = """["Cook until done."]""",
			generatedImageUrl = null,
		)
		val service = RecipeDraftPublishService(db.dataSource)

		service.publishDraft(noStepsDraftId, calculateNutrition = false).isErr shouldBe true
		service.publishDraft(
			draftId = noImageDraftId,
			calculateNutrition = false,
			requireGeneratedImage = true,
		).isErr shouldBe true
	}

	private fun insertLegacyRecipe(
		dataSource: DataSource,
		title: String,
		sourceUrl: String,
	): Int = dataSource.connection.use { connection ->
		connection.prepareStatement(
			"""
			INSERT INTO recipes (title, description, image_url, source_url, content_status)
			VALUES (?, 'Old scraped blurb', 'https://thirdparty.example.com/old.jpg', ?, 'LEGACY_SCRAPED')
			""".trimIndent(),
			Statement.RETURN_GENERATED_KEYS,
		).use { statement ->
			statement.setString(1, title)
			statement.setString(2, sourceUrl)
			statement.executeUpdate()
			statement.generatedKeys.use { rs ->
				rs.next()
				rs.getInt(1)
			}
		}
	}

	private fun insertDraft(
		dataSource: DataSource,
		sourceUrl: String?,
		publishedRecipeId: Int?,
		rawTitle: String,
		rawDescription: String? = null,
		rawImageUrl: String? = null,
		generatedTitle: String? = null,
		generatedDescription: String? = null,
		generatedIngredientsJson: String? = null,
		generatedStepsJson: String?,
		generatedImageUrl: String?,
	): Int = dataSource.connection.use { connection ->
		connection.prepareStatement(
			"""
			INSERT INTO recipe_drafts (
				source_url,
				published_recipe_id,
				status,
				raw_title,
				raw_description,
				raw_ingredients_json,
				raw_image_url,
				generated_title,
				generated_description,
				generated_ingredients_json,
				generated_instruction_steps_json,
				generated_image_url
			) VALUES (?, ?, 'AI_GENERATED', ?, ?, ?, ?, ?, ?, ?, ?, ?)
			""".trimIndent(),
			Statement.RETURN_GENERATED_KEYS,
		).use { statement ->
			statement.setString(1, sourceUrl)
			if (publishedRecipeId == null) {
				statement.setNull(2, java.sql.Types.INTEGER)
			} else {
				statement.setInt(2, publishedRecipeId)
			}
			statement.setString(3, rawTitle)
			statement.setString(4, rawDescription)
			statement.setString(
				5,
				"""
				[{"name":"Main","ingredients":[
					{"text":"300 g arborio rice","requirement":"REQUIRED"},
					{"text":"1 lemon","requirement":"REQUIRED"}
				]}]
				""".trimIndent(),
			)
			statement.setString(6, rawImageUrl)
			statement.setString(7, generatedTitle)
			statement.setString(8, generatedDescription)
			statement.setString(9, generatedIngredientsJson)
			statement.setString(10, generatedStepsJson)
			statement.setString(11, generatedImageUrl)
			statement.executeUpdate()
			statement.generatedKeys.use { rs ->
				rs.next()
				rs.getInt(1)
			}
		}
	}

	private fun loadSteps(connection: java.sql.Connection, recipeId: Int): List<String> =
		connection.prepareStatement(
			"SELECT step FROM instruction_steps WHERE recipe_id = ? ORDER BY order_index ASC",
		).use { statement ->
			statement.setInt(1, recipeId)
			statement.executeQuery().use { rs ->
				buildList {
					while (rs.next()) {
						add(rs.getString(1))
					}
				}
			}
		}

	private fun loadIngredients(connection: java.sql.Connection, recipeId: Int): List<String> =
		connection.prepareStatement(
			"""
			SELECT i.ingredient
			FROM ingredients i
			JOIN ingredient_groups g ON g.id = i.ingredient_group_id
			WHERE g.recipe_id = ?
			ORDER BY g.order_index ASC, i.order_index ASC
			""".trimIndent(),
		).use { statement ->
			statement.setInt(1, recipeId)
			statement.executeQuery().use { rs ->
				buildList {
					while (rs.next()) {
						add(rs.getString(1))
					}
				}
			}
		}
}
