package app.purecipes.backend.ai.recipe

import app.purecipes.backend.db.RecipeDraftStatus
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json
import java.sql.Connection
import java.sql.ResultSet
import javax.sql.DataSource

private const val MAX_GENERATED_TITLE_LENGTH = 255
private const val MAX_GENERATED_IMAGE_URL_LENGTH = 512
private const val MAX_MODEL_NAME_LENGTH = 64

private object StepUpdateBindIndex {

	const val TITLE = 1
	const val DESCRIPTION = 2
	const val INGREDIENTS_JSON = 3
	const val STEPS_JSON = 4
	const val IMAGE_BRIEF_JSON = 5
	const val WARNINGS_JSON = 6
	const val TEXT_MODEL = 7
	const val DRAFT_ID = 8
}

private object ImageUpdateBindIndex {

	const val IMAGE_URL = 1
	const val IMAGE_MODEL = 2
	const val DRAFT_ID = 3
}

private const val SELECT_DRAFT_COLUMNS = """
	id,
	source_url,
	published_recipe_id,
	status,
	raw_title,
	raw_description,
	raw_ingredients_json,
	raw_instructions,
	raw_instruction_steps_json,
	raw_image_url,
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
	generated_title,
	generated_description,
	generated_ingredients_json,
	generated_instruction_steps_json,
	generated_image_url,
	ai_image_brief_json,
	ai_validation_warnings_json,
	ai_text_model,
	ai_image_model
"""

