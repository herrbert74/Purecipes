package app.purecipes.backend.ai.recipe

import app.purecipes.backend.feature.nutrition.IngredientLineParser
import java.net.URI

object RecipeGenerationValidator {

	private const val MIN_TOKEN_LENGTH = 3
	private const val IES_SUFFIX_LENGTH = 3
	private const val NGRAM_SIZE = 6
	private const val OVERLAP_WARNING_THRESHOLD = 0.25
	private const val MIN_OVERLAP_NGRAMS = 3
	private const val POULTRY_SAFE_C = 74
	private const val POULTRY_SAFE_F = 165
	private const val GROUND_MEAT_SAFE_C = 71
	private const val GROUND_MEAT_SAFE_F = 160
	private const val PORK_SAFE_C = 63
	private const val PORK_SAFE_F = 145
	private const val SEAFOOD_SAFE_C = 63
	private const val SEAFOOD_SAFE_F = 145
	private const val OVEN_TEMP_THRESHOLD_C = 120
	private const val OVEN_TEMP_THRESHOLD_F = 250

	private val genericIngredientStopWords = setOf(
		"and", "for", "with", "into", "from", "the", "fresh", "dried", "ground", "chopped",
		"diced", "sliced", "minced", "grated", "peeled", "halved", "quartered", "finely",
		"roughly", "thinly", "thickly", "large", "medium", "small", "extra", "virgin",
		"unsalted", "salted", "organic", "raw", "cooked", "whole", "plain", "all", "purpose",
		"serving", "serve", "taste", "optional", "plus", "more", "divided", "room", "temperature",
		"cold", "warm", "hot", "boiling", "melted", "softened", "beaten", "whisked", "drained",
		"rinsed", "trimmed", "seeded", "cored", "crushed", "cubed", "shredded", "torn", "packed",
	)

	private val pantryImplicitIngredients = setOf(
		"water",
		"ice",
		"salt",
		"sea salt",
		"kosher salt",
		"table salt",
		"pepper",
		"black pepper",
		"ground black pepper",
		"freshly ground black pepper",
	)

	private val blockedBrandsAndChefs = listOf(
		"allrecipes",
		"america's test kitchen",
		"bbc food",
		"bbc good food",
		"bon appetit",
		"bon appétit",
		"breadtopia",
		"budget bytes",
		"delish",
		"epicurious",
		"food network",
		"gordon ramsay",
		"great british recipes",
		"ina garten",
		"jamie oliver",
		"kenji",
		"love and lemons",
		"martha stewart",
		"mary berry",
		"minimalist baker",
		"mob kitchen",
		"natasha's baking",
		"new york times",
		"nigella",
		"nyt cooking",
		"ottolenghi",
		"paul hollywood",
		"serious eats",
		"simply recipes",
		"smitten kitchen",
	)

	private val poultryKeywords = listOf("chicken", "turkey", "duck", "goose", "quail", "hen", "poultry")
	private val groundMeatKeywords = listOf(
		"ground beef", "ground pork", "ground lamb", "ground turkey", "ground chicken",
		"minced beef", "minced pork", "minced lamb", "beef mince", "pork mince", "lamb mince",
		"sausage meat",
	)
	private val porkKeywords =
		listOf("pork", "pork chop", "pork loin", "pork tenderloin", "pork shoulder", "pork belly")
	private val seafoodKeywords = listOf(
		"salmon", "cod", "tuna", "shrimp", "prawn", "prawns", "halibut", "sea bass",
		"haddock", "trout", "scallop", "scallops", "mussel", "mussels", "clam", "clams",
		"tilapia", "mackerel", "snapper", "fish fillet", "fish fillets", "white fish",
	)
	private val rawDishExemptions = listOf("ceviche", "tartare", "sashimi", "sushi", "carpaccio", "gravlax", "poke")

	private val tempCelsiusPattern = Regex("""\b(\d{2,3})\s*°?\s*c\b""", RegexOption.IGNORE_CASE)
	private val tempFahrenheitPattern = Regex("""\b(\d{2,3})\s*°?\s*f\b""", RegexOption.IGNORE_CASE)

	fun validate(
		draft: RecipeDraftRecord,
		generated: StandardizedRecipeContent,
	): List<RecipeValidationWarning> {
		val effectiveGroups = generated.ingredientGroups.ifEmpty { draft.ingredientGroups }
		return buildList {
			addAll(checkIngredientStandardization(draft.ingredientGroups, generated.ingredientGroups))
			addAll(checkIngredientCoverage(effectiveGroups, generated.steps))
			addAll(checkFoodSafety(effectiveGroups, generated))
			addAll(checkPublisherAndCelebrityNames(draft, generated))
			addAll(checkRawTextOverlap(draft, generated))
		}
	}

