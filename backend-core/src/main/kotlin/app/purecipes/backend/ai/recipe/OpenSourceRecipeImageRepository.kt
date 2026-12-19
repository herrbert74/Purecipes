package app.purecipes.backend.ai.recipe

import java.sql.Connection
import javax.sql.DataSource

private const val MAX_IMAGE_URL_LENGTH = 512

class OpenSourceRecipeImageRepository(
	private val dataSource: DataSource,
) {

	fun findById(recipeId: Int): OpenSourceRecipeImageRecord? =
		dataSource.connection.use { connection ->
			connection.prepareStatement(
				"""
				SELECT id, title, cuisine, meal_type, image_url
				FROM recipes
				WHERE id = ?
					AND content_status = 'OPEN_SOURCE'
				""".trimIndent(),
			).use { statement ->
				statement.setInt(1, recipeId)
				statement.executeQuery().use { rs ->
					if (!rs.next()) {
						null
					} else {
						OpenSourceRecipeImageRecord(
							recipeId = rs.getInt("id"),
							title = rs.getString("title"),
							cuisine = rs.getString("cuisine"),
							mealType = rs.getString("meal_type"),
							ingredientTexts = loadIngredientTexts(connection, recipeId),
							imageUrl = rs.getString("image_url"),
						)
					}
				}
			}
		}

	fun findRecipesForImageGeneration(
		limit: Int? = null,
		regenerate: Boolean = false,
	): List<OpenSourceRecipeImageRecord> {
		val whereClause = if (regenerate) {
			"WHERE content_status = 'OPEN_SOURCE'"
		} else {
			"WHERE content_status = 'OPEN_SOURCE' AND (image_url IS NULL OR image_url = '')"
		}
		val limitSql = if (limit != null && limit > 0) " LIMIT ?" else ""
		val sql = """
			SELECT id, title, cuisine, meal_type, image_url
			FROM recipes
			$whereClause
			ORDER BY id ASC$limitSql
		""".trimIndent()

		return dataSource.connection.use { connection ->
			val baseRows = connection.prepareStatement(sql).use { statement ->
				if (limit != null && limit > 0) {
					statement.setInt(1, limit)
				}
				statement.executeQuery().use { rs ->
					buildList {
						while (rs.next()) {
							add(
								OpenSourceRecipeImageRecord(
									recipeId = rs.getInt("id"),
									title = rs.getString("title"),
									cuisine = rs.getString("cuisine"),
									mealType = rs.getString("meal_type"),
									ingredientTexts = emptyList(),
									imageUrl = rs.getString("image_url"),
								),
							)
						}
					}
				}
			}
			baseRows.map { row ->
				row.copy(ingredientTexts = loadIngredientTexts(connection, row.recipeId))
			}
		}
	}

	fun saveRecipeImageUrl(recipeId: Int, imageUrl: String) {
		dataSource.connection.use { connection ->
			connection.prepareStatement(
				"UPDATE recipes SET image_url = ? WHERE id = ?",
			).use { statement ->
				statement.setString(1, imageUrl.take(MAX_IMAGE_URL_LENGTH))
				statement.setInt(2, recipeId)
				statement.executeUpdate()
			}
		}
	}

	private fun loadIngredientTexts(connection: Connection, recipeId: Int): List<String> =
		connection.prepareStatement(
			"""
			SELECT i.ingredient
			FROM ingredients i
			INNER JOIN ingredient_groups ig ON ig.id = i.ingredient_group_id
			WHERE ig.recipe_id = ?
			ORDER BY ig.order_index ASC, i.order_index ASC
			""".trimIndent(),
		).use { statement ->
			statement.setInt(1, recipeId)
			statement.executeQuery().use { rs ->
				buildList {
					while (rs.next()) {
						rs.getString("ingredient")?.trim()?.takeIf(String::isNotBlank)?.let(::add)
					}
				}
			}
		}
}