class RecipeDraftAiRepository(
	private val dataSource: DataSource,
) {

	private val json = Json {
		ignoreUnknownKeys = true
		prettyPrint = false
	}

	fun findById(draftId: Int): RecipeDraftRecord? =
		dataSource.connection.use { connection ->
			connection.prepareStatement(
				"SELECT $SELECT_DRAFT_COLUMNS FROM recipe_drafts WHERE id = ?",
			).use { statement ->
				statement.setInt(1, draftId)
				statement.executeQuery().use { rs ->
					if (rs.next()) mapRow(rs) else null
				}
			}
		}

	fun findDraftsForStepGeneration(
		limit: Int? = null,
		regenerate: Boolean = false,
	): List<RecipeDraftRecord> {
		val whereClause = if (regenerate) {
			"WHERE status NOT IN ('PUBLISHED', 'REJECTED')"
		} else {
			"""
			WHERE status NOT IN ('PUBLISHED', 'REJECTED')
				AND (generated_instruction_steps_json IS NULL OR generated_instruction_steps_json = '')
			""".trimIndent()
		}
		return queryDrafts(whereClause, limit)
	}

	fun findDraftsForImageGeneration(
		limit: Int? = null,
		regenerate: Boolean = false,
	): List<RecipeDraftRecord> {
		val whereClause = if (regenerate) {
			"WHERE status NOT IN ('PUBLISHED', 'REJECTED')"
		} else {
			"""
			WHERE status NOT IN ('PUBLISHED', 'REJECTED')
				AND (generated_image_url IS NULL OR generated_image_url = '')
			""".trimIndent()
		}
		return queryDrafts(whereClause, limit)
	}

	fun saveGeneratedSteps(
		draftId: Int,
		content: StandardizedRecipeContent,
		warnings: List<RecipeValidationWarning>,
		model: String,
	) {
		val ingredientsJson = content.ingredientGroups
			.takeIf { it.isNotEmpty() }
			?.let { groups -> json.encodeToString(ListSerializer(DraftIngredientGroup.serializer()), groups) }
		val stepsJson = json.encodeToString(ListSerializer(String.serializer()), content.steps)
		val imageBriefJson = content.imageBrief
			?.takeIf(RecipeImageBrief::isNotBlank)
			?.let { brief -> json.encodeToString(RecipeImageBrief.serializer(), brief) }
		val warningsJson = json.encodeToString(ListSerializer(RecipeValidationWarning.serializer()), warnings)
		dataSource.connection.use { connection ->
			connection.prepareStatement(
				"""
				UPDATE recipe_drafts
				SET generated_title = ?,
					generated_description = ?,
					generated_ingredients_json = ?,
					generated_instruction_steps_json = ?,
					ai_image_brief_json = ?,
					ai_validation_warnings_json = ?,
					ai_text_model = ?,
					ai_generated_at = CURRENT_TIMESTAMP,
					status = CASE WHEN status = 'RAW' THEN 'AI_GENERATED' ELSE status END,
					updated_at = CURRENT_TIMESTAMP
				WHERE id = ?
				""".trimIndent(),
			).use { statement ->
				statement.setString(StepUpdateBindIndex.TITLE, content.title.trim().take(MAX_GENERATED_TITLE_LENGTH))
				statement.setString(StepUpdateBindIndex.DESCRIPTION, content.description.trim())
				statement.setString(StepUpdateBindIndex.INGREDIENTS_JSON, ingredientsJson)
				statement.setString(StepUpdateBindIndex.STEPS_JSON, stepsJson)
				statement.setString(StepUpdateBindIndex.IMAGE_BRIEF_JSON, imageBriefJson)
				statement.setString(StepUpdateBindIndex.WARNINGS_JSON, warningsJson)
				statement.setString(StepUpdateBindIndex.TEXT_MODEL, model.take(MAX_MODEL_NAME_LENGTH))
				statement.setInt(StepUpdateBindIndex.DRAFT_ID, draftId)
				statement.executeUpdate()
			}
		}
	}

	fun saveGeneratedImage(
		draftId: Int,
		imageUrl: String,
		model: String,
	) {
		dataSource.connection.use { connection ->
			connection.prepareStatement(
				"""
				UPDATE recipe_drafts
				SET generated_image_url = ?,
					ai_image_model = ?,
					ai_generated_at = CURRENT_TIMESTAMP,
					status = CASE
						WHEN status = 'RAW' AND generated_instruction_steps_json IS NOT NULL THEN 'AI_GENERATED'
						ELSE status
					END,
					updated_at = CURRENT_TIMESTAMP
				WHERE id = ?
				""".trimIndent(),
			).use { statement ->
				statement.setString(ImageUpdateBindIndex.IMAGE_URL, imageUrl.take(MAX_GENERATED_IMAGE_URL_LENGTH))
				statement.setString(ImageUpdateBindIndex.IMAGE_MODEL, model.take(MAX_MODEL_NAME_LENGTH))
				statement.setInt(ImageUpdateBindIndex.DRAFT_ID, draftId)
				statement.executeUpdate()
			}
		}
	}

	private fun queryDrafts(whereClause: String, limit: Int?): List<RecipeDraftRecord> {
		val limitSql = if (limit != null && limit > 0) " LIMIT ?" else ""
		val sql = "SELECT $SELECT_DRAFT_COLUMNS FROM recipe_drafts $whereClause ORDER BY id ASC$limitSql"
		return dataSource.connection.use { connection ->
			executeDraftQuery(connection, sql, limit)
		}
	}

	private fun executeDraftQuery(
		connection: Connection,
		sql: String,
		limit: Int?,
	): List<RecipeDraftRecord> =
		connection.prepareStatement(sql).use { statement ->
			if (limit != null && limit > 0) {
				statement.setInt(1, limit)
			}
			statement.executeQuery().use { rs ->
				buildList {
					while (rs.next()) {
						add(mapRow(rs))
					}
				}
			}
		}

	private fun mapRow(rs: ResultSet): RecipeDraftRecord = RecipeDraftRecord(
		id = rs.getInt("id"),
		sourceUrl = rs.getString("source_url"),
		publishedRecipeId = rs.getObject("published_recipe_id")?.let { (it as Number).toInt() },
		status = RecipeDraftStatus.parseOrNull(rs.getString("status")) ?: RecipeDraftStatus.RAW,
		rawTitle = rs.getString("raw_title"),
		rawDescription = rs.getString("raw_description"),
		ingredientGroups = decodeIngredientGroups(rs.getString("raw_ingredients_json")),
		rawInstructions = rs.getString("raw_instructions"),
		rawInstructionSteps = decodeStringList(rs.getString("raw_instruction_steps_json")),
		rawImageUrl = rs.getString("raw_image_url"),
		totalTime = rs.getObject("total_time")?.let { (it as Number).toInt() },
		prepTime = rs.getObject("prep_time")?.let { (it as Number).toInt() },
		cookTime = rs.getObject("cook_time")?.let { (it as Number).toInt() },
		yields = rs.getString("yields"),
		language = rs.getString("language") ?: "en",
		cuisine = rs.getString("cuisine"),
		mealType = rs.getString("meal_type"),
		difficulty = rs.getString("difficulty"),
		cookingMethod = rs.getString("cooking_method"),
		dietaryPreferences = readStringArray(rs, "dietary_preferences"),
		tags = readStringArray(rs, "tags"),
		appliances = readStringArray(rs, "appliances"),
		measurementSystem = rs.getString("measurement_system"),
		generatedTitle = rs.getString("generated_title"),
		generatedDescription = rs.getString("generated_description"),
		generatedIngredientGroups = decodeIngredientGroups(rs.getString("generated_ingredients_json")),
		generatedInstructionSteps = decodeStringList(rs.getString("generated_instruction_steps_json")),
		generatedImageUrl = rs.getString("generated_image_url"),
		imageBrief = decodeImageBrief(rs.getString("ai_image_brief_json")),
		validationWarnings = decodeWarnings(rs.getString("ai_validation_warnings_json")),
		aiTextModel = rs.getString("ai_text_model"),
		aiImageModel = rs.getString("ai_image_model"),
	)

	private fun decodeIngredientGroups(rawJson: String?): List<DraftIngredientGroup> {
		if (rawJson.isNullOrBlank()) return emptyList()
		return runCatching {
			json.decodeFromString(ListSerializer(DraftIngredientGroup.serializer()), rawJson)
		}.getOrDefault(emptyList())
	}

	private fun decodeStringList(rawJson: String?): List<String> {
		if (rawJson.isNullOrBlank()) return emptyList()
		return runCatching {
			json.decodeFromString(ListSerializer(String.serializer()), rawJson)
		}.getOrDefault(emptyList())
	}

	private fun decodeImageBrief(rawJson: String?): RecipeImageBrief? {
		if (rawJson.isNullOrBlank()) return null
		return runCatching {
			json.decodeFromString(RecipeImageBrief.serializer(), rawJson)
		}.getOrNull()?.takeIf(RecipeImageBrief::isNotBlank)
	}

	private fun decodeWarnings(rawJson: String?): List<RecipeValidationWarning> {
		if (rawJson.isNullOrBlank()) return emptyList()
		return runCatching {
			json.decodeFromString(ListSerializer(RecipeValidationWarning.serializer()), rawJson)
		}.getOrDefault(emptyList())
	}

	private fun readStringArray(rs: ResultSet, columnName: String): List<String> {
		val sqlArray = rs.getArray(columnName) ?: return emptyList()
		val raw = sqlArray.array
		return when (raw) {
			is Array<*> -> raw.mapNotNull { it?.toString()?.trim()?.takeIf(String::isNotBlank) }
			else -> emptyList()
		}
	}
}
