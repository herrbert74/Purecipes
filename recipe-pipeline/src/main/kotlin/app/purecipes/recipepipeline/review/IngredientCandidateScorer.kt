package app.purecipes.recipepipeline.review

import app.purecipes.backend.feature.nutrition.FDC_BRANDED_SOURCE_NAME
import app.purecipes.backend.feature.nutrition.FdcFoodMatchingSupport
import app.purecipes.backend.feature.nutrition.NutritionFoodRecord
import app.purecipes.backend.feature.nutrition.NutritionLookupIndex
import app.purecipes.backend.feature.nutrition.NutritionNameNormalizer
import java.util.Locale

internal const val MAX_CANDIDATES_PER_NAME = 5
private const val SYNONYM_ALIAS_SCORE = 0.95
private const val SUFFIX_ALIAS_BASE_SCORE = 0.86
private const val SUFFIX_TOKEN_BONUS = 0.03
private const val PREFIX_ALIAS_BASE_SCORE = 0.80
private const val PREFIX_TOKEN_BONUS = 0.03
private const val MIN_LEXICAL_TRIGRAM_SCORE = 0.42
private const val TOKEN_OVERLAP_WEIGHT = 0.55
private const val HEAD_NOUN_WEIGHT = 0.20
private const val TRIGRAM_WEIGHT = 0.25
private const val BRANDED_SOURCE_PENALTY = 0.12
private const val PRIMARY_HEAD_MISMATCH_PENALTY = 0.35
private const val PREPARED_DISH_PENALTY = 0.30
private const val TRIGRAM_SIZE = 3
private const val MIN_SUFFIX_TOKEN_COUNT = 1
private const val MAX_SUFFIX_TOKEN_COUNT = 3
private const val MAX_PREFIX_TOKEN_COUNT = 2
private const val MIN_PLURAL_IES_ES_LENGTH = 4
private const val MIN_PLURAL_S_LENGTH = 3

internal object IngredientCandidateScorer {

	internal val tokenSynonyms = mapOf(
		"aubergine" to "eggplant",
		"aubergines" to "eggplant",
		"broth" to "soup",
		"bucatini" to "pasta",
		"bulkie" to "roll",
		"caster" to "granulated",
		"chile" to "chili",
		"chiles" to "chili",
		"chilies" to "chili",
		"chilli" to "chili",
		"chillies" to "chili",
		"conserve" to "jam",
		"coriander" to "cilantro",
		"courgette" to "zucchini",
		"courgettes" to "zucchini",
		"dpring" to "spring",
		"elbows" to "macaroni",
		"flanken" to "beef short ribs",
		"fries" to "french fries",
		"fusilli" to "pasta",
		"galangal" to "ginger",
		"rigatoni" to "pasta",
		"stock" to "broth",
		"yoghurt" to "yogurt",
	)

	private val queryModifierOnlyTokens = setOf(
		"all",
		"bone",
		"bone-in",
		"boiled",
		"bought",
		"canned",
		"cold",
		"divided",
		"dry",
		"dried",
		"extra",
		"fat",
		"free",
		"fresh",
		"frozen",
		"gluten",
		"hard",
		"hot",
		"kosher",
		"light",
		"low",
		"natural",
		"optional",
		"organic",
		"pure",
		"raw",
		"reduced",
		"refined",
		"regular",
		"semi",
		"sodium",
		"soft",
		"store",
		"store-bought",
		"storebought",
		"sweetened",
		"tinned",
		"total",
		"unrefined",
		"unsweetened",
		"virgin",
		"warm",
	)

	private val preparedDishMarkers = setOf(
		"applebee's",
		"casserole",
		"fast foods",
		"rellenos",
		"restaurant",
		"sandwich",
		"sandwiches",
	)

	private val phraseSynonyms = mapOf(
		"crema acida" to "sour cream",
		"crema acida found latin markets" to "sour cream",
		"deli rolls" to "dinner rolls",
		"spring onions" to "green onions",
		"dpring onions" to "green onions",
	)

