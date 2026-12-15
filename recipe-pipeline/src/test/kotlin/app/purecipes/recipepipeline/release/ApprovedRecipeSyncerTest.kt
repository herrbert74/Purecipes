package app.purecipes.recipepipeline.release

import app.purecipes.backend.db.RecipeContentStatus
import app.purecipes.recipepipeline.common.createInMemoryDb
import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.shouldBe
import java.nio.file.Files
import java.sql.Connection
import java.sql.Statement
import javax.sql.DataSource
import kotlin.test.Test

class ApprovedRecipeSyncerTest {

	@Test
	fun `sync updates existing target recipe preserving id inserts new and rewrites image urls`() {
		val sourceDb = createInMemoryDb("approved_sync_source")
		val targetDb = createInMemoryDb("approved_sync_target")

		val existingTargetId = insertRecipe(
			dataSource = targetDb.dataSource,
			title = "Old Legacy Soup",
			sourceUrl = "https://example.com/tomato-soup",
			imageUrl = "https://thirdparty.example.com/old.jpg",
			contentStatus = RecipeContentStatus.LEGACY_SCRAPED,
		)
		insertRecipe(
			dataSource = sourceDb.dataSource,
			title = "Purecipes Roasted Tomato Soup",
			sourceUrl = "https://example.com/tomato-soup",
			imageUrl = "http://localhost:8080/uploads/recipes/ai-draft-1-tomato-soup.webp",
			contentStatus = RecipeContentStatus.APPROVED,
			cuisine = "Italian",
			ingredients = listOf("800 g tomatoes", "2 tbsp olive oil"),
			steps = listOf("Roast tomatoes.", "Blend until smooth."),
		)
		insertRecipe(
			dataSource = sourceDb.dataSource,
			title = "Open Source Lentil Stew",
			sourceUrl = "https://example.com/lentil-stew",
			imageUrl = "/uploads/recipes/ai-recipe-2-lentil-stew.webp",
			contentStatus = RecipeContentStatus.OPEN_SOURCE,
			cuisine = "Mediterranean",
			ingredients = listOf("250 g lentils"),
			steps = listOf("Simmer lentils until tender."),
		)
		insertRecipe(
			dataSource = sourceDb.dataSource,
			title = "Unconverted Legacy Recipe",
			sourceUrl = "https://example.com/still-legacy",
			imageUrl = "http://localhost:8080/uploads/recipes/should-not-sync.webp",
			contentStatus = RecipeContentStatus.LEGACY_SCRAPED,
		)

		val manifestPath = Files.createTempFile("approved-images", ".txt")
		var nutritionSyncedIds = emptyList<Int>()
		val syncer = ApprovedRecipeSyncer(
			sourceDataSource = sourceDb.dataSource,
			targetDataSource = targetDb.dataSource,
			nutritionCalculator = { ids -> nutritionSyncedIds = ids },
		)

		val summary = syncer.sync(
			ApprovedRecipeSyncOptions(
				publicBaseUrl = "https://api.purecipes.app",
				imageManifestPath = manifestPath,
			),
		)

		summary.scannedCount shouldBe 2
		summary.updatedCount shouldBe 1
		summary.insertedCount shouldBe 1
		summary.referencedImageFiles shouldContainExactly listOf(
			"ai-draft-1-tomato-soup.webp",
			"ai-recipe-2-lentil-stew.webp",
		)
		nutritionSyncedIds shouldBe summary.syncedTargetRecipeIds
		Files.readAllLines(manifestPath) shouldContainExactly listOf(
			"ai-draft-1-tomato-soup.webp",
			"ai-recipe-2-lentil-stew.webp",
		)

		targetDb.dataSource.connection.use { connection ->
			connection.prepareStatement(
				"SELECT title, image_url, cuisine, content_status FROM recipes WHERE id = ?",
			).use { statement ->
				statement.setInt(1, existingTargetId)
				statement.executeQuery().use { rs ->
					rs.next() shouldBe true
					rs.getString("title") shouldBe "Purecipes Roasted Tomato Soup"
					rs.getString("image_url") shouldBe
						"https://api.purecipes.app/uploads/recipes/ai-draft-1-tomato-soup.webp"
					rs.getString("cuisine") shouldBe "Italian"
					rs.getString("content_status") shouldBe RecipeContentStatus.APPROVED.name
				}
			}
			loadSteps(connection, existingTargetId) shouldContainExactly listOf(
				"Roast tomatoes.",
				"Blend until smooth.",
			)
			loadIngredients(connection, existingTargetId) shouldContainExactly listOf(
				"800 g tomatoes",
				"2 tbsp olive oil",
			)
		}
	}

