package app.purecipes.recipepipeline.staging

import app.purecipes.backend.scraping.ProcessedScrapedIngredient
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import java.sql.Connection
import java.sql.PreparedStatement
import java.sql.Statement
import java.sql.Types

private const val MAX_TITLE_LENGTH = 255
private const val MAX_IMAGE_URL_LENGTH = 512

private object DraftBindIndex {

	const val RAW_TITLE = 1
	const val RAW_DESCRIPTION = 2
	const val RAW_INGREDIENTS_JSON = 3
	const val RAW_INSTRUCTIONS = 4
	const val RAW_INSTRUCTION_STEPS_JSON = 5
	const val RAW_IMAGE_URL = 6
	const val RAW_NUTRIENTS_JSON = 7
	const val TOTAL_TIME = 8
	const val PREP_TIME = 9
	const val COOK_TIME = 10
	const val YIELDS = 11
	const val LANGUAGE = 12
	const val CUISINE = 13
	const val MEAL_TYPE = 14
	const val DIFFICULTY = 15
	const val COOKING_METHOD = 16
	const val DIETARY_PREFERENCES = 17
	const val TAGS = 18
	const val APPLIANCES = 19
	const val MEASUREMENT_SYSTEM = 20
	const val EXTRA_1 = 21
	const val EXTRA_2 = 22
	const val EXTRA_3 = 23
	const val EXTRA_4 = 24
}

class RecipeDraftRepository {

	private val json = Json {
		prettyPrint = false
	}

	fun findDraftIdBySourceUrl(connection: Connection, sourceUrl: String): Int? =
		connection.prepareStatement("SELECT id FROM recipe_drafts WHERE source_url = ?").use { statement ->
			statement.setString(1, sourceUrl)
			statement.executeQuery().use { rs ->
				if (rs.next()) rs.getInt(1) else null
			}
		}

	fun findDraftIdByPublishedRecipeId(connection: Connection, publishedRecipeId: Int): Int? =
		connection.prepareStatement("SELECT id FROM recipe_drafts WHERE published_recipe_id = ?").use { statement ->
			statement.setInt(1, publishedRecipeId)
			statement.executeQuery().use { rs ->
				if (rs.next()) rs.getInt(1) else null
			}
		}

	fun findExistingDraftUrls(connection: Connection, urls: List<String>): Set<String> {
		if (urls.isEmpty()) {
			return emptySet()
		}
		connection.prepareStatement("SELECT 1 FROM recipe_drafts WHERE source_url = ?").use { statement ->
			return urls.mapNotNull { url ->
				statement.setString(1, url)
				statement.executeQuery().use { rs ->
					if (rs.next()) url else null
				}
			}.toSet()
		}
	}

	fun saveDraft(
		connection: Connection,
		draft: RecipeDraftInput,
		upsertExisting: Boolean = false,
	): Int? {
		val existingId = draft.publishedRecipeId?.let { findDraftIdByPublishedRecipeId(connection, it) }
			?: draft.sourceUrl?.let { findDraftIdBySourceUrl(connection, it) }
		if (existingId != null && !upsertExisting) {
			return null
		}
		return if (existingId == null) {
			insertDraft(connection, draft)
		} else {
			updateDraft(connection, existingId, draft)
			existingId
		}
	}

	private fun insertDraft(connection: Connection, draft: RecipeDraftInput): Int =
		connection.prepareStatement(
			"""
			INSERT INTO recipe_drafts (
				raw_title,
				raw_description,
				raw_ingredients_json,
				raw_instructions,
				raw_instruction_steps_json,
				raw_image_url,
				raw_nutrients_json,
				total_time,
				prep_time,
				cook_time,
				yields,
				language,
				cuisine,
				meal_type,
				difficulty,
				cooking_method,
				dietary_preferences,
				tags,
				appliances,
				measurement_system,
				source_url,
				published_recipe_id,
				status,
				editor_notes
			) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
			""".trimIndent(),
			Statement.RETURN_GENERATED_KEYS,
		).use { statement ->
			bindCommonDraftColumns(statement, connection, draft)
			statement.setString(DraftBindIndex.EXTRA_1, draft.sourceUrl)
			if (draft.publishedRecipeId == null) {
				statement.setNull(DraftBindIndex.EXTRA_2, Types.INTEGER)
			} else {
				statement.setInt(DraftBindIndex.EXTRA_2, draft.publishedRecipeId)
			}
			statement.setString(DraftBindIndex.EXTRA_3, draft.status.name)
			statement.setString(DraftBindIndex.EXTRA_4, draft.editorNotes)
			statement.executeUpdate()
			statement.generatedKeys.use { keys ->
				keys.next()
				keys.getInt(1)
			}
		}