	fun expandQueryVariants(lookupName: String): List<String> {
		val normalized = NutritionNameNormalizer.forLookup(lookupName)
		val tokens = NutritionNameNormalizer.tokens(normalized)
		if (tokens.isEmpty()) {
			return emptyList()
		}
		val synonymReplaced = phraseSynonyms[normalized] ?: tokens.joinToString(" ") { token ->
			tokenSynonyms[token] ?: token
		}
		val suffixes = (MAX_SUFFIX_TOKEN_COUNT downTo MIN_SUFFIX_TOKEN_COUNT)
			.filter { len -> len < tokens.size }
			.flatMap { len ->
				val rawSuffix = tokens.takeLast(len).joinToString(" ")
				val synSuffix = tokens.takeLast(len).joinToString(" ") { token -> tokenSynonyms[token] ?: token }
				listOf(rawSuffix, synSuffix)
			}
		val prefixes = (MAX_PREFIX_TOKEN_COUNT downTo MIN_SUFFIX_TOKEN_COUNT)
			.filter { len -> len < tokens.size }
			.flatMap { len ->
				val rawPrefix = tokens.take(len).joinToString(" ")
				val synPrefix = tokens.take(len).joinToString(" ") { token -> tokenSynonyms[token] ?: token }
				listOf(rawPrefix, synPrefix)
			}
		return (listOf(normalized, synonymReplaced) + suffixes + prefixes)
			.map(NutritionNameNormalizer::forLookup)
			.filter(String::isNotBlank)
			.distinct()
	}

	fun rankFoodCandidates(
		lookupName: String,
		lookupIndex: NutritionLookupIndex,
	): List<SuggestedFoodCandidate> {
		val normalized = NutritionNameNormalizer.forLookup(lookupName)
		val tokens = NutritionNameNormalizer.tokens(normalized)
		if (tokens.isEmpty() || isModifierOnlyQuery(tokens)) {
			return emptyList()
		}
		val candidateByFoodId = linkedMapOf<Int, SuggestedFoodCandidate>()

		collectSynonymAndSubphraseCandidates(normalized, tokens, lookupIndex, candidateByFoodId)
		collectLexicalTrigramCandidates(normalized, tokens, lookupIndex, candidateByFoodId)

		return candidateByFoodId.values
			.sortedWith(
				compareByDescending<SuggestedFoodCandidate> { it.score }
					.thenBy { FdcFoodMatchingSupport.sourcePriority(it.fdcSource) }
					.thenBy { it.fdcDescription.length },
			)
			.take(MAX_CANDIDATES_PER_NAME)
	}

	private fun collectSynonymAndSubphraseCandidates(
		normalized: String,
		tokens: List<String>,
		lookupIndex: NutritionLookupIndex,
		candidateByFoodId: MutableMap<Int, SuggestedFoodCandidate>,
	) {
		val synonymQuery = phraseSynonyms[normalized] ?: tokens.joinToString(" ") { token ->
			tokenSynonyms[token] ?: token
		}
		if (synonymQuery != normalized) {
			findDirectFood(synonymQuery, lookupIndex)?.let { food ->
				putCandidateIfBetter(
					candidateByFoodId = candidateByFoodId,
					food = food,
					method = "synonym_alias",
					score = SYNONYM_ALIAS_SCORE,
					rationale = "Matched normalized synonym '$synonymQuery'",
				)
			}
		}

		for (len in minOf(MAX_SUFFIX_TOKEN_COUNT, tokens.size - 1) downTo MIN_SUFFIX_TOKEN_COUNT) {
			val suffixVariants = listOf(
				tokens.takeLast(len).joinToString(" "),
				tokens.takeLast(len).joinToString(" ") { token -> tokenSynonyms[token] ?: token },
			).distinct()
			suffixVariants.forEach { suffix ->
				findDirectFood(suffix, lookupIndex)?.let { food ->
					putCandidateIfBetter(
						candidateByFoodId = candidateByFoodId,
						food = food,
						method = "suffix_alias",
						score = SUFFIX_ALIAS_BASE_SCORE + len * SUFFIX_TOKEN_BONUS,
						rationale = "Matched trailing head phrase '$suffix'",
					)
				}
			}
		}

		for (len in minOf(MAX_PREFIX_TOKEN_COUNT, tokens.size - 1) downTo MIN_SUFFIX_TOKEN_COUNT) {
			val prefixVariants = listOf(
				tokens.take(len).joinToString(" "),
				tokens.take(len).joinToString(" ") { token -> tokenSynonyms[token] ?: token },
			).distinct()
			prefixVariants.forEach { prefix ->
				findDirectFood(prefix, lookupIndex)?.let { food ->
					putCandidateIfBetter(
						candidateByFoodId = candidateByFoodId,
						food = food,
						method = "prefix_alias",
						score = PREFIX_ALIAS_BASE_SCORE + len * PREFIX_TOKEN_BONUS,
						rationale = "Matched leading food phrase '$prefix'",
					)
				}
			}
		}
	}

