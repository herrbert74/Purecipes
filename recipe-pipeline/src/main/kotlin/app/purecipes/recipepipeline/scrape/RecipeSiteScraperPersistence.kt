package app.purecipes.recipepipeline.scrape

import app.purecipes.backend.db.Db
import app.purecipes.backend.db.RecipeContentStatus
import app.purecipes.backend.scraping.extractScrapedDietaryPreferences
import app.purecipes.recipepipeline.staging.IngestionTarget
import app.purecipes.recipepipeline.staging.RecipeDraftInput
import app.purecipes.recipepipeline.staging.RecipeDraftRepository
import kotlinx.serialization.SerializationException
import java.io.File
import java.io.IOException
import java.sql.Connection
import java.sql.DriverManager
import java.sql.PreparedStatement
import java.sql.Types

private const val IMPORT_PROGRESS_INTERVAL = 100
private const val ERROR_MESSAGE_PREVIEW_LENGTH = 200
private const val MAX_DB_INGREDIENT_LENGTH = 255

fun ensureSchema(config: Config) {
	Db.create(
		url = buildJdbcUrl(config),
		user = config.dbUser ?: "postgres",
		password = config.dbPassword ?: "postgres",
	)
}

fun findRecipeIdBySourceUrl(connection: Connection, sourceUrl: String): Int? {
	connection.prepareStatement("SELECT id FROM recipes WHERE source_url = ?").use { ps ->
		ps.setString(1, sourceUrl)
		ps.executeQuery().use { rs ->
			return if (rs.next()) rs.getInt(1) else null
		}
	}
}

fun isDuplicate(connection: Connection, sourceUrl: String): Boolean =
	findRecipeIdBySourceUrl(connection, sourceUrl) != null

fun saveRecipe(
	connection: Connection,
	recipe: RecipeData,
	upsertExisting: Boolean = false,
	contentStatus: RecipeContentStatus = RecipeContentStatus.LEGACY_SCRAPED,
): Int? {
	val existingId = findRecipeIdBySourceUrl(connection, recipe.sourceUrl)
	if (existingId != null && !upsertExisting) return null
	val measurementSystem = detectMeasurementSystem(recipe.ingredientGroups)
	val categoryColumns = mapCategoryToColumns(recipe.category)
	if (categoryColumns.unmatchedLabels.isNotEmpty()) {
		println("Unmapped category labels for ${recipe.sourceUrl}: ${categoryColumns.unmatchedLabels.joinToString()}")
	}
	val recipeId = if (existingId == null) {
		insertRecipeRecord(connection, recipe, categoryColumns, measurementSystem, contentStatus)
	} else {
		updateRecipeRecord(connection, existingId, recipe, categoryColumns, measurementSystem, contentStatus)
		deleteRecipeDerivedRowsForUpsert(connection, existingId)
		existingId
	}
	saveRecipeIngredientGroups(connection, recipe, recipeId)
	saveRecipeInstructions(connection, recipe, recipeId)
	saveScrapedRecipeNutrition(connection, recipe, recipeId)
	connection.commit()
	return recipeId
}

fun saveRecipeToDrafts(
	connection: Connection,
	recipe: RecipeData,
	upsertExisting: Boolean = false,
	draftRepository: RecipeDraftRepository = RecipeDraftRepository(),
): Int? {
	val measurementSystem = detectMeasurementSystem(recipe.ingredientGroups)
	val categoryColumns = mapCategoryToColumns(recipe.category)
	if (categoryColumns.unmatchedLabels.isNotEmpty()) {
		println("Unmapped category labels for ${recipe.sourceUrl}: ${categoryColumns.unmatchedLabels.joinToString()}")
	}
	val draft = RecipeDraftInput(
		sourceUrl = recipe.sourceUrl,
		rawTitle = recipe.title,
		ingredientGroups = recipe.ingredientGroups,
		rawInstructions = recipe.instructions,
		rawInstructionSteps = recipe.instructionList,
		rawImageUrl = recipe.image,
		rawNutrients = recipe.nutrients,
		totalTime = recipe.totalTime,
		prepTime = recipe.prepTime,
		cookTime = recipe.cookTime,
		yields = recipe.yields,
		language = recipe.language ?: "en",
		cuisine = recipe.cuisine,
		mealType = categoryColumns.mealType,
		difficulty = categoryColumns.difficulty,
		cookingMethod = categoryColumns.cookingMethod,
		dietaryPreferences = resolveDietaryPreferences(recipe, categoryColumns),
		tags = categoryColumns.tags,
		appliances = recipe.appliances,
		measurementSystem = measurementSystem,
	)
	val draftId = draftRepository.saveDraft(connection, draft, upsertExisting)
	connection.commit()
	return draftId
}

