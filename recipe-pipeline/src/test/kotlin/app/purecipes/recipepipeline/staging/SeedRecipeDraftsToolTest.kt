package app.purecipes.recipepipeline.staging

import app.purecipes.backend.db.RecipeContentStatus
import app.purecipes.backend.db.RecipeDraftStatus
import app.purecipes.recipepipeline.common.createInMemoryDb
import io.kotest.matchers.collections.shouldHaveSize
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import java.sql.Connection
import java.sql.Statement
import kotlin.test.Test

class SeedRecipeDraftsToolTest {

	@Test
	fun seedLegacyRecipesPopulatesDraftsSkipsNonLegacyAndIsIdempotent() {
		val db = createInMemoryDb("seed_recipe_drafts")
		val dataSource = db.dataSource

		val legacyId = dataSource.connection.use { connection ->
			val id = insertRecipe(
				connection = connection,
				title = "Legacy Pasta",
				sourceUrl = "https://example.com/legacy-pasta",
				contentStatus = RecipeContentStatus.LEGACY_SCRAPED,
				createdByUserId = null,
			)
			insertIngredientGroupAndItems(connection, id)
			insertInstructionSteps(connection, id, listOf("Boil water.", "Cook pasta."))
			insertRecipe(
				connection = connection,
				title = "Open Source Soup",
				sourceUrl = "https://example.com/open-soup",
				contentStatus = RecipeContentStatus.OPEN_SOURCE,
				createdByUserId = null,
			)
			insertRecipe(
				connection = connection,
				title = "Approved Salad",
				sourceUrl = "https://example.com/approved-salad",
				contentStatus = RecipeContentStatus.APPROVED,
				createdByUserId = null,
			)
			val userId = insertUser(connection)
			insertRecipe(
				connection = connection,
				title = "User Recipe",
				sourceUrl = null,
				contentStatus = RecipeContentStatus.USER_CREATED,
				createdByUserId = userId,
			)
			id
		}

		val tool = SeedRecipeDraftsTool(dataSource)

		val dryRunSummary = tool.seedLegacyRecipes(SeedRecipeDraftsOptions(dryRun = true))
		dryRunSummary.scannedLegacyRecipes shouldBe 1
		dryRunSummary.seededCount shouldBe 1
		dryRunSummary.skippedExistingCount shouldBe 0
		dryRunSummary.seededDraftIds shouldHaveSize 0

		val firstRun = tool.seedLegacyRecipes()
		firstRun.scannedLegacyRecipes shouldBe 1
		firstRun.seededCount shouldBe 1
		firstRun.skippedExistingCount shouldBe 0
		firstRun.seededDraftIds shouldHaveSize 1

		dataSource.connection.use { connection ->
			connection.createStatement().use { statement ->
				statement.executeQuery(
					"SELECT source_url, published_recipe_id, status, raw_title, " +
						"raw_ingredients_json, raw_instruction_steps_json " +
						"FROM recipe_drafts WHERE id = ${firstRun.seededDraftIds.single()}",
				).use { rs ->
					rs.next() shouldBe true
					rs.getString("source_url") shouldBe "https://example.com/legacy-pasta"
					rs.getInt("published_recipe_id") shouldBe legacyId
					rs.getString("status") shouldBe RecipeDraftStatus.RAW.name
					rs.getString("raw_title") shouldBe "Legacy Pasta"
					rs.getString("raw_ingredients_json") shouldContain "200g spaghetti"
					rs.getString("raw_ingredients_json") shouldContain "OPTIONAL"
					rs.getString("raw_instruction_steps_json") shouldContain "Boil water."
				}
			}
		}

		val secondRun = tool.seedLegacyRecipes()
		secondRun.scannedLegacyRecipes shouldBe 1
		secondRun.seededCount shouldBe 0
		secondRun.skippedExistingCount shouldBe 1
	}

	@Test
	fun seedLegacyRecipesRespectsLimitAndIdRange() {
		val db = createInMemoryDb("seed_recipe_drafts_limit")
		val dataSource = db.dataSource

		val ids = dataSource.connection.use { connection ->
			(1..3).map { index ->
				insertRecipe(
					connection = connection,
					title = "Legacy Recipe $index",
					sourceUrl = "https://example.com/legacy-$index",
					contentStatus = RecipeContentStatus.LEGACY_SCRAPED,
					createdByUserId = null,
				)
			}
		}

		val tool = SeedRecipeDraftsTool(dataSource)
		val limited = tool.seedLegacyRecipes(
			SeedRecipeDraftsOptions(
				limit = 1,
				minRecipeId = ids[1],
				maxRecipeId = ids[2],
			),
		)
		limited.scannedLegacyRecipes shouldBe 2
		limited.seededCount shouldBe 1
		limited.skippedExistingCount shouldBe 0

		val remaining = tool.seedLegacyRecipes(
			SeedRecipeDraftsOptions(
				minRecipeId = ids[1],
				maxRecipeId = ids[2],
			),
		)
		remaining.scannedLegacyRecipes shouldBe 2
		remaining.seededCount shouldBe 1
		remaining.skippedExistingCount shouldBe 1
	}