	private fun checkIngredientStandardization(
		rawGroups: List<DraftIngredientGroup>,
		generatedGroups: List<DraftIngredientGroup>,
	): List<RecipeValidationWarning> {
		if (generatedGroups.isEmpty()) {
			return emptyList()
		}
		val rawCount = rawGroups.sumOf { group -> group.ingredients.count { it.text.isNotBlank() } }
		val generatedCount = generatedGroups.sumOf { group -> group.ingredients.count { it.text.isNotBlank() } }
		return if (rawCount > 0 && generatedCount != rawCount) {
			listOf(
				RecipeValidationWarning(
					category = RecipeValidationCategory.INGREDIENT_MISMATCH,
					severity = RecipeValidationSeverity.ERROR,
					message = "Standardized ingredient count ($generatedCount) differs from raw count ($rawCount)",
				),
			)
		} else {
			emptyList()
		}
	}

	private fun checkIngredientCoverage(
		groups: List<DraftIngredientGroup>,
		steps: List<String>,
	): List<RecipeValidationWarning> {
		val normalizedSteps = normalizeText(steps.joinToString(" "))
		val stepTokens = tokenize(normalizedSteps).toSet()
		val warnings = mutableListOf<RecipeValidationWarning>()

		val allItems = groups.flatMap { it.ingredients }
		val groupedAlternatives = allItems
			.filter { it.alternativeGroupKey != null }
			.groupBy { it.alternativeGroupKey!! }

		val standaloneItems = allItems.filter { it.alternativeGroupKey == null }
		standaloneItems.forEach { item ->
			if (!isIngredientReferenced(item.text, normalizedSteps, stepTokens)) {
				val isOptional = item.requirement.equals("OPTIONAL", ignoreCase = true)
				val severity = if (isOptional) RecipeValidationSeverity.WARNING else RecipeValidationSeverity.ERROR
				warnings += RecipeValidationWarning(
					category = RecipeValidationCategory.MISSING_INGREDIENT,
					severity = severity,
					message = "Ingredient not referenced in generated steps: '${item.text}'",
				)
			}
		}

		groupedAlternatives.forEach { (_, alternatives) ->
			val anyReferenced = alternatives.any { item ->
				isIngredientReferenced(item.text, normalizedSteps, stepTokens)
			}
			if (!anyReferenced) {
				val joined = alternatives.joinToString(" / ") { it.text }
				warnings += RecipeValidationWarning(
					category = RecipeValidationCategory.MISSING_INGREDIENT,
					severity = RecipeValidationSeverity.WARNING,
					message = "None of the alternative ingredients referenced in steps: $joined",
				)
			}
		}

		return warnings
	}

	private fun isIngredientReferenced(
		rawIngredientLine: String,
		normalizedSteps: String,
		stepTokens: Set<String>,
	): Boolean {
		val parsedName = IngredientLineParser.parse(rawIngredientLine).parsedName
			.takeIf(String::isNotBlank)
			?: rawIngredientLine
		val normalizedName = normalizeText(parsedName)
		val significantTokens = tokenize(normalizedName)
			.filter { token -> token.length >= MIN_TOKEN_LENGTH && token !in genericIngredientStopWords }

		return when {
			normalizedName.isBlank() -> true
			normalizedName in pantryImplicitIngredients && normalizedSteps.contains("season") -> true
			normalizedSteps.contains(normalizedName) -> true
			significantTokens.isEmpty() -> true
			else -> significantTokens.any { token -> tokenMatchesSteps(token, stepTokens) }
		}
	}

	private fun tokenMatchesSteps(token: String, stepTokens: Set<String>): Boolean {
		val singular = toSingular(token)
		return token in stepTokens ||
			singular in stepTokens ||
			"${singular}s" in stepTokens ||
			"${singular}es" in stepTokens
	}

	private fun toSingular(token: String): String = when {
		token.endsWith("ies") && token.length > MIN_TOKEN_LENGTH + 1 -> token.dropLast(IES_SUFFIX_LENGTH) + "y"
		token.endsWith("es") && token.length > MIN_TOKEN_LENGTH + 1 -> token.dropLast(2)
		token.endsWith("s") && !token.endsWith("ss") && token.length > MIN_TOKEN_LENGTH -> token.dropLast(1)
		else -> token
	}