private fun updateRecipeRecord(
	connection: Connection,
	recipeId: Int,
	recipe: RecipeData,
	categoryColumns: ScrapedCategoryColumns,
	measurementSystem: String?,
	contentStatus: RecipeContentStatus,
) {
	connection.prepareStatement(
		"""
		UPDATE recipes SET
			title = ?,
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
			measurement_system = ?,
			appliances = ?,
			content_status = ?
		WHERE id = ?
		""".trimIndent(),
	).use { ps ->
		var col = 1
		ps.setString(col++, recipe.title)
		ps.setString(col++, recipe.instructions)
		ps.setObject(col++, recipe.totalTime)
		ps.setObject(col++, recipe.prepTime)
		ps.setObject(col++, recipe.cookTime)
		ps.setString(col++, recipe.yields)
		ps.setString(col++, recipe.image)
		ps.setString(col++, recipe.language ?: "en")
		ps.setString(col++, recipe.cuisine)
		ps.setString(col++, categoryColumns.mealType)
		ps.setString(col++, categoryColumns.difficulty)
		ps.setString(col++, categoryColumns.cookingMethod)
		setTextArrayOrNull(ps, connection, col++, resolveDietaryPreferences(recipe, categoryColumns))
		setTextArrayOrNull(ps, connection, col++, categoryColumns.tags)
		ps.setString(col++, measurementSystem)
		setTextArrayOrNull(ps, connection, col++, recipe.appliances)
		ps.setString(col++, contentStatus.name)
		ps.setInt(col++, recipeId)
		ps.executeUpdate()
	}
}

private fun resolveDietaryPreferences(
	recipe: RecipeData,
	categoryColumns: ScrapedCategoryColumns,
): List<String> = recipe.dietaryPreferences.ifEmpty {
	extractScrapedDietaryPreferences(
		title = recipe.title,
		category = recipe.category,
		ingredients = recipe.ingredientGroups.flatMap { (_, items) -> items.map { it.text } },
		explicitLabels = categoryColumns.dietaryPreferences,
	)
}

private fun deleteRecipeDerivedRowsForUpsert(connection: Connection, recipeId: Int) {
	connection.prepareStatement("DELETE FROM ingredient_groups WHERE recipe_id = ?").use { ps ->
		ps.setInt(1, recipeId)
		ps.executeUpdate()
	}
	connection.prepareStatement("DELETE FROM instruction_steps WHERE recipe_id = ?").use { ps ->
		ps.setInt(1, recipeId)
		ps.executeUpdate()
	}
}

