package app.purecipes.recipepipeline.review

import app.purecipes.backend.feature.nutrition.IngredientLineParser
import app.purecipes.backend.feature.nutrition.NutritionLookupIndex
import app.purecipes.backend.feature.nutrition.NutritionLookupRepository
import app.purecipes.backend.feature.nutrition.NutritionNameNormalizer
import java.nio.file.Files
import java.nio.file.Path
import java.util.Locale
import javax.sql.DataSource
import kotlin.io.path.exists
import kotlin.io.path.readText
import kotlin.io.path.writeText

private const val SCORE_FORMAT_DECIMALS = "%.2f"
private const val MAX_ALTERNATIVE_CANDIDATES = 3
private const val MAX_ALTERNATIVE_NEIGHBORS = 2
private const val MIN_PINNED_CANDIDATE_SCORE = 0.55
private const val MIN_PANTRY_NEIGHBOR_SIMILARITY = 0.55

internal enum class IngredientSuggestionScope {
	UNMATCHED,
	TOKENS,
	UNPINNED,
	ALL,
}

internal data class SampleIngredientContext(
	val recipeTitle: String,
	val rawText: String,
)

internal data class IngredientSuggestionRow(
	val lookupName: String,
	val status: String,
	val pantryItem: String,
	val fdcSource: String,
	val fdcId: String,
	val fdcDescription: String,
	val matchSource: String,
	val lineCount: Int,
	val confidence: String,
	val currentPantryItem: String,
	val currentFdcSource: String,
	val currentFdcId: String,
	val currentFdcDescription: String,
	val currentMatchSource: String,
	val sampleRecipeTitle: String,
	val sampleRawText: String,
	val alternativeCandidates: String,
	val rationale: String,
)

private object SuggestionColumnIndex {

	const val LOOKUP_NAME = 0
	const val STATUS = 1
	const val PANTRY_ITEM = 2
	const val FDC_SOURCE = 3
	const val FDC_ID = 4
	const val FDC_DESCRIPTION = 5
	const val MATCH_SOURCE = 6
	const val LINE_COUNT = 7
	const val CONFIDENCE = 8
	const val CURRENT_PANTRY_ITEM = 9
	const val CURRENT_FDC_SOURCE = 10
	const val CURRENT_FDC_ID = 11
	const val CURRENT_FDC_DESCRIPTION = 12
	const val CURRENT_MATCH_SOURCE = 13
	const val SAMPLE_RECIPE_TITLE = 14
	const val SAMPLE_RAW_TEXT = 15
	const val ALTERNATIVE_CANDIDATES = 16
	const val RATIONALE = 17
}