	private fun checkFoodSafety(
		groups: List<DraftIngredientGroup>,
		generated: StandardizedRecipeContent,
	): List<RecipeValidationWarning> {
		val warnings = mutableListOf<RecipeValidationWarning>()
		val allIngredientsText = normalizeText(
			groups.flatMap { it.ingredients }.joinToString(" ") { it.text },
		)
		val titleAndDesc = normalizeText("${generated.title} ${generated.description}")
		val stepsText = generated.steps.joinToString(" ")
		val normalizedSteps = normalizeText(stepsText)

		val internalTempsC = tempCelsiusPattern.findAll(stepsText)
			.mapNotNull { it.groupValues[1].toIntOrNull() }
			.filter { it < OVEN_TEMP_THRESHOLD_C }
			.toList()
		val internalTempsF = tempFahrenheitPattern.findAll(stepsText)
			.mapNotNull { it.groupValues[1].toIntOrNull() }
			.filter { it < OVEN_TEMP_THRESHOLD_F }
			.toList()

		if (containsAnyKeyword(allIngredientsText, poultryKeywords)) {
			checkProteinSafety(
				proteinLabel = "Poultry",
				minSafeC = POULTRY_SAFE_C,
				minSafeF = POULTRY_SAFE_F,
				internalTempsC = internalTempsC,
				internalTempsF = internalTempsF,
				normalizedSteps = normalizedSteps,
				safeCueWords = listOf("165", "74", "75", "juices run clear", "no longer pink", "cooked through"),
				warnings = warnings,
			)
		}

		if (containsAnyKeyword(allIngredientsText, groundMeatKeywords)) {
			checkProteinSafety(
				proteinLabel = "Ground meat",
				minSafeC = GROUND_MEAT_SAFE_C,
				minSafeF = GROUND_MEAT_SAFE_F,
				internalTempsC = internalTempsC,
				internalTempsF = internalTempsF,
				normalizedSteps = normalizedSteps,
				safeCueWords = listOf("160", "71", "no longer pink", "browned", "cooked through"),
				warnings = warnings,
			)
		} else if (containsAnyKeyword(allIngredientsText, porkKeywords)) {
			checkProteinSafety(
				proteinLabel = "Pork",
				minSafeC = PORK_SAFE_C,
				minSafeF = PORK_SAFE_F,
				internalTempsC = internalTempsC,
				internalTempsF = internalTempsF,
				normalizedSteps = normalizedSteps,
				safeCueWords = listOf("145", "63", "cooked through", "tender", "juices run clear"),
				warnings = warnings,
			)
		}

		val isRawDish = containsAnyKeyword(titleAndDesc, rawDishExemptions)
		if (!isRawDish && containsAnyKeyword(allIngredientsText, seafoodKeywords)) {
			checkProteinSafety(
				proteinLabel = "Seafood",
				minSafeC = SEAFOOD_SAFE_C,
				minSafeF = SEAFOOD_SAFE_F,
				internalTempsC = internalTempsC,
				internalTempsF = internalTempsF,
				normalizedSteps = normalizedSteps,
				safeCueWords = listOf(
					"145",
					"63",
					"opaque",
					"flakes",
					"pink and curled",
					"shells open",
					"cooked through"
				),
				warnings = warnings,
			)
		}

		return warnings
	}

	private fun checkProteinSafety(
		proteinLabel: String,
		minSafeC: Int,
		minSafeF: Int,
		internalTempsC: List<Int>,
		internalTempsF: List<Int>,
		normalizedSteps: String,
		safeCueWords: List<String>,
		warnings: MutableList<RecipeValidationWarning>,
	) {
		val unsafeC = internalTempsC.firstOrNull { it < minSafeC }
		val unsafeF = internalTempsF.firstOrNull { it < minSafeF }
		when {
			unsafeC != null -> warnings += RecipeValidationWarning(
				category = RecipeValidationCategory.FOOD_SAFETY,
				severity = RecipeValidationSeverity.ERROR,
				message = "$proteinLabel internal temperature $unsafeC°C is below " +
					"safe minimum ($minSafeC°C / $minSafeF°F)",
			)

			unsafeF != null -> warnings += RecipeValidationWarning(
				category = RecipeValidationCategory.FOOD_SAFETY,
				severity = RecipeValidationSeverity.ERROR,
				message = "$proteinLabel internal temperature $unsafeF°F is below " +
					"safe minimum ($minSafeC°C / $minSafeF°F)",
			)

			safeCueWords.none { cue -> normalizedSteps.contains(cue) } -> warnings += RecipeValidationWarning(
				category = RecipeValidationCategory.FOOD_SAFETY,
				severity = RecipeValidationSeverity.WARNING,
				message = "$proteinLabel detected without explicit safe internal temperature " +
					"($minSafeC°C / $minSafeF°F) or doneness cue",
			)
		}
	}