private fun insertRecipeRecord(
	connection: Connection,
	recipe: RecipeData,
	categoryColumns: ScrapedCategoryColumns,
	measurementSystem: String?,
	contentStatus: RecipeContentStatus,
): Int = connection.prepareStatement(
	"""
	INSERT INTO recipes (
		title,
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
		source_url,
		measurement_system,
		appliances,
		content_status
	)
	VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
	RETURNING id
	""".trimIndent(),
).use { ps ->
	var col = 1
	ps.setString(col++, recipe.title)
	ps.setString(col++, recipe.instructions)
	ps.setObject(col++, recipe.totalTime)
	ps.setObject(col++, recipe.prepTime)
	ps.setObject(col++, recipe.cookTime)
	ps.setString(col++, recipe.yields)
	ps.setString(col++, recipe.image)
	ps.setString(col++, recipe.language ?: "en")
	ps.setString(col++, recipe.cuisine)
	ps.setString(col++, categoryColumns.mealType)
	ps.setString(col++, categoryColumns.difficulty)
	ps.setString(col++, categoryColumns.cookingMethod)
	setTextArrayOrNull(ps, connection, col++, resolveDietaryPreferences(recipe, categoryColumns))
	setTextArrayOrNull(ps, connection, col++, categoryColumns.tags)
	ps.setString(col++, recipe.sourceUrl)
	ps.setString(col++, measurementSystem)
	setTextArrayOrNull(ps, connection, col++, recipe.appliances)
	ps.setString(col++, contentStatus.name)
	ps.executeQuery().use { rs ->
		rs.next()
		rs.getInt(1)
	}
}

private fun setTextArrayOrNull(
	ps: java.sql.PreparedStatement,
	connection: Connection,
	index: Int,
	values: List<String>,
) {
	if (values.isEmpty()) {
		ps.setNull(index, java.sql.Types.ARRAY)
	} else {
		ps.setArray(index, connection.createArrayOf("text", values.toTypedArray()))
	}
}

private fun saveRecipeIngredientGroups(connection: Connection, recipe: RecipeData, recipeId: Int) {
	val insertGroupSql = "INSERT INTO ingredient_groups (recipe_id, name, order_index) VALUES (?, ?, ?) RETURNING id"
	val insertIngredientSql =
		"""
		INSERT INTO ingredients (
			ingredient_group_id,
			ingredient,
			order_index,
			requirement,
			alternative_group_key
		) VALUES (?, ?, ?, ?, ?)
		""".trimIndent()

	recipe.ingredientGroups.forEachIndexed { groupIndex, (groupName, items) ->
		val groupId = connection.prepareStatement(insertGroupSql).use { ps ->
			var col = 1
			ps.setInt(col++, recipeId)
			ps.setString(col++, groupName)
			ps.setInt(col++, groupIndex)
			ps.executeQuery().use { rs ->
				rs.next()
				rs.getInt(1)
			}
		}

		connection.prepareStatement(insertIngredientSql).use { ps ->
			items.forEachIndexed { itemIndex, ingredient ->
				var col = 1
				ps.setInt(col++, groupId)
				ps.setString(col++, clampIngredientForDatabase(ingredient.text, recipe.sourceUrl))
				ps.setInt(col++, itemIndex)
				ps.setString(col++, ingredient.requirement)
				val altKey = ingredient.alternativeGroupKey
				if (altKey == null) {
					ps.setNull(col++, Types.INTEGER)
				} else {
					ps.setInt(col++, altKey)
				}
				ps.addBatch()
			}
			ps.executeBatch()
		}
	}
}

private fun saveRecipeInstructions(connection: Connection, recipe: RecipeData, recipeId: Int) {
	if (recipe.instructionList.isEmpty()) {
		return
	}
	connection.prepareStatement(
		"INSERT INTO instruction_steps (recipe_id, step, order_index) VALUES (?, ?, ?)"
	).use { ps ->
		recipe.instructionList.forEachIndexed { index, step ->
			var col = 1
			ps.setInt(col++, recipeId)
			ps.setString(col++, step)
			ps.setInt(col++, index)
			ps.addBatch()
		}
		ps.executeBatch()
	}
}

private val scrapedServingsRegex = Regex(
	pattern = """(\d+(?:\.\d+)?)\s*(?:servings?|serves|portions?|people|items?|pieces?|pancakes?|""" +
		"""biscuits?|cookies?|rolls?|muffins?|cupcakes?|buns?|bars?|loaves|loaf|batch|pie)""",
	option = RegexOption.IGNORE_CASE,
)