	private fun collectLexicalTrigramCandidates(
		normalized: String,
		tokens: List<String>,
		lookupIndex: NutritionLookupIndex,
		candidateByFoodId: MutableMap<Int, SuggestedFoodCandidate>,
	) {
		val expandedQueryTokens = tokens
			.flatMap { token -> listOfNotNull(token, tokenSynonyms[token], singularize(token)) }
			.toSet()
		val headNoun = tokens.last()
		val headVariants = setOfNotNull(headNoun, tokenSynonyms[headNoun], singularize(headNoun))
		val queryTrigrams = trigrams(normalized)

		lookupIndex.foodById.values.forEach { food ->
			val candidateTokens = NutritionNameNormalizer.tokens(food.normalizedName)
			val candidateTokenSet = candidateTokens
				.flatMap { token -> listOfNotNull(token, singularize(token)) }
				.toSet()
			val sharedCount = expandedQueryTokens.count { it in candidateTokenSet }
			if (sharedCount > 0) {
				val overlapRatio = sharedCount.toDouble() / tokens.size.coerceAtLeast(1).toDouble()
				val headMatch =
					if (candidateTokens.take(2).any { it in headVariants || singularize(it) in headVariants }) {
						1.0
					} else if (candidateTokenSet.any { it in headVariants }) {
						0.5
					} else {
						0.0
					}
				val trigramSim = trigramDiceSimilarity(queryTrigrams, trigrams(food.normalizedName))
				val brandedPenalty = if (food.sourceName == FDC_BRANDED_SOURCE_NAME) BRANDED_SOURCE_PENALTY else 0.0
				val primaryHeadMismatchPenalty = if (hasPrimaryHeadMismatch(food, expandedQueryTokens, tokens)) {
					PRIMARY_HEAD_MISMATCH_PENALTY
				} else {
					0.0
				}
				val preparedDishPenalty = if (isPreparedDishMismatch(food, expandedQueryTokens)) {
					PREPARED_DISH_PENALTY
				} else {
					0.0
				}
				val combinedScore = (
					overlapRatio * TOKEN_OVERLAP_WEIGHT +
						headMatch * HEAD_NOUN_WEIGHT +
						trigramSim * TRIGRAM_WEIGHT -
						brandedPenalty -
						primaryHeadMismatchPenalty -
						preparedDishPenalty
					).coerceIn(0.0, 0.90)
				if (combinedScore >= MIN_LEXICAL_TRIGRAM_SCORE) {
					putCandidateIfBetter(
						candidateByFoodId = candidateByFoodId,
						food = food,
						method = "lexical_trigram",
						score = combinedScore,
						rationale = "Token overlap ($sharedCount/${tokens.size}) + trigram similarity",
					)
				}
			}
		}
	}

	private fun isModifierOnlyQuery(tokens: List<String>): Boolean =
		tokens.all { it in queryModifierOnlyTokens }

