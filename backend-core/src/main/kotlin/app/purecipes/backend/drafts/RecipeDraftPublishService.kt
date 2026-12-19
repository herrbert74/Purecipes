package app.purecipes.backend.drafts

import app.purecipes.backend.ai.recipe.DraftIngredientGroup
import app.purecipes.backend.ai.recipe.RecipeDraftRecord
import app.purecipes.backend.db.RecipeContentStatus
import app.purecipes.backend.db.RecipeDraftStatus
import app.purecipes.backend.feature.nutrition.RecipeNutritionPersistResult
import app.purecipes.backend.feature.nutrition.RecipeNutritionService
import com.github.michaelbull.result.Err
import com.github.michaelbull.result.Ok
import com.github.michaelbull.result.Result
import com.github.michaelbull.result.andThen
import com.github.michaelbull.result.map
import com.github.michaelbull.result.mapError
import com.github.michaelbull.result.onErr
import com.github.michaelbull.result.runCatching
import java.sql.Connection
import java.sql.PreparedStatement
import java.sql.Statement
import java.sql.Types
import javax.sql.DataSource

private const val MAX_TITLE_LENGTH = 255
private const val MAX_IMAGE_URL_LENGTH = 512
private const val MAX_INGREDIENT_LENGTH = 255
private const val MAX_GROUP_NAME_LENGTH = 255
private const val MAX_YIELDS_LENGTH = 255
private const val MAX_LANGUAGE_LENGTH = 10
private const val MAX_CUISINE_LENGTH = 255
private const val MAX_DIFFICULTY_LENGTH = 20
private const val MAX_COOKING_METHOD_LENGTH = 50
private const val MAX_MEASUREMENT_SYSTEM_LENGTH = 32
private const val DEFAULT_LANGUAGE = "en"
private const val DEFAULT_REQUIREMENT = "REQUIRED"

private object PublishRecipeBindIndex {

	const val TITLE = 1
	const val DESCRIPTION = 2
	const val INSTRUCTIONS = 3
	const val TOTAL_TIME = 4
	const val PREP_TIME = 5
	const val COOK_TIME = 6
	const val YIELDS = 7
	const val IMAGE_URL = 8
	const val LANGUAGE = 9
	const val CUISINE = 10
	const val MEAL_TYPE = 11
	const val DIFFICULTY = 12
	const val COOKING_METHOD = 13
	const val DIETARY_PREFERENCES = 14
	const val TAGS = 15
	const val APPLIANCES = 16
	const val MEASUREMENT_SYSTEM = 17
	const val CONTENT_STATUS = 18
	const val EXTRA = 19
}

private object IngredientBindIndex {

	const val GROUP_ID = 1
	const val INGREDIENT = 2
	const val ORDER_INDEX = 3
	const val REQUIREMENT = 4
	const val ALTERNATIVE_GROUP_KEY = 5
}

private object GroupBindIndex {

	const val RECIPE_ID = 1
	const val NAME = 2
	const val ORDER_INDEX = 3
}

private object MarkPublishedBindIndex {

	const val PUBLISHED_RECIPE_ID = 1
	const val STATUS = 2
	const val DRAFT_ID = 3
}

private object StepBindIndex {

	const val RECIPE_ID = 1
	const val STEP = 2
	const val ORDER_INDEX = 3
}