private val scrapedLeadingCountRegex = Regex(
	pattern = """^(\d+(?:\.\d+)?)\s*(?:x\s*)?(?:servings?|serves|items?|pieces?)""",
	option = RegexOption.IGNORE_CASE,
)

private fun parseScrapedServingCount(yields: String?): Double? {
	val trimmed = yields?.trim().orEmpty()
	if (trimmed.isEmpty()) {
		return null
	}
	val match = scrapedServingsRegex.find(trimmed) ?: scrapedLeadingCountRegex.find(trimmed)
	val count = match?.groupValues?.getOrNull(1)?.toDoubleOrNull()
	return if (count == null || count <= 0.0) null else count
}

private fun scaleScrapedNutrient(value: String?, multiplier: Double): Double? {
	val parsed = parseNumber(value) ?: return null
	return java.math.BigDecimal.valueOf(parsed * multiplier)
		.setScale(2, java.math.RoundingMode.HALF_UP)
		.toDouble()
}

private fun saveScrapedRecipeNutrition(connection: Connection, recipe: RecipeData, recipeId: Int) {
	if (!recipe.hasScrapedNutrition()) {
		return
	}
	val servingCount = parseScrapedServingCount(recipe.yields)
	val multiplier = if (servingCount != null && servingCount > 0.0) servingCount else 1.0
	val nutrients = recipe.nutrients
	connection.prepareStatement(
		"""
		INSERT INTO nutrition (
			recipe_id,
			calories,
			protein,
			carbohydrates,
			fat,
			fiber,
			sugar,
			sodium,
			calculation_source,
			serving_count
		)
		VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
		ON CONFLICT (recipe_id) DO UPDATE SET
			calories = EXCLUDED.calories,
			protein = EXCLUDED.protein,
			carbohydrates = EXCLUDED.carbohydrates,
			fat = EXCLUDED.fat,
			fiber = EXCLUDED.fiber,
			sugar = EXCLUDED.sugar,
			sodium = EXCLUDED.sodium,
			calculation_source = EXCLUDED.calculation_source,
			serving_count = EXCLUDED.serving_count
		""".trimIndent(),
	).use { ps ->
		var col = 1
		ps.setInt(col++, recipeId)
		ps.setObject(col++, scaleScrapedNutrient(nutrients["calories"], multiplier))
		ps.setObject(col++, scaleScrapedNutrient(nutrients["protein"], multiplier))
		ps.setObject(col++, scaleScrapedNutrient(nutrients["carbohydrates"], multiplier))
		ps.setObject(col++, scaleScrapedNutrient(nutrients["fat"], multiplier))
		ps.setObject(col++, scaleScrapedNutrient(nutrients["fiber"], multiplier))
		ps.setObject(col++, scaleScrapedNutrient(nutrients["sugar"], multiplier))
		ps.setObject(col++, scaleScrapedNutrient(nutrients["sodium"], multiplier))
		ps.setString(col++, "scraped")
		ps.setObject(col++, servingCount)
		ps.executeUpdate()
	}
}

private fun RecipeData.hasScrapedNutrition(): Boolean =
	nutrients.values.any { value ->
		!value.isNullOrBlank() && parseNumber(value) != null
	}

private fun findRepoRoot(): java.nio.file.Path? {
	val currentDirectory = java.nio.file.Path.of(System.getProperty("user.dir"))
	return generateSequence(currentDirectory) { path -> path.parent }
		.firstOrNull { candidate ->
			candidate.resolve("settings.gradle.kts").toFile().exists()
		}
}

fun nutritionDatabaseEnvironment(config: Config): Map<String, String> = buildMap {
	put("PURECIPES_DB_URL", buildJdbcUrl(config))
	val user = config.dbUser
		?: printUsageAndExit("For postgres mode provide --db-user (or include credentials in --db-dsn)")
	put("PURECIPES_DB_USER", user)
	config.dbPassword?.let { password -> put("PURECIPES_DB_PASSWORD", password) }
}

