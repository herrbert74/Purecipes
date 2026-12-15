package app.purecipes.recipepipeline.release

import app.purecipes.backend.db.RecipeContentStatus
import app.purecipes.backend.feature.nutrition.RecipeNutritionService
import java.nio.file.Files
import java.nio.file.Path
import java.sql.Connection
import java.sql.PreparedStatement
import java.sql.ResultSet
import java.sql.Statement
import java.sql.Types
import javax.sql.DataSource

private const val UPLOADS_PATH_MARKER = "/uploads/recipes/"
private const val DEFAULT_LANGUAGE = "en"
private const val DEFAULT_REQUIREMENT = "REQUIRED"

private object SyncRecipeBindIndex {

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
	const val CALORIE_RANGE = 14
	const val DIETARY_PREFERENCES = 15
	const val TAGS = 16
	const val APPLIANCES = 17
	const val MEASUREMENT_SYSTEM = 18
	const val CONTENT_STATUS = 19
	const val EXTRA = 20
}

private object SyncGroupBindIndex {

	const val RECIPE_ID = 1
	const val NAME = 2
	const val ORDER_INDEX = 3
}

private object SyncIngredientBindIndex {

	const val GROUP_ID = 1
	const val INGREDIENT = 2
	const val ORDER_INDEX = 3
	const val REQUIREMENT = 4
	const val ALTERNATIVE_GROUP_KEY = 5
}

private object SyncStepBindIndex {

	const val RECIPE_ID = 1
	const val STEP = 2
	const val ORDER_INDEX = 3
}

internal data class ApprovedRecipeSyncOptions(
	val statuses: Set<RecipeContentStatus> = setOf(
		RecipeContentStatus.APPROVED,
		RecipeContentStatus.OPEN_SOURCE,
	),
	val recipeIds: Set<Int> = emptySet(),
	val publicBaseUrl: String? = null,
	val dryRun: Boolean = false,
	val calculateNutrition: Boolean = true,
	val imageManifestPath: Path? = null,
)

internal data class ApprovedRecipeSyncSummary(
	val scannedCount: Int,
	val insertedCount: Int,
	val updatedCount: Int,
	val syncedTargetRecipeIds: List<Int>,
	val referencedImageFiles: List<String>,
	val dryRun: Boolean,
)

private data class SyncIngredientRow(
	val ingredient: String,
	val requirement: String,
	val alternativeGroupKey: Int?,
)

private data class SyncIngredientGroupRow(
	val name: String,
	val ingredients: List<SyncIngredientRow>,
)

private data class SyncRecipeRow(
	val sourceRecipeId: Int,
	val sourceUrl: String?,
	val title: String,
	val description: String?,
	val instructions: String?,
	val totalTime: Int?,
	val prepTime: Int?,
	val cookTime: Int?,
	val yields: String?,
	val imageUrl: String?,
	val language: String,
	val cuisine: String?,
	val mealType: String?,
	val difficulty: String?,
	val cookingMethod: String?,
	val calorieRange: String?,
	val dietaryPreferences: List<String>,
	val tags: List<String>,
	val appliances: List<String>,
	val measurementSystem: String?,
	val contentStatus: RecipeContentStatus,
	val ingredientGroups: List<SyncIngredientGroupRow>,
	val instructionSteps: List<String>,
)