	private fun checkPublisherAndCelebrityNames(
		draft: RecipeDraftRecord,
		generated: StandardizedRecipeContent,
	): List<RecipeValidationWarning> {
		val generatedIngredientsText = generated.ingredientGroups
			.flatMap { it.ingredients }
			.joinToString(" ") { it.text }
		val combinedGenerated = normalizeText(
			listOf(
				generated.title,
				generated.description,
				generatedIngredientsText,
				generated.steps.joinToString(" "),
			).joinToString(" "),
		)
		val warnings = mutableListOf<RecipeValidationWarning>()

		blockedBrandsAndChefs.forEach { term ->
			val normalizedTerm = normalizeText(term)
			if (normalizedTerm.isNotBlank() && containsPhrase(combinedGenerated, normalizedTerm)) {
				warnings += RecipeValidationWarning(
					category = RecipeValidationCategory.PUBLISHER_OR_CELEBRITY,
					severity = RecipeValidationSeverity.ERROR,
					message = "Residual publisher or celebrity reference detected: '$term'",
				)
			}
		}

		extractSourceHostBrand(draft.sourceUrl)?.let { hostBrand ->
			if (hostBrand.length >= MIN_TOKEN_LENGTH + 1 &&
				blockedBrandsAndChefs.none { normalizeText(it).replace(" ", "") == hostBrand } &&
				containsPhrase(combinedGenerated, hostBrand)
			) {
				warnings += RecipeValidationWarning(
					category = RecipeValidationCategory.PUBLISHER_OR_CELEBRITY,
					severity = RecipeValidationSeverity.WARNING,
					message = "Source domain name '$hostBrand' appears in generated content",
				)
			}
		}

		return warnings
	}

	private fun checkRawTextOverlap(
		draft: RecipeDraftRecord,
		generated: StandardizedRecipeContent,
	): List<RecipeValidationWarning> {
		val rawSource = listOfNotNull(
			draft.rawDescription,
			draft.rawInstructions,
			draft.rawInstructionSteps.takeIf { it.isNotEmpty() }?.joinToString(" "),
		).joinToString(" ")
		val generatedText = listOf(
			generated.description,
			generated.steps.joinToString(" "),
		).joinToString(" ")
		val rawNgrams = if (rawSource.isBlank()) {
			emptySet()
		} else {
			buildNgrams(tokenize(normalizeText(rawSource)))
		}
		val generatedNgrams = if (rawNgrams.isEmpty()) {
			emptySet()
		} else {
			buildNgrams(tokenize(normalizeText(generatedText)))
		}
		val overlappingCount = generatedNgrams.count { it in rawNgrams }
		val overlapRatio = if (generatedNgrams.isEmpty()) {
			0.0
		} else {
			overlappingCount.toDouble() / generatedNgrams.size.toDouble()
		}
		return if (overlappingCount >= MIN_OVERLAP_NGRAMS && overlapRatio >= OVERLAP_WARNING_THRESHOLD) {
			val percent = (overlapRatio * 100).toInt()
			listOf(
				RecipeValidationWarning(
					category = RecipeValidationCategory.RAW_TEXT_OVERLAP,
					severity = RecipeValidationSeverity.WARNING,
					message = "High phrasing overlap with raw scraped text ($percent% of $NGRAM_SIZE-grams matched)",
				),
			)
		} else {
			emptyList()
		}
	}

	private fun extractSourceHostBrand(sourceUrl: String?): String? =
		sourceUrl
			?.takeIf(String::isNotBlank)
			?.let { url -> runCatching { URI.create(url).host }.getOrNull() }
			?.lowercase()
			?.removePrefix("www.")
			?.substringBefore('.')
			?.takeIf(String::isNotBlank)

	private fun buildNgrams(tokens: List<String>): Set<String> {
		if (tokens.size < NGRAM_SIZE) return emptySet()
		return (0..tokens.size - NGRAM_SIZE)
			.map { index -> tokens.subList(index, index + NGRAM_SIZE).joinToString(" ") }
			.toSet()
	}

	private fun containsAnyKeyword(normalizedText: String, keywords: List<String>): Boolean =
		keywords.any { keyword -> containsPhrase(normalizedText, normalizeText(keyword)) }

	private fun containsPhrase(normalizedText: String, normalizedPhrase: String): Boolean {
		if (normalizedPhrase.isBlank()) return false
		val pattern = Regex("""\b${Regex.escape(normalizedPhrase)}\b""")
		return pattern.containsMatchIn(normalizedText)
	}

	private fun normalizeText(input: String): String =
		input.lowercase()
			.replace(Regex("""[^a-z0-9°\s]"""), " ")
			.replace(Regex("""\s+"""), " ")
			.trim()

	private fun tokenize(normalized: String): List<String> =
		normalized.split(' ').filter(String::isNotBlank)
}