	private fun hasPrimaryHeadMismatch(
		food: NutritionFoodRecord,
		expandedQueryTokens: Set<String>,
		tokens: List<String>,
	): Boolean {
		val primaryHead = food.displayName.substringBefore(',').trim().lowercase(Locale.ROOT)
		val primaryHeadTokens = NutritionNameNormalizer.tokens(primaryHead)
		if (primaryHeadTokens.isEmpty()) {
			return false
		}
		val matchesPrimaryHead = primaryHeadTokens.any { headToken ->
			headToken in expandedQueryTokens ||
				singularize(headToken) in expandedQueryTokens ||
				tokenSynonyms[headToken] in expandedQueryTokens
		} || tokens.any { queryToken ->
			queryToken in primaryHeadTokens ||
				singularize(queryToken) in primaryHeadTokens ||
				tokenSynonyms[queryToken] in primaryHeadTokens
		}
		return !matchesPrimaryHead
	}

	private fun isPreparedDishMismatch(
		food: NutritionFoodRecord,
		expandedQueryTokens: Set<String>,
	): Boolean {
		val foodTokens = NutritionNameNormalizer.tokens(food.normalizedName)
		val hasPreparedMarker = foodTokens.any { it in preparedDishMarkers }
		val queryHasPreparedMarker = expandedQueryTokens.any { it in preparedDishMarkers }
		return hasPreparedMarker && !queryHasPreparedMarker
	}

	private fun findDirectFood(
		query: String,
		lookupIndex: NutritionLookupIndex,
	): NutritionFoodRecord? {
		val normalized = NutritionNameNormalizer.normalize(query)
		val lookup = NutritionNameNormalizer.forLookup(query)
		val aliasId = lookupIndex.foodIdByNormalizedAlias[normalized]
			?: lookupIndex.foodIdByNormalizedAlias[lookup]
		val exactFood = lookupIndex.foodById.values
			.filter { it.normalizedName == normalized || it.normalizedName == lookup }
			.minByOrNull { FdcFoodMatchingSupport.sourcePriority(it.sourceName) }
		return aliasId?.let(lookupIndex::food) ?: exactFood
	}

	private fun putCandidateIfBetter(
		candidateByFoodId: MutableMap<Int, SuggestedFoodCandidate>,
		food: NutritionFoodRecord,
		method: String,
		score: Double,
		rationale: String,
	) {
		if (food.sourceName.isBlank() || food.sourceId.isBlank()) {
			return
		}
		val existing = candidateByFoodId[food.id]
		if (existing == null || score > existing.score) {
			candidateByFoodId[food.id] = SuggestedFoodCandidate(
				fdcSource = food.sourceName,
				fdcId = food.sourceId,
				fdcDescription = food.displayName,
				method = method,
				score = score,
				rationale = rationale,
			)
		}
	}

	private fun singularize(token: String): String? =
		when {
			token.endsWith("ies") && token.length > MIN_PLURAL_IES_ES_LENGTH ->
				token.removeSuffix("ies") + "y"

			token.endsWith("es") && token.length > MIN_PLURAL_IES_ES_LENGTH ->
				token.removeSuffix("es")

			token.endsWith("s") && !token.endsWith("ss") && token.length > MIN_PLURAL_S_LENGTH ->
				token.removeSuffix("s")

			else -> null
		}

	internal fun trigrams(text: String): Set<String> {
		val padded = "  ${text.trim().lowercase(Locale.ROOT)} "
		if (padded.length < TRIGRAM_SIZE) {
			return emptySet()
		}
		return (0..(padded.length - TRIGRAM_SIZE))
			.map { idx -> padded.substring(idx, idx + TRIGRAM_SIZE) }
			.toSet()
	}

	internal fun trigramDiceSimilarity(left: Set<String>, right: Set<String>): Double =
		if (left.isEmpty() || right.isEmpty()) {
			0.0
		} else {
			val intersection = left.count { it in right }
			(2.0 * intersection.toDouble()) / (left.size + right.size).toDouble()
		}
}