	@Test
	fun seedLegacyRecipesSkipsSyndicatedBaSynDuplicatesButKeepsDistinctSameTitleRecipes() {
		val db = createInMemoryDb("seed_recipe_drafts_dedupe")
		val dataSource = db.dataSource

		dataSource.connection.use { connection ->
			insertRecipe(
				connection = connection,
				title = "Spiced Lentil and Carrot Salad",
				sourceUrl = "https://www.bonappetit.com/recipe/spiced-lentil-carrot-salad",
				contentStatus = RecipeContentStatus.LEGACY_SCRAPED,
				createdByUserId = null,
			)
			insertRecipe(
				connection = connection,
				title = "Spiced Lentil and Carrot Salad",
				sourceUrl = "https://www.epicurious.com/recipes/food/views/ba-syn-spiced-lentil-carrot-salad",
				contentStatus = RecipeContentStatus.LEGACY_SCRAPED,
				createdByUserId = null,
			)
			insertRecipe(
				connection = connection,
				title = "Chocolate Chip Cookies",
				sourceUrl = "https://site-a.example.com/chocolate-chip-cookies",
				contentStatus = RecipeContentStatus.LEGACY_SCRAPED,
				createdByUserId = null,
			)
			insertRecipe(
				connection = connection,
				title = "Chocolate Chip Cookies",
				sourceUrl = "https://site-b.example.com/classic-chocolate-chip-cookies",
				contentStatus = RecipeContentStatus.LEGACY_SCRAPED,
				createdByUserId = null,
			)
		}

		val summary = SeedRecipeDraftsTool(dataSource).seedLegacyRecipes()
		summary.scannedLegacyRecipes shouldBe 4
		summary.seededCount shouldBe 3
		summary.skippedExistingCount shouldBe 1
	}

	private fun insertUser(connection: Connection): Long =
		connection.prepareStatement(
			"INSERT INTO app_users (provider, external_user_id, email, display_name) " +
				"VALUES ('EMAIL', 'u1', 'u1@example.com', 'User One')",
			Statement.RETURN_GENERATED_KEYS,
		).use { statement ->
			statement.executeUpdate()
			statement.generatedKeys.use { keys ->
				keys.next()
				keys.getLong(1)
			}
		}

	private fun insertRecipe(
		connection: Connection,
		title: String,
		sourceUrl: String?,
		contentStatus: RecipeContentStatus,
		createdByUserId: Long?,
	): Int =
		connection.prepareStatement(
			"""
			INSERT INTO recipes (title, source_url, content_status, created_by_user_id)
			VALUES (?, ?, ?, ?)
			""".trimIndent(),
			Statement.RETURN_GENERATED_KEYS,
		).use { statement ->
			statement.setString(1, title)
			statement.setString(2, sourceUrl)
			statement.setString(3, contentStatus.name)
			if (createdByUserId == null) {
				statement.setNull(4, java.sql.Types.BIGINT)
			} else {
				statement.setLong(4, createdByUserId)
			}
			statement.executeUpdate()
			statement.generatedKeys.use { keys ->
				keys.next()
				keys.getInt(1)
			}
		}

	private fun insertIngredientGroupAndItems(connection: Connection, recipeId: Int) {
		val groupId = connection.prepareStatement(
			"INSERT INTO ingredient_groups (recipe_id, name, order_index) VALUES (?, ?, ?)",
			Statement.RETURN_GENERATED_KEYS,
		).use { statement ->
			statement.setInt(1, recipeId)
			statement.setString(2, "Main")
			statement.setInt(3, 0)
			statement.executeUpdate()
			statement.generatedKeys.use { keys ->
				keys.next()
				keys.getInt(1)
			}
		}
		connection.prepareStatement(
			"INSERT INTO ingredients (ingredient_group_id, ingredient, order_index, requirement) VALUES (?, ?, ?, ?)",
		).use { statement ->
			statement.setInt(1, groupId)
			statement.setString(2, "200g spaghetti")
			statement.setInt(3, 0)
			statement.setString(4, "REQUIRED")
			statement.addBatch()

			statement.setInt(1, groupId)
			statement.setString(2, "1 tbsp basil")
			statement.setInt(3, 1)
			statement.setString(4, "OPTIONAL")
			statement.addBatch()

			statement.executeBatch()
		}
	}

	private fun insertInstructionSteps(connection: Connection, recipeId: Int, steps: List<String>) {
		connection.prepareStatement(
			"INSERT INTO instruction_steps (recipe_id, step, order_index) VALUES (?, ?, ?)",
		).use { statement ->
			steps.forEachIndexed { index, step ->
				statement.setInt(1, recipeId)
				statement.setString(2, step)
				statement.setInt(3, index)
				statement.addBatch()
			}
			statement.executeBatch()
		}
	}
}
