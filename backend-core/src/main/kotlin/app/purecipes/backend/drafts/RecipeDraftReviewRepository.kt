package app.purecipes.backend.drafts

import app.purecipes.backend.ai.recipe.DraftIngredientGroup
import app.purecipes.backend.ai.recipe.RecipeDraftRecord
import app.purecipes.backend.ai.recipe.RecipeImageBrief
import app.purecipes.backend.ai.recipe.RecipeValidationWarning
import app.purecipes.backend.db.RecipeDraftStatus
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.builtins.MapSerializer
import kotlinx.serialization.builtins.nullable
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json
import java.sql.Connection
import java.sql.PreparedStatement
import java.sql.ResultSet
import java.sql.Types
import java.util.Locale
import javax.sql.DataSource

private const val MAX_TITLE_LENGTH = 255
private const val MAX_IMAGE_URL_LENGTH = 512
private const val MAX_YIELDS_LENGTH = 255
private const val MAX_LANGUAGE_LENGTH = 10
private const val MAX_CUISINE_LENGTH = 255
private const val MAX_DIFFICULTY_LENGTH = 20
private const val MAX_COOKING_METHOD_LENGTH = 50
private const val MAX_MEASUREMENT_SYSTEM_LENGTH = 32
private const val DEFAULT_LANGUAGE = "en"
private const val REJECT_DRAFT_ID_WITH_NOTES_INDEX = 3

private object DraftEditBindIndex {

	const val GENERATED_TITLE = 1
	const val GENERATED_DESCRIPTION = 2
	const val GENERATED_INGREDIENTS_JSON = 3
	const val GENERATED_STEPS_JSON = 4
	const val GENERATED_IMAGE_URL = 5
	const val AI_IMAGE_BRIEF_JSON = 6
	const val TOTAL_TIME = 7
	const val PREP_TIME = 8
	const val COOK_TIME = 9
	const val YIELDS = 10
	const val LANGUAGE = 11
	const val CUISINE = 12
	const val MEAL_TYPE = 13
	const val DIFFICULTY = 14
	const val COOKING_METHOD = 15
	const val DIETARY_PREFERENCES = 16
	const val TAGS = 17
	const val APPLIANCES = 18
	const val MEASUREMENT_SYSTEM = 19
	const val EDITOR_NOTES = 20
	const val STATUS = 21
	const val DRAFT_ID = 22
}

private const val SELECT_SUMMARY_COLUMNS = """
	id,
	source_url,
	published_recipe_id,
	status,
	raw_title,
	generated_title,
	cuisine,
	meal_type,
	generated_instruction_steps_json,
	generated_image_url,
	ai_validation_warnings_json,
	updated_at
"""

private const val SELECT_DETAIL_COLUMNS = """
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
	generated_title,
	generated_description,
	generated_ingredients_json,
	generated_instruction_steps_json,
	generated_image_url,
	ai_image_brief_json,
	ai_validation_warnings_json,
	ai_text_model,
	ai_image_model,
	ai_generated_at,
	editor_notes,
	created_at,
	updated_at
"""

private data class SqlFilterClause(
	val whereSql: String,
	val params: List<String>,
)