internal class ApprovedRecipeSyncer(
	private val sourceDataSource: DataSource,
	private val targetDataSource: DataSource,
	private val nutritionCalculator: (List<Int>) -> Unit = { recipeIds ->
		RecipeNutritionService(targetDataSource).calculateAndPersistRecipeIds(recipeIds).let { }
	},
) {

	fun sync(options: ApprovedRecipeSyncOptions = ApprovedRecipeSyncOptions()): ApprovedRecipeSyncSummary {
		val sourceRecipes = loadSourceRecipes(options)
		val normalizedBaseUrl = options.publicBaseUrl?.trim()?.trimEnd('/')?.takeIf(String::isNotBlank)
		val referencedImages = linkedSetOf<String>()
		val syncedTargetIds = mutableListOf<Int>()
		var insertedCount = 0
		var updatedCount = 0

		targetDataSource.connection.use { targetConnection ->
			sourceRecipes.forEach { sourceRecipe ->
				extractUploadFileName(sourceRecipe.imageUrl)?.let(referencedImages::add)
				val rewrittenRecipe = sourceRecipe.copy(
					imageUrl = rewriteImageUrl(sourceRecipe.imageUrl, normalizedBaseUrl),
				)
				val existingTargetId = findTargetRecipeId(targetConnection, rewrittenRecipe)
				if (existingTargetId != null) {
					updatedCount += 1
					if (!options.dryRun) {
						syncRecipeInTransaction(targetConnection, existingTargetId, rewrittenRecipe)
						syncedTargetIds.add(existingTargetId)
					}
				} else {
					insertedCount += 1
					if (!options.dryRun) {
						val newId = syncRecipeInTransaction(targetConnection, null, rewrittenRecipe)
						syncedTargetIds.add(newId)
					}
				}
			}
		}

		if (!options.dryRun && options.calculateNutrition && syncedTargetIds.isNotEmpty()) {
			nutritionCalculator(syncedTargetIds)
		}

		val sortedImages = referencedImages.sorted()
		options.imageManifestPath?.let { manifestPath ->
			manifestPath.parent?.let(Files::createDirectories)
			val content = if (sortedImages.isEmpty()) "" else sortedImages.joinToString("\n") + "\n"
			Files.writeString(manifestPath, content)
		}

		return ApprovedRecipeSyncSummary(
			scannedCount = sourceRecipes.size,
			insertedCount = insertedCount,
			updatedCount = updatedCount,
			syncedTargetRecipeIds = syncedTargetIds,
			referencedImageFiles = sortedImages,
			dryRun = options.dryRun,
		)
	}

	private fun loadSourceRecipes(options: ApprovedRecipeSyncOptions): List<SyncRecipeRow> {
		if (options.statuses.isEmpty()) {
			return emptyList()
		}
		val statusPlaceholders = options.statuses.joinToString(", ") { "?" }
		val idFilter = if (options.recipeIds.isEmpty()) {
			""
		} else {
			" AND id IN (${options.recipeIds.joinToString(", ") { "?" }})"
		}
		val sql = """
			SELECT id, source_url, title, description, instructions,
				total_time, prep_time, cook_time, yields, image_url,
				language, cuisine, meal_type, difficulty, cooking_method,
				calorie_range, dietary_preferences, tags, appliances,
				measurement_system, content_status
			FROM recipes
			WHERE is_private = FALSE
				AND created_by_user_id IS NULL
				AND content_status IN ($statusPlaceholders)
				$idFilter
			ORDER BY id ASC
		""".trimIndent()
		return sourceDataSource.connection.use { connection ->
			connection.prepareStatement(sql).use { statement ->
				var paramIndex = 1
				options.statuses.forEach { status ->
					statement.setString(paramIndex++, status.name)
				}
				options.recipeIds.forEach { id ->
					statement.setInt(paramIndex++, id)
				}
				statement.executeQuery().use { rs ->
					buildList {
						while (rs.next()) {
							val recipeId = rs.getInt("id")
							add(
								mapSourceRecipe(
									rs = rs,
									ingredientGroups = loadIngredientGroups(connection, recipeId),
									instructionSteps = loadInstructionSteps(connection, recipeId),
								),
							)
						}
					}
				}
			}
		}
	}

	private fun mapSourceRecipe(
		rs: ResultSet,
		ingredientGroups: List<SyncIngredientGroupRow>,
		instructionSteps: List<String>,
	): SyncRecipeRow = SyncRecipeRow(
		sourceRecipeId = rs.getInt("id"),
		sourceUrl = rs.getString("source_url")?.trim()?.takeIf(String::isNotBlank),
		title = rs.getString("title"),
		description = rs.getString("description"),
		instructions = rs.getString("instructions"),
		totalTime = rs.getObject("total_time")?.let { (it as Number).toInt() },
		prepTime = rs.getObject("prep_time")?.let { (it as Number).toInt() },
		cookTime = rs.getObject("cook_time")?.let { (it as Number).toInt() },
		yields = rs.getString("yields"),
		imageUrl = rs.getString("image_url"),
		language = rs.getString("language") ?: DEFAULT_LANGUAGE,
		cuisine = rs.getString("cuisine"),
		mealType = rs.getString("meal_type"),
		difficulty = rs.getString("difficulty"),
		cookingMethod = rs.getString("cooking_method"),
		calorieRange = rs.getString("calorie_range"),
		dietaryPreferences = readStringArray(rs, "dietary_preferences"),
		tags = readStringArray(rs, "tags"),
		appliances = readStringArray(rs, "appliances"),
		measurementSystem = rs.getString("measurement_system"),
		contentStatus = RecipeContentStatus.parseOrNull(rs.getString("content_status"))
			?: RecipeContentStatus.APPROVED,
		ingredientGroups = ingredientGroups,
		instructionSteps = instructionSteps,
	)

	private fun loadIngredientGroups(
		connection: Connection,
		recipeId: Int,
	): List<SyncIngredientGroupRow> {
		val groups = connection.prepareStatement(
			"SELECT id, name FROM ingredient_groups WHERE recipe_id = ? ORDER BY order_index ASC, id ASC",
		).use { statement ->
			statement.setInt(1, recipeId)
			statement.executeQuery().use { rs ->
				buildList {
					while (rs.next()) {
						add(rs.getInt("id") to rs.getString("name").orEmpty())
					}
				}
			}
		}
		return groups.map { (groupId, groupName) ->
			SyncIngredientGroupRow(
				name = groupName,
				ingredients = loadIngredientsForGroup(connection, groupId),
			)
		}
	}

	private fun loadIngredientsForGroup(
		connection: Connection,
		groupId: Int,
	): List<SyncIngredientRow> = connection.prepareStatement(
		"""
		SELECT ingredient, requirement, alternative_group_key
		FROM ingredients
		WHERE ingredient_group_id = ?
		ORDER BY order_index ASC, id ASC
		""".trimIndent(),
	).use { statement ->
		statement.setInt(1, groupId)
		statement.executeQuery().use { rs ->
			buildList {
				while (rs.next()) {
					add(
						SyncIngredientRow(
							ingredient = rs.getString("ingredient").orEmpty(),
							requirement = rs.getString("requirement") ?: DEFAULT_REQUIREMENT,
							alternativeGroupKey = rs.getObject("alternative_group_key")
								?.let { (it as Number).toInt() },
						),
					)
				}
			}
		}
	}

	private fun loadInstructionSteps(connection: Connection, recipeId: Int): List<String> =
		connection.prepareStatement(
			"SELECT step FROM instruction_steps WHERE recipe_id = ? ORDER BY order_index ASC, id ASC",
		).use { statement ->
			statement.setInt(1, recipeId)
			statement.executeQuery().use { rs ->
				buildList {
					while (rs.next()) {
						rs.getString("step")?.takeIf(String::isNotBlank)?.let(::add)
					}
				}
			}
		}

	private fun findTargetRecipeId(connection: Connection, recipe: SyncRecipeRow): Int? {
		val sourceUrl = recipe.sourceUrl ?: return null
		return connection.prepareStatement("SELECT id FROM recipes WHERE source_url = ?").use { statement ->
			statement.setString(1, sourceUrl)
			statement.executeQuery().use { rs ->
				if (rs.next()) rs.getInt(1) else null
			}
		}
	}

	private fun syncRecipeInTransaction(
		connection: Connection,
		existingTargetId: Int?,
		recipe: SyncRecipeRow,
	): Int {
		val previousAutoCommit = connection.autoCommit
		connection.autoCommit = false
		try {
			val targetRecipeId = if (existingTargetId != null) {
				updateTargetRecipe(connection, existingTargetId, recipe)
				existingTargetId
			} else {
				insertTargetRecipe(connection, recipe)
			}
			replaceTargetIngredientGroups(connection, targetRecipeId, recipe.ingredientGroups)
			replaceTargetInstructionSteps(connection, targetRecipeId, recipe.instructionSteps)
			connection.commit()
			return targetRecipeId
		} finally {
			if (!connection.isClosed) {
				connection.autoCommit = previousAutoCommit
			}
		}
	}

	private fun updateTargetRecipe(connection: Connection, targetRecipeId: Int, recipe: SyncRecipeRow) {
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
				calorie_range = ?,
				dietary_preferences = ?,
				tags = ?,
				appliances = ?,
				measurement_system = ?,
				content_status = ?
			WHERE id = ?
			""".trimIndent(),
		).use { statement ->
			bindRecipeColumns(statement, connection, recipe)
			statement.setInt(SyncRecipeBindIndex.EXTRA, targetRecipeId)
			statement.executeUpdate()
		}
	}

	private fun insertTargetRecipe(connection: Connection, recipe: SyncRecipeRow): Int =
		connection.prepareStatement(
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
				calorie_range,
				dietary_preferences,
				tags,
				appliances,
				measurement_system,
				content_status,
				source_url
			) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
			""".trimIndent(),
			Statement.RETURN_GENERATED_KEYS,
		).use { statement ->
			bindRecipeColumns(statement, connection, recipe)
			statement.setString(SyncRecipeBindIndex.EXTRA, recipe.sourceUrl)
			statement.executeUpdate()
			statement.generatedKeys.use { rs ->
				check(rs.next()) { "Inserted target recipe did not return a generated id." }
				rs.getInt(1)
			}
		}

	private fun bindRecipeColumns(
		statement: PreparedStatement,
		connection: Connection,
		recipe: SyncRecipeRow,
	) {
		statement.setString(SyncRecipeBindIndex.TITLE, recipe.title)
		statement.setString(SyncRecipeBindIndex.DESCRIPTION, recipe.description)
		statement.setString(SyncRecipeBindIndex.INSTRUCTIONS, recipe.instructions)
		setIntOrNull(statement, SyncRecipeBindIndex.TOTAL_TIME, recipe.totalTime)
		setIntOrNull(statement, SyncRecipeBindIndex.PREP_TIME, recipe.prepTime)
		setIntOrNull(statement, SyncRecipeBindIndex.COOK_TIME, recipe.cookTime)
		statement.setString(SyncRecipeBindIndex.YIELDS, recipe.yields)
		statement.setString(SyncRecipeBindIndex.IMAGE_URL, recipe.imageUrl)
		statement.setString(SyncRecipeBindIndex.LANGUAGE, recipe.language)
		statement.setString(SyncRecipeBindIndex.CUISINE, recipe.cuisine)
		statement.setString(SyncRecipeBindIndex.MEAL_TYPE, recipe.mealType)
		statement.setString(SyncRecipeBindIndex.DIFFICULTY, recipe.difficulty)
		statement.setString(SyncRecipeBindIndex.COOKING_METHOD, recipe.cookingMethod)
		statement.setString(SyncRecipeBindIndex.CALORIE_RANGE, recipe.calorieRange)
		setTextArrayOrNull(statement, connection, SyncRecipeBindIndex.DIETARY_PREFERENCES, recipe.dietaryPreferences)
		setTextArrayOrNull(statement, connection, SyncRecipeBindIndex.TAGS, recipe.tags)
		setTextArrayOrNull(statement, connection, SyncRecipeBindIndex.APPLIANCES, recipe.appliances)
		statement.setString(SyncRecipeBindIndex.MEASUREMENT_SYSTEM, recipe.measurementSystem)
		statement.setString(SyncRecipeBindIndex.CONTENT_STATUS, recipe.contentStatus.name)
	}

	private fun replaceTargetIngredientGroups(
		connection: Connection,
		targetRecipeId: Int,
		groups: List<SyncIngredientGroupRow>,
	) {
		connection.prepareStatement("DELETE FROM ingredient_groups WHERE recipe_id = ?").use { statement ->
			statement.setInt(1, targetRecipeId)
			statement.executeUpdate()
		}
		if (groups.isEmpty()) {
			return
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
					groupStmt.setInt(SyncGroupBindIndex.RECIPE_ID, targetRecipeId)
					groupStmt.setString(SyncGroupBindIndex.NAME, group.name)
					groupStmt.setInt(SyncGroupBindIndex.ORDER_INDEX, groupIndex)
					groupStmt.executeUpdate()
					val groupId = groupStmt.generatedKeys.use { rs ->
						check(rs.next()) { "Inserted target ingredient group did not return a generated id." }
						rs.getInt(1)
					}
					group.ingredients.forEachIndexed { ingredientIndex, item ->
						ingredientStmt.setInt(SyncIngredientBindIndex.GROUP_ID, groupId)
						ingredientStmt.setString(SyncIngredientBindIndex.INGREDIENT, item.ingredient)
						ingredientStmt.setInt(SyncIngredientBindIndex.ORDER_INDEX, ingredientIndex)
						ingredientStmt.setString(SyncIngredientBindIndex.REQUIREMENT, item.requirement)
						setIntOrNull(
							statement = ingredientStmt,
							index = SyncIngredientBindIndex.ALTERNATIVE_GROUP_KEY,
							value = item.alternativeGroupKey,
						)
						ingredientStmt.addBatch()
					}
					ingredientStmt.executeBatch()
				}
			}
		}
	}

	private fun replaceTargetInstructionSteps(
		connection: Connection,
		targetRecipeId: Int,
		steps: List<String>,
	) {
		connection.prepareStatement("DELETE FROM instruction_steps WHERE recipe_id = ?").use { statement ->
			statement.setInt(1, targetRecipeId)
			statement.executeUpdate()
		}
		if (steps.isEmpty()) {
			return
		}
		connection.prepareStatement(
			"INSERT INTO instruction_steps (recipe_id, step, order_index) VALUES (?, ?, ?)",
		).use { statement ->
			steps.forEachIndexed { index, step ->
				statement.setInt(SyncStepBindIndex.RECIPE_ID, targetRecipeId)
				statement.setString(SyncStepBindIndex.STEP, step)
				statement.setInt(SyncStepBindIndex.ORDER_INDEX, index)
				statement.addBatch()
			}
			statement.executeBatch()
		}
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
		if (values.isEmpty()) {
			statement.setNull(index, Types.ARRAY)
		} else {
			statement.setArray(index, connection.createArrayOf("text", values.toTypedArray()))
		}
	}

	companion object {

		fun extractUploadFileName(imageUrl: String?): String? {
			val trimmed = imageUrl?.trim()?.takeIf(String::isNotBlank)
			val markerIndex = trimmed?.indexOf(UPLOADS_PATH_MARKER) ?: -1
			val remainder = if (trimmed != null && markerIndex >= 0) {
				trimmed.substring(markerIndex + UPLOADS_PATH_MARKER.length)
					.substringBefore('?')
					.substringBefore('#')
					.trim('/')
			} else {
				null
			}
			return remainder?.takeIf { it.isNotBlank() && !it.contains("..") && !it.contains('/') }
		}

		fun rewriteImageUrl(imageUrl: String?, normalizedPublicBaseUrl: String?): String? {
			val fileName = extractUploadFileName(imageUrl)
			return if (fileName != null && !normalizedPublicBaseUrl.isNullOrBlank()) {
				"$normalizedPublicBaseUrl$UPLOADS_PATH_MARKER$fileName"
			} else {
				imageUrl
			}
		}
	}
}