fun buildJdbcUrl(config: Config): String {
	if (!config.dbDsn.isNullOrBlank()) {
		return config.dbDsn
	}
	val dbName = config.dbName ?: printUsageAndExit("For postgres mode provide --db-dsn or --db-name")
	return "jdbc:postgresql://${config.dbHost}:${config.dbPort}/$dbName"
}

fun openConnection(config: Config): Connection {
	val jdbcUrl = buildJdbcUrl(config)
	return if (config.dbDsn.isNullOrBlank()) {
		val user = config.dbUser
			?: printUsageAndExit("For postgres mode provide --db-user (or include credentials in --db-dsn)")
		val props = java.util.Properties().apply {
			setProperty("user", user)
			if (!config.dbPassword.isNullOrBlank()) {
				setProperty("password", config.dbPassword)
			}
		}
		DriverManager.getConnection(jdbcUrl, props)
	} else {
		DriverManager.getConnection(jdbcUrl)
	}
}

val imperialUnitRegex = Regex(
	pattern =
		"(?<!\\p{L})(cups?|ounces?|ounce|oz|" +
			"pounds?|pound|lbs?|lb|fahrenheit|°f)\\b",
	options = setOf(RegexOption.IGNORE_CASE),
)

val metricUnitRegex = Regex(
	pattern =
		"(?<!\\p{L})(kilograms?|kilogram|kg|grams?|gram|g|milliliters?|milliliter|" +
			"ml|liters?|liter|l|celsius|°c)\\b",
	options = setOf(RegexOption.IGNORE_CASE),
)

fun precheckExistingUrls(config: Config, urls: List<String>): Set<String> {
	if (urls.isEmpty()) return emptySet()

	openConnection(config).use { connection ->
		connection.autoCommit = false
		ensureSchema(config)
		return collectExistingUrls(connection, urls, config.target)
	}
}

private fun collectExistingUrls(
	connection: Connection,
	urls: List<String>,
	target: IngestionTarget,
): Set<String> {
	val existingInRecipes = connection.prepareStatement("SELECT 1 FROM recipes WHERE source_url = ?").use { ps ->
		urls.mapNotNull { url ->
			ps.setString(1, url)
			ps.executeQuery().use { rs ->
				if (rs.next()) url else null
			}
		}.toSet()
	}
	return if (target == IngestionTarget.STAGING) {
		existingInRecipes + RecipeDraftRepository().findExistingDraftUrls(connection, urls)
	} else {
		existingInRecipes
	}
}

fun importJsonFilesToDb(config: Config, recipesDir: File) {
	val repoRoot = findRepoRoot()
	val gradlew = repoRoot?.resolve("gradlew")?.toFile()
	if (repoRoot != null && gradlew != null && gradlew.exists()) {
		delegateImportJsonToGradle(repoRoot, gradlew, config, recipesDir)
		return
	}

	val jsonFiles = recipesDir.walkTopDown()
		.filter { it.isFile && it.extension == "json" }
		.toList()
		.sortedBy { it.name }

	if (jsonFiles.isEmpty()) {
		println("No JSON files found under ${recipesDir.path}")
		return
	}

	println("Found ${jsonFiles.size} JSON files to import")

	openConnection(config).use { connection ->
		connection.autoCommit = false
		ensureSchema(config)
		val importedRecipeIds = importFilesToConnection(
			connection = connection,
			jsonFiles = jsonFiles,
			upsertExisting = config.upsertExisting,
			target = config.target,
			contentStatus = config.contentStatus,
		)
		runPostDirectImportHooks(config, recipesDir, importedRecipeIds)
	}
}