class RecipeDraftReviewRepository(
	private val dataSource: DataSource,
) {

	private val json = Json {
		ignoreUnknownKeys = true
		prettyPrint = false
	}

	fun listDrafts(query: RecipeDraftQuery = RecipeDraftQuery()): RecipeDraftPage {
		val normalizedLimit = query.limit.coerceIn(1, RecipeDraftQuery.MAX_PAGE_SIZE)
		val normalizedOffset = query.offset.coerceAtLeast(0)
		val filter = buildFilterClause(query)

		return dataSource.connection.use { connection ->
			val totalCount = countMatching(connection, filter)
			val items = querySummaries(
				connection = connection,
				filter = filter,
				sortBy = query.sortBy,
				sortDirection = query.sortDirection,
				limit = normalizedLimit,
				offset = normalizedOffset,
			)
			val statusCounts = loadStatusCounts(connection)
			val cuisines = loadDistinctCuisines(connection)
			RecipeDraftPage(
				items = items,
				totalCount = totalCount,
				statusCounts = statusCounts,
				cuisines = cuisines,
				limit = normalizedLimit,
				offset = normalizedOffset,
			)
		}
	}

	fun findById(draftId: Int): RecipeDraftDetail? =
		dataSource.connection.use { connection ->
			connection.prepareStatement(
				"SELECT $SELECT_DETAIL_COLUMNS FROM recipe_drafts WHERE id = ?",
			).use { statement ->
				statement.setInt(1, draftId)
				statement.executeQuery().use { rs ->
					if (rs.next()) mapDetailRow(rs) else null
				}
			}
		}

	fun saveEdits(draftId: Int, update: RecipeDraftUpdate): Boolean {
		val ingredientsJson = update.ingredientGroups
			.takeIf { it.isNotEmpty() }
			?.let { groups -> json.encodeToString(ListSerializer(DraftIngredientGroup.serializer()), groups) }
		val normalizedSteps = update.generatedInstructionSteps
			.map(String::trim)
			.filter(String::isNotBlank)
		val stepsJson = if (normalizedSteps.isEmpty()) {
			null
		} else {
			json.encodeToString(ListSerializer(String.serializer()), normalizedSteps)
		}
		val imageBriefJson = update.imageBrief
			?.takeIf(RecipeImageBrief::isNotBlank)
			?.let { brief -> json.encodeToString(RecipeImageBrief.serializer(), brief) }

		return dataSource.connection.use { connection ->
			connection.prepareStatement(
				"""
				UPDATE recipe_drafts
				SET generated_title = ?,
					generated_description = ?,
					generated_ingredients_json = ?,
					generated_instruction_steps_json = ?,
					generated_image_url = ?,
					ai_image_brief_json = ?,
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
					editor_notes = ?,
					status = ?,
					updated_at = CURRENT_TIMESTAMP
				WHERE id = ?
				""".trimIndent(),
			).use { statement ->
				bindEditParameters(
					statement = statement,
					connection = connection,
					draftId = draftId,
					update = update,
					ingredientsJson = ingredientsJson,
					stepsJson = stepsJson,
					imageBriefJson = imageBriefJson,
				)
				statement.executeUpdate() > 0
			}
		}
	}

	fun approveDraft(draftId: Int): Boolean =
		dataSource.connection.use { connection ->
			connection.prepareStatement(
				"""
				UPDATE recipe_drafts
				SET status = ?,
					updated_at = CURRENT_TIMESTAMP
				WHERE id = ?
				""".trimIndent(),
			).use { statement ->
				statement.setString(1, RecipeDraftStatus.APPROVED.name)
				statement.setInt(2, draftId)
				statement.executeUpdate() > 0
			}
		}

	fun findDraftIdsByStatus(status: RecipeDraftStatus): List<Int> =
		dataSource.connection.use { connection ->
			connection.prepareStatement(
				"SELECT id FROM recipe_drafts WHERE status = ? ORDER BY id ASC",
			).use { statement ->
				statement.setString(1, status.name)
				statement.executeQuery().use { rs ->
					buildList {
						while (rs.next()) {
							add(rs.getInt(1))
						}
					}
				}
			}
		}

	fun rejectDraft(draftId: Int, editorNotes: String? = null): Boolean =
		dataSource.connection.use { connection ->
			val sql = if (editorNotes != null) {
				"""
				UPDATE recipe_drafts
				SET status = ?,
					editor_notes = ?,
					updated_at = CURRENT_TIMESTAMP
				WHERE id = ?
				""".trimIndent()
			} else {
				"""
				UPDATE recipe_drafts
				SET status = ?,
					updated_at = CURRENT_TIMESTAMP
				WHERE id = ?
				""".trimIndent()
			}
			connection.prepareStatement(sql).use { statement ->
				statement.setString(1, RecipeDraftStatus.REJECTED.name)
				if (editorNotes != null) {
					statement.setString(2, editorNotes.trim().takeIf(String::isNotBlank))
					statement.setInt(REJECT_DRAFT_ID_WITH_NOTES_INDEX, draftId)
				} else {
					statement.setInt(2, draftId)
				}
				statement.executeUpdate() > 0
			}
		}

	fun deleteDraft(draftId: Int): Boolean =
		dataSource.connection.use { connection ->
			connection.prepareStatement("DELETE FROM recipe_drafts WHERE id = ?").use { statement ->
				statement.setInt(1, draftId)
				statement.executeUpdate() > 0
			}
		}

	private fun bindEditParameters(
		statement: PreparedStatement,
		connection: Connection,
		draftId: Int,
		update: RecipeDraftUpdate,
		ingredientsJson: String?,
		stepsJson: String?,
		imageBriefJson: String?,
	) {
		statement.setString(
			DraftEditBindIndex.GENERATED_TITLE,
			update.generatedTitle?.trim()?.takeIf(String::isNotBlank)?.take(MAX_TITLE_LENGTH),
		)
		statement.setString(
			DraftEditBindIndex.GENERATED_DESCRIPTION,
			update.generatedDescription?.trim()?.takeIf(String::isNotBlank),
		)
		statement.setString(DraftEditBindIndex.GENERATED_INGREDIENTS_JSON, ingredientsJson)
		statement.setString(DraftEditBindIndex.GENERATED_STEPS_JSON, stepsJson)
		statement.setString(
			DraftEditBindIndex.GENERATED_IMAGE_URL,
			update.generatedImageUrl?.trim()?.takeIf(String::isNotBlank)?.take(MAX_IMAGE_URL_LENGTH),
		)
		statement.setString(DraftEditBindIndex.AI_IMAGE_BRIEF_JSON, imageBriefJson)
		setIntOrNull(statement, DraftEditBindIndex.TOTAL_TIME, update.totalTime)
		setIntOrNull(statement, DraftEditBindIndex.PREP_TIME, update.prepTime)
		setIntOrNull(statement, DraftEditBindIndex.COOK_TIME, update.cookTime)
		statement.setString(
			DraftEditBindIndex.YIELDS,
			update.yields?.trim()?.takeIf(String::isNotBlank)?.take(MAX_YIELDS_LENGTH),
		)
		statement.setString(
			DraftEditBindIndex.LANGUAGE,
			update.language.trim().ifBlank { DEFAULT_LANGUAGE }.take(MAX_LANGUAGE_LENGTH),
		)
		statement.setString(
			DraftEditBindIndex.CUISINE,
			update.cuisine?.trim()?.takeIf(String::isNotBlank)?.take(MAX_CUISINE_LENGTH),
		)
		statement.setString(
			DraftEditBindIndex.MEAL_TYPE,
			update.mealType?.trim()?.takeIf(String::isNotBlank),
		)
		statement.setString(
			DraftEditBindIndex.DIFFICULTY,
			update.difficulty?.trim()?.takeIf(String::isNotBlank)?.take(MAX_DIFFICULTY_LENGTH),
		)
		statement.setString(
			DraftEditBindIndex.COOKING_METHOD,
			update.cookingMethod?.trim()?.takeIf(String::isNotBlank)?.take(MAX_COOKING_METHOD_LENGTH),
		)
		setTextArrayOrNull(statement, connection, DraftEditBindIndex.DIETARY_PREFERENCES, update.dietaryPreferences)
		setTextArrayOrNull(statement, connection, DraftEditBindIndex.TAGS, update.tags)
		setTextArrayOrNull(statement, connection, DraftEditBindIndex.APPLIANCES, update.appliances)
		statement.setString(
			DraftEditBindIndex.MEASUREMENT_SYSTEM,
			update.measurementSystem?.trim()?.takeIf(String::isNotBlank)?.take(MAX_MEASUREMENT_SYSTEM_LENGTH),
		)
		statement.setString(
			DraftEditBindIndex.EDITOR_NOTES,
			update.editorNotes?.trim()?.takeIf(String::isNotBlank),
		)
		statement.setString(DraftEditBindIndex.STATUS, update.status.name)
		statement.setInt(DraftEditBindIndex.DRAFT_ID, draftId)
	}

	private fun buildFilterClause(query: RecipeDraftQuery): SqlFilterClause {
		val predicates = mutableListOf<String>()
		val params = mutableListOf<String>()

		query.status?.let { status ->
			predicates.add("status = ?")
			params.add(status.name)
		}
		query.searchQuery?.trim()?.takeIf(String::isNotBlank)?.let { search ->
			val pattern = "%${search.lowercase(Locale.ROOT)}%"
			predicates.add(
				"(LOWER(raw_title) LIKE ? OR LOWER(COALESCE(generated_title, '')) LIKE ? " +
					"OR LOWER(COALESCE(source_url, '')) LIKE ?)",
			)
			params.add(pattern)
			params.add(pattern)
			params.add(pattern)
		}
		query.cuisine?.trim()?.takeIf(String::isNotBlank)?.let { cuisine ->
			predicates.add("LOWER(COALESCE(cuisine, '')) = ?")
			params.add(cuisine.lowercase(Locale.ROOT))
		}
		when (query.imageFilter) {
			DraftImageFilter.ANY -> Unit
			DraftImageFilter.HAS_IMAGE ->
				predicates.add("generated_image_url IS NOT NULL AND TRIM(generated_image_url) <> ''")

			DraftImageFilter.MISSING_IMAGE ->
				predicates.add("(generated_image_url IS NULL OR TRIM(generated_image_url) = '')")
		}
		when (query.warningFilter) {
			DraftWarningFilter.ANY -> Unit
			DraftWarningFilter.HAS_WARNINGS ->
				predicates.add(
					"ai_validation_warnings_json IS NOT NULL " +
						"AND TRIM(ai_validation_warnings_json) NOT IN ('', '[]')",
				)

			DraftWarningFilter.NO_WARNINGS ->
				predicates.add(
					"(ai_validation_warnings_json IS NULL " +
						"OR TRIM(ai_validation_warnings_json) IN ('', '[]'))",
				)
		}

		val whereSql = if (predicates.isEmpty()) {
			""
		} else {
			"WHERE ${predicates.joinToString(" AND ")}"
		}
		return SqlFilterClause(whereSql = whereSql, params = params)
	}

	private fun countMatching(connection: Connection, filter: SqlFilterClause): Int =
		connection.prepareStatement("SELECT COUNT(*) FROM recipe_drafts ${filter.whereSql}").use { statement ->
			filter.params.forEachIndexed { index, value ->
				statement.setString(index + 1, value)
			}
			statement.executeQuery().use { rs ->
				if (rs.next()) rs.getInt(1) else 0
			}
		}

	private fun querySummaries(
		connection: Connection,
		filter: SqlFilterClause,
		sortBy: DraftSortBy,
		sortDirection: DraftSortDirection,
		limit: Int,
		offset: Int,
	): List<RecipeDraftSummary> {
		val dirSql = sortDirection.name
		val orderBySql = when (sortBy) {
			DraftSortBy.RECENTLY_UPDATED -> "updated_at $dirSql, id $dirSql"
			DraftSortBy.DRAFT_ID -> "id $dirSql"
			DraftSortBy.RECIPE_ID -> "published_recipe_id $dirSql NULLS LAST, id $dirSql"
		}
		val sql = """
			SELECT $SELECT_SUMMARY_COLUMNS
			FROM recipe_drafts
			${filter.whereSql}
			ORDER BY $orderBySql
			LIMIT ? OFFSET ?
		""".trimIndent()
		return connection.prepareStatement(sql).use { statement ->
			filter.params.forEachIndexed { index, value ->
				statement.setString(index + 1, value)
			}
			statement.setInt(filter.params.size + 1, limit)
			statement.setInt(filter.params.size + 2, offset)
			statement.executeQuery().use { rs ->
				buildList {
					while (rs.next()) {
						add(mapSummaryRow(rs))
					}
				}
			}
		}
	}

	private fun loadStatusCounts(connection: Connection): Map<RecipeDraftStatus, Int> =
		connection.prepareStatement("SELECT status, COUNT(*) FROM recipe_drafts GROUP BY status").use { statement ->
			statement.executeQuery().use { rs ->
				val counts = LinkedHashMap<RecipeDraftStatus, Int>()
				RecipeDraftStatus.entries.forEach { status -> counts[status] = 0 }
				while (rs.next()) {
					val status = RecipeDraftStatus.parseOrNull(rs.getString(1)) ?: continue
					counts[status] = rs.getInt(2)
				}
				counts
			}
		}

	private fun loadDistinctCuisines(connection: Connection): List<String> =
		connection.prepareStatement(
			"""
			SELECT DISTINCT cuisine
			FROM recipe_drafts
			WHERE cuisine IS NOT NULL AND TRIM(cuisine) <> ''
			ORDER BY cuisine ASC
			""".trimIndent(),
		).use { statement ->
			statement.executeQuery().use { rs ->
				buildList {
					while (rs.next()) {
						rs.getString(1)?.trim()?.takeIf(String::isNotBlank)?.let(::add)
					}
				}
			}
		}

	private fun mapSummaryRow(rs: ResultSet): RecipeDraftSummary {
		val generatedSteps = decodeStringList(rs.getString("generated_instruction_steps_json"))
		val generatedImageUrl = rs.getString("generated_image_url")?.trim()?.takeIf(String::isNotBlank)
		val warnings = decodeWarnings(rs.getString("ai_validation_warnings_json"))
		return RecipeDraftSummary(
			id = rs.getInt("id"),
			sourceUrl = rs.getString("source_url"),
			publishedRecipeId = rs.getObject("published_recipe_id")?.let { (it as Number).toInt() },
			status = RecipeDraftStatus.parseOrNull(rs.getString("status")) ?: RecipeDraftStatus.RAW,
			rawTitle = rs.getString("raw_title"),
			generatedTitle = rs.getString("generated_title"),
			cuisine = rs.getString("cuisine"),
			mealType = rs.getString("meal_type"),
			hasGeneratedSteps = generatedSteps.isNotEmpty(),
			hasGeneratedImage = generatedImageUrl != null,
			generatedImageUrl = generatedImageUrl,
			warningCount = warnings.size,
			updatedAt = rs.getTimestamp("updated_at")?.toInstant()?.toString(),
		)
	}

	private fun mapDetailRow(rs: ResultSet): RecipeDraftDetail {
		val record = RecipeDraftRecord(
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
			language = rs.getString("language") ?: DEFAULT_LANGUAGE,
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
		return RecipeDraftDetail(
			record = record,
			rawNutrients = decodeNutrients(rs.getString("raw_nutrients_json")),
			editorNotes = rs.getString("editor_notes"),
			aiGeneratedAt = rs.getTimestamp("ai_generated_at")?.toInstant()?.toString(),
			createdAt = rs.getTimestamp("created_at")?.toInstant()?.toString(),
			updatedAt = rs.getTimestamp("updated_at")?.toInstant()?.toString(),
		)
	}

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

	private fun decodeNutrients(rawJson: String?): Map<String, String?> {
		if (rawJson.isNullOrBlank()) return emptyMap()
		return runCatching {
			json.decodeFromString(MapSerializer(String.serializer(), String.serializer().nullable), rawJson)
		}.getOrDefault(emptyMap())
	}

	private fun readStringArray(rs: ResultSet, columnName: String): List<String> {
		val sqlArray = rs.getArray(columnName) ?: return emptyList()
		val raw = sqlArray.array
		return when (raw) {
			is Array<*> -> raw.mapNotNull { it?.toString()?.trim()?.takeIf(String::isNotBlank) }
			else -> emptyList()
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