	@Test
	fun `dryRun reports counts and image manifest without mutating target db`() {
		val sourceDb = createInMemoryDb("approved_sync_dry_source")
		val targetDb = createInMemoryDb("approved_sync_dry_target")
		insertRecipe(
			dataSource = sourceDb.dataSource,
			title = "Approved Pasta",
			sourceUrl = "https://example.com/approved-pasta",
			imageUrl = "http://localhost:8080/uploads/recipes/ai-draft-9-pasta.webp",
			contentStatus = RecipeContentStatus.APPROVED,
		)

		val summary = ApprovedRecipeSyncer(
			sourceDataSource = sourceDb.dataSource,
			targetDataSource = targetDb.dataSource,
			nutritionCalculator = { error("Nutrition should not run during dry run") },
		).sync(ApprovedRecipeSyncOptions(dryRun = true))

		summary.scannedCount shouldBe 1
		summary.insertedCount shouldBe 1
		summary.updatedCount shouldBe 0
		summary.referencedImageFiles shouldContainExactly listOf("ai-draft-9-pasta.webp")

		targetDb.dataSource.connection.use { connection ->
			connection.prepareStatement("SELECT COUNT(*) FROM recipes").use { statement ->
				statement.executeQuery().use { rs ->
					rs.next()
					rs.getInt(1) shouldBe 0
				}
			}
		}
	}

	private fun insertRecipe(
		dataSource: DataSource,
		title: String,
		sourceUrl: String,
		imageUrl: String?,
		contentStatus: RecipeContentStatus,
		cuisine: String? = null,
		ingredients: List<String> = emptyList(),
		steps: List<String> = emptyList(),
	): Int = dataSource.connection.use { connection ->
		val recipeId = connection.prepareStatement(
			"""
			INSERT INTO recipes (title, source_url, image_url, cuisine, content_status)
			VALUES (?, ?, ?, ?, ?)
			""".trimIndent(),
			Statement.RETURN_GENERATED_KEYS,
		).use { statement ->
			statement.setString(1, title)
			statement.setString(2, sourceUrl)
			statement.setString(3, imageUrl)
			statement.setString(4, cuisine)
			statement.setString(5, contentStatus.name)
			statement.executeUpdate()
			statement.generatedKeys.use { rs ->
				rs.next()
				rs.getInt(1)
			}
		}
		if (ingredients.isNotEmpty()) {
			val groupId = connection.prepareStatement(
				"INSERT INTO ingredient_groups (recipe_id, name, order_index) VALUES (?, '', 0)",
				Statement.RETURN_GENERATED_KEYS,
			).use { statement ->
				statement.setInt(1, recipeId)
				statement.executeUpdate()
				statement.generatedKeys.use { rs ->
					rs.next()
					rs.getInt(1)
				}
			}
			connection.prepareStatement(
				"INSERT INTO ingredients (ingredient_group_id, ingredient, order_index) VALUES (?, ?, ?)",
			).use { statement ->
				ingredients.forEachIndexed { index, text ->
					statement.setInt(1, groupId)
					statement.setString(2, text)
					statement.setInt(3, index)
					statement.addBatch()
				}
				statement.executeBatch()
			}
		}
		if (steps.isNotEmpty()) {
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
		recipeId
	}

	private fun loadSteps(connection: Connection, recipeId: Int): List<String> =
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

	private fun loadIngredients(connection: Connection, recipeId: Int): List<String> =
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