class RecipeDraftPublishService(
	private val dataSource: DataSource,
	private val draftRepository: RecipeDraftReviewRepository = RecipeDraftReviewRepository(dataSource),
	private val nutritionCalculator: (Int) -> RecipeNutritionPersistResult =
		RecipeNutritionService(dataSource)::calculateAndPersist,
) {

	fun publishDraft(
		draftId: Int,
		calculateNutrition: Boolean = true,
		requireGeneratedImage: Boolean = false,
	): Result<DraftPublishResult, String> = validateDraftForPublish(draftId, requireGeneratedImage).andThen { target ->
		publishInTransaction(
			draft = target.draft,
			steps = target.steps,
			generatedImageUrl = target.generatedImageUrl,
		).mapError { throwable ->
			"Failed to publish draft $draftId: ${throwable.message}"
		}.map { (recipeId, updatedInPlace) ->
			val nutritionResult = if (calculateNutrition) {
				nutritionCalculator(recipeId)
			} else {
				null
			}
			DraftPublishResult(
				draftId = draftId,
				recipeId = recipeId,
				updatedInPlace = updatedInPlace,
				nutritionResult = nutritionResult,
			)
		}
	}

	private data class ValidatedPublishTarget(
		val draft: RecipeDraftRecord,
		val steps: List<String>,
		val generatedImageUrl: String?,
	)

	private fun validateDraftForPublish(
		draftId: Int,
		requireGeneratedImage: Boolean,
	): Result<ValidatedPublishTarget, String> {
		val detail = draftRepository.findById(draftId)
		val draft = detail?.record
		val steps = draft?.generatedInstructionSteps.orEmpty().map(String::trim).filter(String::isNotBlank)
		val generatedImageUrl = draft?.generatedImageUrl?.trim()?.takeIf(String::isNotBlank)
		return when {
			draft == null -> Err("Draft $draftId was not found.")
			steps.isEmpty() -> Err("Draft $draftId has no generated instruction steps to publish.")
			requireGeneratedImage && generatedImageUrl == null -> Err("Draft $draftId has no generated dish image.")
			else -> Ok(ValidatedPublishTarget(draft, steps, generatedImageUrl))
		}
	}

	private fun publishInTransaction(
		draft: RecipeDraftRecord,
		steps: List<String>,
		generatedImageUrl: String?,
	): Result<Pair<Int, Boolean>, Throwable> = dataSource.connection.use { connection ->
		val previousAutoCommit = connection.autoCommit
		connection.autoCommit = false
		try {
			runCatching {
				val targetRecipeId = resolveExistingRecipeId(connection, draft)
				val updatedInPlace = targetRecipeId != null
				val recipeId = if (targetRecipeId != null) {
					updateExistingRecipe(connection, targetRecipeId, draft, steps, generatedImageUrl)
					targetRecipeId
				} else {
					insertNewRecipe(connection, draft, steps, generatedImageUrl)
				}

				val publishIngredients = draft.effectiveIngredientGroups
				if (publishIngredients.isNotEmpty()) {
					replaceIngredientGroups(connection, recipeId, publishIngredients)
				}
				replaceInstructionSteps(connection, recipeId, steps)
				markDraftPublished(connection, draft.id, recipeId)

				connection.commit()
				recipeId to updatedInPlace
			}.onErr {
				runCatching { connection.rollback() }.let { }
			}
		} finally {
			connection.autoCommit = previousAutoCommit
		}
	}

	private fun resolveExistingRecipeId(connection: Connection, draft: RecipeDraftRecord): Int? {
		val linkedId = draft.publishedRecipeId?.takeIf { recipeExists(connection, it) }
		val sourceUrl = draft.sourceUrl?.trim()?.takeIf(String::isNotBlank)
		return linkedId ?: sourceUrl?.let { findRecipeIdBySourceUrl(connection, it) }
	}

	private fun findRecipeIdBySourceUrl(connection: Connection, sourceUrl: String): Int? =
		connection.prepareStatement("SELECT id FROM recipes WHERE source_url = ?").use { statement ->
			statement.setString(1, sourceUrl)
			statement.executeQuery().use { rs ->
				if (rs.next()) rs.getInt(1) else null
			}
		}

	private fun recipeExists(connection: Connection, recipeId: Int): Boolean =
		connection.prepareStatement("SELECT 1 FROM recipes WHERE id = ?").use { statement ->
			statement.setInt(1, recipeId)
			statement.executeQuery().use { rs -> rs.next() }
		}

	private fun updateExistingRecipe(
		connection: Connection,
		recipeId: Int,
		draft: RecipeDraftRecord,
		steps: List<String>,
		generatedImageUrl: String?,
	) {
		connection.prepareStatement(
			"""
			UPDATE recipes
			SET title = ?,
				description = ?,
				instructions = ?,
				total_time = ?,
				prep_time = ?,
				cook_time = ?,
				yields = ?,
				image_url = ?,
				language = ?,
				cuisine = ?,
				meal_type = ?,
				difficulty = ?,
				cooking_method = ?,
				dietary_preferences = ?,
				tags = ?,
				appliances = ?,
				measurement_system = ?,
				content_status = ?
			WHERE id = ?
			""".trimIndent(),
		).use { statement ->
			bindCommonRecipeColumns(statement, connection, draft, steps, generatedImageUrl)
			statement.setInt(PublishRecipeBindIndex.EXTRA, recipeId)
			statement.executeUpdate()
		}
	}

	private fun insertNewRecipe(
		connection: Connection,
		draft: RecipeDraftRecord,
		steps: List<String>,
		generatedImageUrl: String?,
	): Int = connection.prepareStatement(
		"""
		INSERT INTO recipes (
			title,
			description,
			instructions,
			total_time,
			prep_time,
			cook_time,
			yields,
			image_url,
			language,
			cuisine,
			meal_type,
			difficulty,
			cooking_method,
			dietary_preferences,
			tags,
			appliances,
			measurement_system,
			content_status,
			source_url
		) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
		""".trimIndent(),
		Statement.RETURN_GENERATED_KEYS,
	).use { statement ->
		bindCommonRecipeColumns(statement, connection, draft, steps, generatedImageUrl)
		statement.setString(PublishRecipeBindIndex.EXTRA, draft.sourceUrl?.trim()?.takeIf(String::isNotBlank))
		statement.executeUpdate()
		statement.generatedKeys.use { rs ->
			check(rs.next()) { "Inserted recipe did not return a generated id." }
			rs.getInt(1)
		}
	}

	private fun bindCommonRecipeColumns(
		statement: PreparedStatement,
		connection: Connection,
		draft: RecipeDraftRecord,
		steps: List<String>,
		generatedImageUrl: String?,
	) {
		val title = (draft.generatedTitle?.trim()?.takeIf(String::isNotBlank) ?: draft.rawTitle.trim())
			.take(MAX_TITLE_LENGTH)
		val description = draft.generatedDescription?.trim()?.takeIf(String::isNotBlank)
		statement.setString(PublishRecipeBindIndex.TITLE, title)
		statement.setString(PublishRecipeBindIndex.DESCRIPTION, description)
		statement.setString(PublishRecipeBindIndex.INSTRUCTIONS, steps.joinToString("\n\n"))
		setIntOrNull(statement, PublishRecipeBindIndex.TOTAL_TIME, draft.totalTime)
		setIntOrNull(statement, PublishRecipeBindIndex.PREP_TIME, draft.prepTime)
		setIntOrNull(statement, PublishRecipeBindIndex.COOK_TIME, draft.cookTime)
		statement.setString(
			PublishRecipeBindIndex.YIELDS,
			draft.yields?.trim()?.takeIf(String::isNotBlank)?.take(MAX_YIELDS_LENGTH),
		)
		statement.setString(PublishRecipeBindIndex.IMAGE_URL, generatedImageUrl?.take(MAX_IMAGE_URL_LENGTH))
		statement.setString(
			PublishRecipeBindIndex.LANGUAGE,
			draft.language.trim().ifBlank { DEFAULT_LANGUAGE }.take(MAX_LANGUAGE_LENGTH),
		)
		statement.setString(
			PublishRecipeBindIndex.CUISINE,
			draft.cuisine?.trim()?.takeIf(String::isNotBlank)?.take(MAX_CUISINE_LENGTH),
		)
		statement.setString(PublishRecipeBindIndex.MEAL_TYPE, draft.mealType?.trim()?.takeIf(String::isNotBlank))
		statement.setString(
			PublishRecipeBindIndex.DIFFICULTY,
			draft.difficulty?.trim()?.takeIf(String::isNotBlank)?.take(MAX_DIFFICULTY_LENGTH),
		)
		statement.setString(
			PublishRecipeBindIndex.COOKING_METHOD,
			draft.cookingMethod?.trim()?.takeIf(String::isNotBlank)?.take(MAX_COOKING_METHOD_LENGTH),
		)
		setTextArrayOrNull(statement, connection, PublishRecipeBindIndex.DIETARY_PREFERENCES, draft.dietaryPreferences)
		setTextArrayOrNull(statement, connection, PublishRecipeBindIndex.TAGS, draft.tags)
		setTextArrayOrNull(statement, connection, PublishRecipeBindIndex.APPLIANCES, draft.appliances)
		statement.setString(
			PublishRecipeBindIndex.MEASUREMENT_SYSTEM,
			draft.measurementSystem?.trim()?.takeIf(String::isNotBlank)?.take(MAX_MEASUREMENT_SYSTEM_LENGTH),
		)
		statement.setString(PublishRecipeBindIndex.CONTENT_STATUS, RecipeContentStatus.APPROVED.name)
	}

	private fun replaceIngredientGroups(
		connection: Connection,
		recipeId: Int,
		groups: List<DraftIngredientGroup>,
	) {
		connection.prepareStatement("DELETE FROM ingredient_groups WHERE recipe_id = ?").use { statement ->
			statement.setInt(1, recipeId)
			statement.executeUpdate()
		}

		val groupInsert = connection.prepareStatement(
			"INSERT INTO ingredient_groups (recipe_id, name, order_index) VALUES (?, ?, ?)",
			Statement.RETURN_GENERATED_KEYS,
		)
		val ingredientInsert = connection.prepareStatement(
			"""
			INSERT INTO ingredients (
				ingredient_group_id,
				ingredient,
				order_index,
				requirement,
				alternative_group_key
			) VALUES (?, ?, ?, ?, ?)
			""".trimIndent(),
		)
		groupInsert.use { groupStmt ->
			ingredientInsert.use { ingredientStmt ->
				groups.forEachIndexed { groupIndex, group ->
					val nonBlankIngredients = group.ingredients.filter { it.text.isNotBlank() }
					if (nonBlankIngredients.isEmpty()) {
						return@forEachIndexed
					}
					groupStmt.setInt(GroupBindIndex.RECIPE_ID, recipeId)
					groupStmt.setString(GroupBindIndex.NAME, group.name.trim().take(MAX_GROUP_NAME_LENGTH))
					groupStmt.setInt(GroupBindIndex.ORDER_INDEX, groupIndex)
					groupStmt.executeUpdate()
					val groupId = groupStmt.generatedKeys.use { rs ->
						check(rs.next()) { "Inserted ingredient group did not return a generated id." }
						rs.getInt(1)
					}
					nonBlankIngredients.forEachIndexed { ingredientIndex, item ->
						ingredientStmt.setInt(IngredientBindIndex.GROUP_ID, groupId)
						ingredientStmt.setString(
							IngredientBindIndex.INGREDIENT,
							item.text.trim().take(MAX_INGREDIENT_LENGTH),
						)
						ingredientStmt.setInt(IngredientBindIndex.ORDER_INDEX, ingredientIndex)
						ingredientStmt.setString(
							IngredientBindIndex.REQUIREMENT,
							item.requirement.trim().ifBlank { DEFAULT_REQUIREMENT },
						)
						setIntOrNull(
							statement = ingredientStmt,
							index = IngredientBindIndex.ALTERNATIVE_GROUP_KEY,
							value = item.alternativeGroupKey,
						)
						ingredientStmt.addBatch()
					}
					ingredientStmt.executeBatch()
				}
			}
		}
	}

	private fun replaceInstructionSteps(
		connection: Connection,
		recipeId: Int,
		steps: List<String>,
	) {
		connection.prepareStatement("DELETE FROM instruction_steps WHERE recipe_id = ?").use { statement ->
			statement.setInt(1, recipeId)
			statement.executeUpdate()
		}
		connection.prepareStatement(
			"INSERT INTO instruction_steps (recipe_id, step, order_index) VALUES (?, ?, ?)",
		).use { statement ->
			steps.forEachIndexed { index, step ->
				statement.setInt(StepBindIndex.RECIPE_ID, recipeId)
				statement.setString(StepBindIndex.STEP, step)
				statement.setInt(StepBindIndex.ORDER_INDEX, index)
				statement.addBatch()
			}
			statement.executeBatch()
		}
	}

	private fun markDraftPublished(connection: Connection, draftId: Int, recipeId: Int) {
		connection.prepareStatement(
			"""
			UPDATE recipe_drafts
			SET published_recipe_id = ?,
				status = ?,
				updated_at = CURRENT_TIMESTAMP
			WHERE id = ?
			""".trimIndent(),
		).use { statement ->
			statement.setInt(MarkPublishedBindIndex.PUBLISHED_RECIPE_ID, recipeId)
			statement.setString(MarkPublishedBindIndex.STATUS, RecipeDraftStatus.PUBLISHED.name)
			statement.setInt(MarkPublishedBindIndex.DRAFT_ID, draftId)
			statement.executeUpdate()
		}
	}

	private fun setIntOrNull(statement: PreparedStatement, index: Int, value: Int?) {
		if (value == null) {
			statement.setNull(index, Types.INTEGER)
		} else {
			statement.setInt(index, value)
		}
	}

	private fun setTextArrayOrNull(
		statement: PreparedStatement,
		connection: Connection,
		index: Int,
		values: List<String>,
	) {
		val cleaned = values.map(String::trim).filter(String::isNotBlank)
		if (cleaned.isEmpty()) {
			statement.setNull(index, Types.ARRAY)
		} else {
			statement.setArray(index, connection.createArrayOf("text", cleaned.toTypedArray()))
		}
	}
}
