package app.purecipes.recipepipeline.staging

import app.purecipes.backend.db.RecipeContentStatus
import app.purecipes.backend.db.RecipeDraftStatus
import app.purecipes.backend.scraping.ProcessedScrapedIngredient
import app.purecipes.recipepipeline.common.ProgressLogger
import java.sql.Connection
import java.sql.ResultSet
import java.sql.SQLException
import javax.sql.DataSource

data class SeedRecipeDraftsSummary(
	val scannedLegacyRecipes: Int,
	val seededCount: Int,
	val skippedExistingCount: Int,
	val seededDraftIds: List<Int>,
)

data class SeedRecipeDraftsOptions(
	val dryRun: Boolean = false,
	val limit: Int? = null,
	val minRecipeId: Int? = null,
	val maxRecipeId: Int? = null,
)

private sealed interface SeedRowOutcome {
	data object Skipped : SeedRowOutcome
	data object DryRunSeeded : SeedRowOutcome
	data class Seeded(val draftId: Int) : SeedRowOutcome
}

private data class LegacyRecipeRow(
	val id: Int,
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
	val dietaryPreferences: List<String>,
	val tags: List<String>,
	val appliances: List<String>,
	val measurementSystem: String?,
)

class SeedRecipeDraftsTool(
	private val dataSource: DataSource,
	private val draftRepository: RecipeDraftRepository = RecipeDraftRepository(),
) {

	fun seedLegacyRecipes(options: SeedRecipeDraftsOptions = SeedRecipeDraftsOptions()): SeedRecipeDraftsSummary {
		dataSource.connection.use { connection ->
			val legacyRows = loadLegacyRecipes(connection, options.minRecipeId, options.maxRecipeId)
			if (legacyRows.isEmpty()) {
				return SeedRecipeDraftsSummary(
					scannedLegacyRecipes = 0,
					seededCount = 0,
					skippedExistingCount = 0,
					seededDraftIds = emptyList(),
				)
			}

			val progressLogger = ProgressLogger(
				stepLabel = "Seeding recipe drafts from legacy recipes",
				total = legacyRows.size,
				startMessage = "Found ${legacyRows.size} legacy scraped recipes to inspect...",
			)
			val previousAutoCommit = connection.autoCommit
			if (!options.dryRun) {
				connection.autoCommit = false
			}
			return try {
				val summary = processLegacyRows(connection, legacyRows, options, progressLogger)
				if (!options.dryRun) {
					connection.commit()
				}
				summary
			} catch (exception: SQLException) {
				if (!options.dryRun) {
					connection.rollback()
				}
				throw exception
			} finally {
				connection.autoCommit = previousAutoCommit
			}
		}
	}

	private fun processLegacyRows(
		connection: Connection,
		legacyRows: List<LegacyRecipeRow>,
		options: SeedRecipeDraftsOptions,
		progressLogger: ProgressLogger,
	): SeedRecipeDraftsSummary {
		var seededCount = 0
		var skippedCount = 0
		val seededDraftIds = mutableListOf<Int>()
		val seenCanonicalSlugs = loadExistingCanonicalSlugs(connection).toMutableSet()
		for ((index, row) in legacyRows.withIndex()) {
			if (options.limit != null && seededCount >= options.limit) {
				break
			}
			val canonicalSlug = canonicalSyndicatedSlug(row.sourceUrl)
			val outcome = seedSingleLegacyRow(connection, row, canonicalSlug, seenCanonicalSlugs, options.dryRun)
			when (outcome) {
				SeedRowOutcome.Skipped -> skippedCount += 1
				SeedRowOutcome.DryRunSeeded -> {
					seededCount += 1
					canonicalSlug?.let(seenCanonicalSlugs::add)
				}
				is SeedRowOutcome.Seeded -> {
					seededCount += 1
					seededDraftIds += outcome.draftId
					canonicalSlug?.let(seenCanonicalSlugs::add)
				}
			}
			progressLogger.onItemProcessed(index + 1)
		}
		return SeedRecipeDraftsSummary(
			scannedLegacyRecipes = legacyRows.size,
			seededCount = seededCount,
			skippedExistingCount = skippedCount,
			seededDraftIds = seededDraftIds,
		)
	}

	private fun seedSingleLegacyRow(
		connection: Connection,
		row: LegacyRecipeRow,
		canonicalSlug: String?,
		seenCanonicalSlugs: Set<String>,
		dryRun: Boolean,
	): SeedRowOutcome = when {
		isAlreadySeeded(connection, row, canonicalSlug, seenCanonicalSlugs) -> SeedRowOutcome.Skipped
		dryRun -> SeedRowOutcome.DryRunSeeded
		else -> {
			val draft = buildDraftInput(connection, row)
			val draftId = draftRepository.saveDraft(connection, draft, upsertExisting = false)
			if (draftId == null) SeedRowOutcome.Skipped else SeedRowOutcome.Seeded(draftId)
		}
	}

	private fun isAlreadySeeded(
		connection: Connection,
		row: LegacyRecipeRow,
		canonicalSlug: String?,
		seenCanonicalSlugs: Set<String>,
	): Boolean =
		draftRepository.findDraftIdByPublishedRecipeId(connection, row.id) != null ||
			(row.sourceUrl != null && draftRepository.findDraftIdBySourceUrl(connection, row.sourceUrl) != null) ||
			(canonicalSlug != null && canonicalSlug in seenCanonicalSlugs)

	private fun loadExistingCanonicalSlugs(connection: Connection): Set<String> =
		connection.prepareStatement(
			"SELECT source_url FROM recipe_drafts WHERE source_url IS NOT NULL",
		).use { statement ->
			statement.executeQuery().use { rs ->
				buildSet {
					while (rs.next()) {
						canonicalSyndicatedSlug(rs.getString("source_url"))?.let(::add)
					}
				}
			}
		}

	private fun canonicalSyndicatedSlug(rawUrl: String?): String? {
		val withoutQuery = rawUrl?.trim()?.lowercase()
			?.takeIf(String::isNotBlank)
			?.substringBefore('?')
			?.substringBefore('#')
			?.trimEnd('/')
		val isSyndicatedPairHost = withoutQuery != null && (
			withoutQuery.contains("bonappetit.com/recipe/") ||
				withoutQuery.contains("epicurious.com/recipes/food/views/")
			)
		return if (isSyndicatedPairHost) {
			withoutQuery.substringAfterLast('/')
				.removePrefix("ba-syn-")
				.trim()
				.takeIf(String::isNotBlank)
				?.let { "conde-nast:$it" }
		} else {
			null
		}
	}

	private fun buildDraftInput(connection: Connection, row: LegacyRecipeRow): RecipeDraftInput {
		val ingredientGroups = loadIngredientGroups(connection, row.id)
		val instructionSteps = loadInstructionSteps(connection, row.id)
		return RecipeDraftInput(
			sourceUrl = row.sourceUrl,
			publishedRecipeId = row.id,
			rawTitle = row.title,
			rawDescription = row.description,
			ingredientGroups = ingredientGroups,
			rawInstructions = row.instructions,
			rawInstructionSteps = instructionSteps,
			rawImageUrl = row.imageUrl,
			totalTime = row.totalTime,
			prepTime = row.prepTime,
			cookTime = row.cookTime,
			yields = row.yields,
			language = row.language,
			cuisine = row.cuisine,
			mealType = row.mealType,
			difficulty = row.difficulty,
			cookingMethod = row.cookingMethod,
			dietaryPreferences = row.dietaryPreferences,
			tags = row.tags,
			appliances = row.appliances,
			measurementSystem = row.measurementSystem,
			status = RecipeDraftStatus.RAW,
		)
	}

	private fun loadLegacyRecipes(
		connection: Connection,
		minRecipeId: Int?,
		maxRecipeId: Int?,
	): List<LegacyRecipeRow> {
		val conditions = mutableListOf(
			"content_status = ?",
			"created_by_user_id IS NULL",
		)
		val params = mutableListOf<Any>(RecipeContentStatus.LEGACY_SCRAPED.name)
		if (minRecipeId != null) {
			conditions += "id >= ?"
			params += minRecipeId
		}
		if (maxRecipeId != null) {
			conditions += "id <= ?"
			params += maxRecipeId
		}
		val sql = """
			SELECT
				id,
				source_url,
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
				measurement_system
			FROM recipes
			WHERE ${conditions.joinToString(" AND ")}
			ORDER BY id ASC
		""".trimIndent()
		return connection.prepareStatement(sql).use { statement ->
			params.forEachIndexed { index, param ->
				when (param) {
					is String -> statement.setString(index + 1, param)
					is Int -> statement.setInt(index + 1, param)
				}
			}
			statement.executeQuery().use { rs ->
				buildList {
					while (rs.next()) {
						add(readLegacyRecipeRow(rs))
					}
				}
			}
		}
	}

	private fun readLegacyRecipeRow(rs: ResultSet): LegacyRecipeRow = LegacyRecipeRow(
		id = rs.getInt("id"),
		sourceUrl = rs.getString("source_url")?.trim()?.takeIf(String::isNotBlank),
		title = rs.getString("title"),
		description = rs.getString("description"),
		instructions = rs.getString("instructions"),
		totalTime = rs.getObject("total_time")?.let { (it as Number).toInt() },
		prepTime = rs.getObject("prep_time")?.let { (it as Number).toInt() },
		cookTime = rs.getObject("cook_time")?.let { (it as Number).toInt() },
		yields = rs.getString("yields"),
		imageUrl = rs.getString("image_url"),
		language = rs.getString("language")?.takeIf(String::isNotBlank) ?: "en",
		cuisine = rs.getString("cuisine"),
		mealType = rs.getString("meal_type"),
		difficulty = rs.getString("difficulty"),
		cookingMethod = rs.getString("cooking_method"),
		dietaryPreferences = readStringArray(rs, "dietary_preferences"),
		tags = readStringArray(rs, "tags"),
		appliances = readStringArray(rs, "appliances"),
		measurementSystem = rs.getString("measurement_system"),
	)

	private fun loadIngredientGroups(
		connection: Connection,
		recipeId: Int,
	): List<Pair<String?, List<ProcessedScrapedIngredient>>> {
		val sql = """
			SELECT
				g.id AS group_id,
				g.name AS group_name,
				i.ingredient AS ingredient,
				i.requirement AS requirement,
				i.alternative_group_key AS alternative_group_key
			FROM ingredient_groups g
			LEFT JOIN ingredients i ON i.ingredient_group_id = g.id
			WHERE g.recipe_id = ?
			ORDER BY g.order_index ASC, i.order_index ASC
		""".trimIndent()
		val groups = LinkedHashMap<Int, Pair<String?, MutableList<ProcessedScrapedIngredient>>>()
		connection.prepareStatement(sql).use { statement ->
			statement.setInt(1, recipeId)
			statement.executeQuery().use { rs ->
				while (rs.next()) {
					appendIngredientGroupRow(rs, groups)
				}
			}
		}
		return groups.values.map { (name, items) -> name to items.toList() }
	}

	private fun appendIngredientGroupRow(
		rs: ResultSet,
		groups: MutableMap<Int, Pair<String?, MutableList<ProcessedScrapedIngredient>>>,
	) {
		val groupId = rs.getInt("group_id")
		val groupName = rs.getString("group_name")?.takeIf(String::isNotBlank)
		val entry = groups.getOrPut(groupId) { groupName to mutableListOf() }
		val text = rs.getString("ingredient")?.trim()
		if (!text.isNullOrBlank()) {
			val requirement = rs.getString("requirement")?.takeIf(String::isNotBlank) ?: "REQUIRED"
			val altKey = rs.getObject("alternative_group_key")?.let { (it as Number).toInt() }
			entry.second += ProcessedScrapedIngredient(
				text = text,
				requirement = requirement,
				alternativeGroupKey = altKey,
			)
		}
	}

	private fun loadInstructionSteps(connection: Connection, recipeId: Int): List<String> =
		connection.prepareStatement(
			"SELECT step FROM instruction_steps WHERE recipe_id = ? ORDER BY order_index ASC",
		).use { statement ->
			statement.setInt(1, recipeId)
			statement.executeQuery().use { rs ->
				buildList {
					while (rs.next()) {
						val step = rs.getString("step")?.trim()
						if (!step.isNullOrBlank()) {
							add(step)
						}
					}
				}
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
}