internal class IngredientSuggestionTool(
	private val dataSource: DataSource,
	private val reranker: IngredientSuggestionReranker? = null,
	private val embedder: IngredientTextEmbedder? = (reranker as? IngredientTextEmbedder),
) {

	fun generateSuggestions(
		snapshot: IngredientSnapshotData = IngredientSnapshotExporter(dataSource).collect(),
		scope: IngredientSuggestionScope = IngredientSuggestionScope.UNMATCHED,
		queryFilter: String = "",
		limit: Int? = null,
		pinnedIndex: PinnedIngredientIndex = PinnedIngredientIndex(snapshot.names, embedder),
	): List<IngredientSuggestionRow> {
		val lookupIndex = NutritionLookupRepository(dataSource).loadIndex()
		val sampleContextByLookupName = loadSampleContextByLookupName()
		val targetNames = snapshot.names
			.filter { row -> matchesScope(row, scope) && matchesQuery(row.lookupName, queryFilter) }
			.let { rows -> if (limit != null && limit > 0) rows.take(limit) else rows }

		return targetNames.map { row ->
			buildSuggestionForRow(
				row = row,
				lookupIndex = lookupIndex,
				sampleContext = sampleContextByLookupName[row.lookupName],
				pinnedIndex = pinnedIndex,
			)
		}
	}

	private fun matchesScope(row: IngredientNameSnapshotRow, scope: IngredientSuggestionScope): Boolean =
		when (scope) {
			IngredientSuggestionScope.UNMATCHED ->
				row.status != IngredientSnapshotExporter.STATUS_PINNED && row.fdcId.isBlank()

			IngredientSuggestionScope.TOKENS ->
				row.status != IngredientSnapshotExporter.STATUS_PINNED &&
					(row.fdcId.isBlank() || row.matchSource == "tokens")

			IngredientSuggestionScope.UNPINNED ->
				row.status != IngredientSnapshotExporter.STATUS_PINNED

			IngredientSuggestionScope.ALL -> true
		}

	private fun matchesQuery(lookupName: String, queryFilter: String): Boolean {
		val trimmed = queryFilter.trim().lowercase(Locale.ROOT)
		return trimmed.isEmpty() || lookupName.lowercase(Locale.ROOT).contains(trimmed)
	}

	private fun buildSuggestionForRow(
		row: IngredientNameSnapshotRow,
		lookupIndex: NutritionLookupIndex,
		sampleContext: SampleIngredientContext?,
		pinnedIndex: PinnedIngredientIndex,
	): IngredientSuggestionRow {
		val pinnedNeighbors = pinnedIndex.findNearestNeighbors(row.lookupName)
			.filterNot { it.row.lookupName.equals(row.lookupName, ignoreCase = true) }
		val bestNeighbor = pinnedNeighbors.firstOrNull()
		val suggestedPantry = suggestPantryItem(row.lookupName, row.pantryItem, bestNeighbor)
		val candidates = rankCandidatesWithPinnedNeighbor(
			lookupName = row.lookupName,
			lookupIndex = lookupIndex,
			bestNeighbor = bestNeighbor,
		)
		val sampleTitle = sampleContext?.recipeTitle.orEmpty()
		val sampleRawText = sampleContext?.rawText.orEmpty()
		val semanticDecision = reranker?.rerank(
			IngredientSemanticRerankInput(
				lookupName = row.lookupName,
				sampleRecipeTitle = sampleTitle,
				sampleRawText = sampleRawText,
				currentPantryItem = row.pantryItem,
				suggestedPantryItem = suggestedPantry,
				foodCandidates = candidates,
			),
		)
		val topCandidate = candidates.firstOrNull()
		val resolvedSource = semanticDecision?.fdcSource ?: topCandidate?.fdcSource.orEmpty()
		val resolvedId = semanticDecision?.fdcId ?: topCandidate?.fdcId.orEmpty()
		val resolvedDesc = semanticDecision?.fdcDescription ?: topCandidate?.fdcDescription.orEmpty()
		val resolvedMethod = semanticDecision?.let { "embedding" } ?: topCandidate?.method.orEmpty()
		val resolvedConfidence = semanticDecision?.confidence
			?: topCandidate?.score?.let { String.format(Locale.ROOT, SCORE_FORMAT_DECIMALS, it) }.orEmpty()
		val resolvedRationale = semanticDecision?.rationale ?: topCandidate?.rationale.orEmpty()
		val runnerUps = formatRunnerUps(candidates, pinnedNeighbors, resolvedSource, resolvedId)

		return IngredientSuggestionRow(
			lookupName = row.lookupName,
			status = STATUS_SUGGESTED,
			pantryItem = semanticDecision?.pantryItem ?: suggestedPantry,
			fdcSource = resolvedSource,
			fdcId = resolvedId,
			fdcDescription = resolvedDesc,
			matchSource = resolvedMethod,
			lineCount = row.lineCount,
			confidence = resolvedConfidence,
			currentPantryItem = row.pantryItem,
			currentFdcSource = row.fdcSource,
			currentFdcId = row.fdcId,
			currentFdcDescription = row.fdcDescription,
			currentMatchSource = row.matchSource,
			sampleRecipeTitle = sampleTitle,
			sampleRawText = sampleRawText,
			alternativeCandidates = runnerUps,
			rationale = resolvedRationale,
		)
	}

	private fun rankCandidatesWithPinnedNeighbor(
		lookupName: String,
		lookupIndex: NutritionLookupIndex,
		bestNeighbor: PinnedNeighborMatch?,
	): List<SuggestedFoodCandidate> {
		val baseCandidates = IngredientCandidateScorer.rankFoodCandidates(lookupName, lookupIndex)
		if (bestNeighbor == null || bestNeighbor.row.fdcId.isBlank() ||
			bestNeighbor.similarity < MIN_PINNED_CANDIDATE_SCORE
		) {
			return baseCandidates
		}
		val pinnedCandidate = SuggestedFoodCandidate(
			fdcSource = bestNeighbor.row.fdcSource,
			fdcId = bestNeighbor.row.fdcId,
			fdcDescription = bestNeighbor.row.fdcDescription,
			method = bestNeighbor.method,
			score = bestNeighbor.similarity,
			rationale = bestNeighbor.rationale,
		)
		val combined = ArrayList<SuggestedFoodCandidate>(baseCandidates.size + 1)
		combined.add(pinnedCandidate)
		for (c in baseCandidates) {
			if (c.fdcSource != pinnedCandidate.fdcSource || c.fdcId != pinnedCandidate.fdcId) {
				combined.add(c)
			}
		}
		return combined.take(MAX_CANDIDATES_PER_NAME)
	}

	private fun formatRunnerUps(
		candidates: List<SuggestedFoodCandidate>,
		pinnedNeighbors: List<PinnedNeighborMatch>,
		resolvedSource: String,
		resolvedId: String,
	): String {
		val candidateRunnerUps = candidates
			.filterNot { it.fdcSource == resolvedSource && it.fdcId == resolvedId }
			.take(MAX_ALTERNATIVE_CANDIDATES)
			.map { "${it.fdcSource}:${it.fdcId} (${it.fdcDescription})" }
		val neighborRunnerUps = pinnedNeighbors
			.filterNot { it.row.fdcSource == resolvedSource && it.row.fdcId == resolvedId }
			.take(MAX_ALTERNATIVE_NEIGHBORS)
			.map { "pinned:${it.row.lookupName} (${it.row.fdcSource}:${it.row.fdcId})" }
		return (candidateRunnerUps + neighborRunnerUps).distinct().joinToString(" | ")
	}

	private fun suggestPantryItem(
		lookupName: String,
		currentPantryItem: String,
		bestNeighbor: PinnedNeighborMatch?,
	): String {
		if (currentPantryItem.isNotBlank()) {
			return currentPantryItem
		}
		val neighborPantry = bestNeighbor?.row?.pantryItem.orEmpty()
		return neighborPantry.takeIf {
			it.isNotBlank() && (bestNeighbor?.similarity ?: 0.0) >= MIN_PANTRY_NEIGHBOR_SIMILARITY
		} ?: resolvePantryFromVariants(lookupName)
	}

	private fun resolvePantryFromVariants(lookupName: String): String =
		IngredientCandidateScorer.expandQueryVariants(lookupName).firstNotNullOfOrNull { variant ->
			PantryItemResolver.resolve(variant).takeIf(String::isNotBlank)
		}.orEmpty()

	private fun loadSampleContextByLookupName(): Map<String, SampleIngredientContext> =
		dataSource.connection.use { connection ->
			connection.prepareStatement(
				"""
				SELECT
					r.title,
					i.ingredient,
					im.parsed_name
				FROM recipes r
				JOIN ingredient_groups ig ON ig.recipe_id = r.id
				JOIN ingredients i ON i.ingredient_group_id = ig.id
				LEFT JOIN ingredient_measurements im ON im.ingredient_id = i.id
				WHERE r.source_url IS NOT NULL
					AND TRIM(r.source_url) <> ''
					AND i.ingredient IS NOT NULL
				ORDER BY r.source_url ASC, ig.order_index ASC, i.order_index ASC
				""".trimIndent(),
			).use { statement ->
				statement.executeQuery().use(::extractSampleContextMap)
			}
		}

	private fun extractSampleContextMap(rs: java.sql.ResultSet): Map<String, SampleIngredientContext> {
		val map = linkedMapOf<String, SampleIngredientContext>()
		while (rs.next()) {
			val title = rs.getString("title")?.trim().orEmpty()
			val rawText = rs.getString("ingredient")?.trim().orEmpty()
			val storedParsed = rs.getString("parsed_name")?.trim().orEmpty()
			val lookupName = if (storedParsed.isNotBlank()) {
				NutritionNameNormalizer.forLookup(storedParsed)
			} else {
				val parsed = IngredientLineParser.parse(rawText)
				NutritionNameNormalizer.forLookup(parsed.parsedName)
			}
			if (lookupName.isNotBlank() && lookupName !in map) {
				map[lookupName] = SampleIngredientContext(
					recipeTitle = title,
					rawText = rawText,
				)
			}
		}
		return map
	}

	companion object {

		const val SUGGESTIONS_FILE_NAME = "suggestions.tsv"
		const val STATUS_SUGGESTED = "suggested"

		@Suppress("StringShouldBeRawString")
		private const val SUGGESTIONS_HEADER =
			"lookup_name\tstatus\tpantry_item\tfdc_source\tfdc_id\tfdc_description\tmatch_source\tline_count\t" +
				"confidence\tcurrent_pantry_item\tcurrent_fdc_source\tcurrent_fdc_id\tcurrent_fdc_description\t" +
				"current_match_source\tsample_recipe_title\tsample_raw_text\talternative_candidates\trationale"

		fun writeSuggestionsFile(outputDir: Path, rows: List<IngredientSuggestionRow>): Path {
			Files.createDirectories(outputDir)
			val file = outputDir.resolve(SUGGESTIONS_FILE_NAME)
			file.writeText(formatSuggestionsTsv(rows))
			return file
		}

		fun formatSuggestionsTsv(rows: List<IngredientSuggestionRow>): String = buildString {
			appendLine(SUGGESTIONS_HEADER)
			rows.sortedBy(IngredientSuggestionRow::lookupName).forEach { row ->
				append(escapeTsv(row.lookupName)).append('\t')
				append(escapeTsv(row.status)).append('\t')
				append(escapeTsv(row.pantryItem)).append('\t')
				append(escapeTsv(row.fdcSource)).append('\t')
				append(escapeTsv(row.fdcId)).append('\t')
				append(escapeTsv(row.fdcDescription)).append('\t')
				append(escapeTsv(row.matchSource)).append('\t')
				append(row.lineCount).append('\t')
				append(escapeTsv(row.confidence)).append('\t')
				append(escapeTsv(row.currentPantryItem)).append('\t')
				append(escapeTsv(row.currentFdcSource)).append('\t')
				append(escapeTsv(row.currentFdcId)).append('\t')
				append(escapeTsv(row.currentFdcDescription)).append('\t')
				append(escapeTsv(row.currentMatchSource)).append('\t')
				append(escapeTsv(row.sampleRecipeTitle)).append('\t')
				append(escapeTsv(row.sampleRawText)).append('\t')
				append(escapeTsv(row.alternativeCandidates)).append('\t')
				appendLine(escapeTsv(row.rationale))
			}
		}

		fun parseSuggestionsTsv(content: String): List<IngredientSuggestionRow> =
			content.lineSequence()
				.drop(1)
				.filter { it.isNotBlank() }
				.map { line ->
					val cols = line.split('\t')
					IngredientSuggestionRow(
						lookupName = cols.getOrElse(SuggestionColumnIndex.LOOKUP_NAME) { "" },
						status = cols.getOrElse(SuggestionColumnIndex.STATUS) { STATUS_SUGGESTED },
						pantryItem = cols.getOrElse(SuggestionColumnIndex.PANTRY_ITEM) { "" },
						fdcSource = cols.getOrElse(SuggestionColumnIndex.FDC_SOURCE) { "" },
						fdcId = cols.getOrElse(SuggestionColumnIndex.FDC_ID) { "" },
						fdcDescription = cols.getOrElse(SuggestionColumnIndex.FDC_DESCRIPTION) { "" },
						matchSource = cols.getOrElse(SuggestionColumnIndex.MATCH_SOURCE) { "" },
						lineCount = cols.getOrElse(SuggestionColumnIndex.LINE_COUNT) { "0" }.toIntOrNull() ?: 0,
						confidence = cols.getOrElse(SuggestionColumnIndex.CONFIDENCE) { "" },
						currentPantryItem = cols.getOrElse(SuggestionColumnIndex.CURRENT_PANTRY_ITEM) { "" },
						currentFdcSource = cols.getOrElse(SuggestionColumnIndex.CURRENT_FDC_SOURCE) { "" },
						currentFdcId = cols.getOrElse(SuggestionColumnIndex.CURRENT_FDC_ID) { "" },
						currentFdcDescription = cols.getOrElse(SuggestionColumnIndex.CURRENT_FDC_DESCRIPTION) { "" },
						currentMatchSource = cols.getOrElse(SuggestionColumnIndex.CURRENT_MATCH_SOURCE) { "" },
						sampleRecipeTitle = cols.getOrElse(SuggestionColumnIndex.SAMPLE_RECIPE_TITLE) { "" },
						sampleRawText = cols.getOrElse(SuggestionColumnIndex.SAMPLE_RAW_TEXT) { "" },
						alternativeCandidates = cols.getOrElse(SuggestionColumnIndex.ALTERNATIVE_CANDIDATES) { "" },
						rationale = cols.getOrElse(SuggestionColumnIndex.RATIONALE) { "" },
					)
				}
				.toList()

		fun acceptPinnedSuggestions(outputDir: Path): Int {
			val namesFile = outputDir.resolve(IngredientSnapshotExporter.NAMES_FILE_NAME)
			val suggestionsFile = outputDir.resolve(SUGGESTIONS_FILE_NAME)
			if (!namesFile.exists() || !suggestionsFile.exists()) {
				return 0
			}
			val existingNames = IngredientSnapshotExporter.parseNamesTsv(namesFile.readText())
				.associateBy(IngredientNameSnapshotRow::lookupName)
				.toMutableMap()
			val acceptedRows = parseSuggestionsTsv(suggestionsFile.readText())
				.filter { row -> row.status == IngredientSnapshotExporter.STATUS_PINNED && row.lookupName.isNotBlank() }
			acceptedRows.forEach { suggestion ->
				val existing = existingNames[suggestion.lookupName]
				existingNames[suggestion.lookupName] = IngredientNameSnapshotRow(
					lookupName = suggestion.lookupName,
					status = IngredientSnapshotExporter.STATUS_PINNED,
					pantryItem = suggestion.pantryItem,
					fdcSource = suggestion.fdcSource,
					fdcId = suggestion.fdcId,
					fdcDescription = suggestion.fdcDescription,
					matchSource = IngredientSnapshotExporter.STATUS_PINNED,
					lineCount = existing?.lineCount ?: suggestion.lineCount,
				)
			}
			if (acceptedRows.isNotEmpty()) {
				val sorted = existingNames.values.sortedBy(IngredientNameSnapshotRow::lookupName)
				namesFile.writeText(IngredientSnapshotExporter.formatNamesTsv(sorted))
			}
			return acceptedRows.size
		}

		private fun escapeTsv(value: String): String =
			value
				.replace('\t', ' ')
				.replace('\r', ' ')
				.replace('\n', ' ')
				.trim()
	}
}