private fun delegateImportJsonToGradle(
	repoRoot: java.nio.file.Path,
	gradlew: File,
	config: Config,
	recipesDir: File,
) {
	println("Delegating JSON import to ./gradlew :recipe-pipeline:importJson...")
	val command = buildList {
		add(gradlew.absolutePath)
		add(":recipe-pipeline:importJson")
		add("-PimportJson.dir=${recipesDir.absolutePath}")
		add("-PimportJson.target=${config.target.name.lowercase()}")
		add("-PimportJson.contentStatus=${config.contentStatus.name}")
		if (config.upsertExisting) {
			add("-PimportJson.upsertExisting=true")
		}
		if (config.calculateNutrition) {
			add("-PimportJson.calculateNutrition=true")
		}
		add("-q")
	}
	val process = ProcessBuilder(command)
		.directory(repoRoot.toFile())
		.redirectErrorStream(true)
		.apply { environment().putAll(nutritionDatabaseEnvironment(config)) }
		.start()
	process.inputStream.bufferedReader().use { reader ->
		reader.forEachLine(::println)
	}
	val exitCode = process.waitFor()
	if (exitCode != 0) {
		error("importJson failed with exit code $exitCode")
	}
}

private fun runPostDirectImportHooks(config: Config, recipesDir: File, importedRecipeIds: List<Int>) {
	if (config.target != IngestionTarget.DIRECT) {
		return
	}
	if (config.parseNlp) {
		parseIngredientsWithNlp(recipesDir, importedRecipeIds)
	}
	if (config.calculateNutrition) {
		calculateNutritionForRecipes(config, importedRecipeIds)
	}
}

fun importFilesToConnection(
	connection: Connection,
	jsonFiles: List<File>,
	upsertExisting: Boolean = true,
	target: IngestionTarget = IngestionTarget.DIRECT,
	contentStatus: RecipeContentStatus = RecipeContentStatus.LEGACY_SCRAPED,
): List<Int> {
	var imported = 0
	var duplicates = 0
	var errors = 0
	val importedRecipeIds = mutableListOf<Int>()
	for (file in jsonFiles) {
		val (outcome, recipeId) = processRecipeFile(connection, file, upsertExisting, target, contentStatus)
		when (outcome) {
			ImportOutcome.SUCCESS -> {
				imported++
				recipeId?.let(importedRecipeIds::add)
				if (imported % IMPORT_PROGRESS_INTERVAL == 0) println("Imported $imported so far...")
			}

			ImportOutcome.DUPLICATE -> duplicates++
			ImportOutcome.ERROR -> errors++
		}
	}
	println("Import complete. Imported=$imported Duplicates=$duplicates Errors=$errors")
	return importedRecipeIds
}

private enum class ImportOutcome {
	SUCCESS, DUPLICATE, ERROR
}

private fun processRecipeFile(
	connection: Connection,
	file: File,
	upsertExisting: Boolean,
	target: IngestionTarget,
	contentStatus: RecipeContentStatus,
): Pair<ImportOutcome, Int?> {
	val recipe = safeParseRecipeFile(file)
	return when {
		recipe == null -> ImportOutcome.ERROR to null
		else -> {
			val recipeId = when (target) {
				IngestionTarget.STAGING -> saveRecipeToDrafts(connection, recipe, upsertExisting)
				IngestionTarget.DIRECT -> saveRecipe(connection, recipe, upsertExisting, contentStatus)
			}
			if (recipeId == null) {
				ImportOutcome.DUPLICATE to null
			} else {
				ImportOutcome.SUCCESS to recipeId
			}
		}
	}
}

private fun safeParseRecipeFile(file: File): RecipeData? {
	return try {
		parseRecipe(file.readText())
	} catch (e: IOException) {
		println("IMPORT ERROR ${file.path}: ${e.message?.take(ERROR_MESSAGE_PREVIEW_LENGTH)}")
		null
	} catch (e: SerializationException) {
		println("IMPORT ERROR ${file.path}: ${e.message?.take(ERROR_MESSAGE_PREVIEW_LENGTH)}")
		null
	}
}