	private fun updateDraft(connection: Connection, draftId: Int, draft: RecipeDraftInput) {
		connection.prepareStatement(
			"""
			UPDATE recipe_drafts SET
				raw_title = ?,
				raw_description = ?,
				raw_ingredients_json = ?,
				raw_instructions = ?,
				raw_instruction_steps_json = ?,
				raw_image_url = ?,
				raw_nutrients_json = ?,
				total_time = ?,
				prep_time = ?,
				cook_time = ?,
				yields = ?,
				language = ?,
				cuisine = ?,
				meal_type = ?,
				difficulty = ?,
				cooking_method = ?,
				dietary_preferences = ?,
				tags = ?,
				appliances = ?,
				measurement_system = ?,
				updated_at = CURRENT_TIMESTAMP
			WHERE id = ?
			""".trimIndent(),
		).use { statement ->
			bindCommonDraftColumns(statement, connection, draft)
			statement.setInt(DraftBindIndex.EXTRA_1, draftId)
			statement.executeUpdate()
		}
	}

	private fun bindCommonDraftColumns(
		statement: PreparedStatement,
		connection: Connection,
		draft: RecipeDraftInput,
	) {
		statement.setString(DraftBindIndex.RAW_TITLE, draft.rawTitle.take(MAX_TITLE_LENGTH))
		statement.setString(DraftBindIndex.RAW_DESCRIPTION, draft.rawDescription)
		statement.setString(DraftBindIndex.RAW_INGREDIENTS_JSON, encodeIngredientGroups(draft.ingredientGroups))
		statement.setString(DraftBindIndex.RAW_INSTRUCTIONS, draft.rawInstructions)
		statement.setString(
			DraftBindIndex.RAW_INSTRUCTION_STEPS_JSON,
			encodeInstructionSteps(draft.rawInstructionSteps),
		)
		statement.setString(DraftBindIndex.RAW_IMAGE_URL, draft.rawImageUrl?.take(MAX_IMAGE_URL_LENGTH))
		statement.setString(DraftBindIndex.RAW_NUTRIENTS_JSON, encodeNutrients(draft.rawNutrients))
		statement.setObject(DraftBindIndex.TOTAL_TIME, draft.totalTime)
		statement.setObject(DraftBindIndex.PREP_TIME, draft.prepTime)
		statement.setObject(DraftBindIndex.COOK_TIME, draft.cookTime)
		statement.setString(DraftBindIndex.YIELDS, draft.yields)
		statement.setString(DraftBindIndex.LANGUAGE, draft.language)
		statement.setString(DraftBindIndex.CUISINE, draft.cuisine)
		statement.setString(DraftBindIndex.MEAL_TYPE, draft.mealType)
		statement.setString(DraftBindIndex.DIFFICULTY, draft.difficulty)
		statement.setString(DraftBindIndex.COOKING_METHOD, draft.cookingMethod)
		setTextArrayOrNull(statement, connection, DraftBindIndex.DIETARY_PREFERENCES, draft.dietaryPreferences)
		setTextArrayOrNull(statement, connection, DraftBindIndex.TAGS, draft.tags)
		setTextArrayOrNull(statement, connection, DraftBindIndex.APPLIANCES, draft.appliances)
		statement.setString(DraftBindIndex.MEASUREMENT_SYSTEM, draft.measurementSystem)
	}

	private fun encodeIngredientGroups(
		groups: List<Pair<String?, List<ProcessedScrapedIngredient>>>,
	): String {
		val array = buildJsonArray {
			groups.forEach { (groupName, items) ->
				add(
					buildJsonObject {
						put("name", JsonPrimitive(groupName.orEmpty()))
						put(
							"ingredients",
							buildJsonArray {
								items.forEach { item ->
									add(
										buildJsonObject {
											put("text", JsonPrimitive(item.text))
											put("requirement", JsonPrimitive(item.requirement))
											item.alternativeGroupKey?.let { key ->
												put("alternativeGroupKey", JsonPrimitive(key))
											}
										},
									)
								}
							},
						)
					},
				)
			}
		}
		return json.encodeToString(JsonArray.serializer(), array)
	}

	private fun encodeInstructionSteps(steps: List<String>): String? {
		if (steps.isEmpty()) {
			return null
		}
		val array = buildJsonArray {
			steps.forEach { step -> add(JsonPrimitive(step)) }
		}
		return json.encodeToString(JsonArray.serializer(), array)
	}

	private fun encodeNutrients(nutrients: Map<String, String?>): String? {
		val nonBlank = nutrients.filterValues { !it.isNullOrBlank() }
		if (nonBlank.isEmpty()) {
			return null
		}
		val obj = buildJsonObject {
			nonBlank.forEach { (key, value) ->
				if (value != null) {
					put(key, JsonPrimitive(value))
				}
			}
		}
		return json.encodeToString(JsonObject.serializer(), obj)
	}

	private fun setTextArrayOrNull(
		statement: PreparedStatement,
		connection: Connection,
		index: Int,
		values: List<String>,
	) {
		if (values.isEmpty()) {
			statement.setNull(index, Types.ARRAY)
		} else {
			statement.setArray(index, connection.createArrayOf("text", values.toTypedArray()))
		}
	}
}
