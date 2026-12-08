package app.purecipes.backend.feature.nutrition

import app.purecipes.backend.feature.search.IngredientVocabulary
import java.math.BigDecimal
import java.math.RoundingMode

data class RecipeNutritionCalculationResult(
	val totals: CalculatedNutritionTotals?,
	val ingredientResults: List<IngredientNutritionCalculationResult>,
)

data class IngredientNutritionCalculationResult(
	val ingredientId: Int,
	val parsed: ParsedIngredientLine,
	val foodMatch: NutritionFoodMatch?,
	val grams: BigDecimal?,
	val gramsSource: String? = null,
	val countsTowardTotals: Boolean = true,
)

class RecipeNutritionCalculator(
	private val lookupIndex: NutritionLookupIndex,
	private val lineOverrides: Map<IngredientLineOverrideKey, IngredientLineOverride> = emptyMap(),
	private val parsedLines: Map<String, List<CachedParsedIngredientLine>> = emptyMap(),
) {

	fun calculate(ingredients: List<RecipeIngredientRow>): RecipeNutritionCalculationResult {
		val ingredientResults = ingredients.map(::calculateIngredient)
		val countsTowardTotalsByIndex = resolveCountsTowardTotals(ingredients, ingredientResults)
		val flaggedResults = ingredientResults.mapIndexed { index, result ->
			result.copy(countsTowardTotals = countsTowardTotalsByIndex[index])
		}

		val countableResults = flaggedResults.filterIndexed { index, result ->
			val ingredient = ingredients[index]
			val overrideKind = lineOverrideFor(ingredient)?.kind.orEmpty()
			val cachedKind = ParsedIngredientLinesLoader
				.resolveSingleLine(ingredient.rawText, parsedLines)
				?.kind
				.orEmpty()
			val isCountableLine = when {
				overrideKind in setOf("heading", "note", "equipment") -> false
				overrideKind == "ingredient" -> true
				cachedKind in setOf("heading", "note", "equipment") -> false
				else -> !IngredientVocabulary.isIgnorableIngredientLine(result.parsed.rawText)
			}
			result.countsTowardTotals &&
				isCountableLine &&
				NutritionNameNormalizer.hasMeaningfulFoodName(result.parsed.parsedName)
		}
		if (countableResults.isEmpty()) {
			return RecipeNutritionCalculationResult(totals = null, ingredientResults = flaggedResults)
		}

		var calories = BigDecimal.ZERO
		var protein: BigDecimal? = null
		var carbohydrates: BigDecimal? = null
		var fat: BigDecimal? = null
		var fiber: BigDecimal? = null
		var sugar: BigDecimal? = null
		var sodium: BigDecimal? = null
		var matchedCount = 0

		countableResults.forEach { result ->
			val food = result.foodMatch?.foodId?.let(lookupIndex::food) ?: return@forEach
			val grams = result.grams ?: return@forEach
			matchedCount++
			val factor = grams.divide(GRAMS_PER_100, NUTRIENT_SCALE, RoundingMode.HALF_UP)
			val nutrients = food.nutrients
			calories = calories.add(nutrients.calories.multiply(factor))
			protein = addNullable(protein, nutrients.protein, factor)
			carbohydrates = addNullable(carbohydrates, nutrients.carbohydrates, factor)
			fat = addNullable(fat, nutrients.fat, factor)
			fiber = addNullable(fiber, nutrients.fiber, factor)
			sugar = addNullable(sugar, nutrients.sugar, factor)
			sodium = addNullable(sodium, nutrients.sodium, factor)
		}

		val totalCount = countableResults.size
		val allMeasurableMatched = countableResults.all { result ->
			result.parsed.isMeasurable && result.foodMatch != null && result.grams != null
		}
		val totals = CalculatedNutritionTotals(
			calories = calories.setScale(NUTRIENT_SCALE, RoundingMode.HALF_UP),
			protein = protein?.setScale(NUTRIENT_SCALE, RoundingMode.HALF_UP),
			carbohydrates = carbohydrates?.setScale(NUTRIENT_SCALE, RoundingMode.HALF_UP),
			fat = fat?.setScale(NUTRIENT_SCALE, RoundingMode.HALF_UP),
			fiber = fiber?.setScale(NUTRIENT_SCALE, RoundingMode.HALF_UP),
			sugar = sugar?.setScale(NUTRIENT_SCALE, RoundingMode.HALF_UP),
			sodium = sodium?.setScale(NUTRIENT_SCALE, RoundingMode.HALF_UP),
			matchedIngredientCount = matchedCount,
			totalIngredientCount = totalCount,
			isComplete = matchedCount == totalCount && totalCount > 0 && allMeasurableMatched,
		)

		return RecipeNutritionCalculationResult(
			totals = totals,
			ingredientResults = flaggedResults,
		)
	}

	private fun lineOverrideFor(ingredient: RecipeIngredientRow): IngredientLineOverride? =
		if (ingredient.sourceUrl.isBlank()) {
			null
		} else {
			lineOverrides[IngredientLineOverrideKey(ingredient.sourceUrl, ingredient.rawText.trim())]
		}

	private fun applyLineOverride(
		parsed: ParsedIngredientLine,
		override: IngredientLineOverride?,
	): ParsedIngredientLine =
		when {
			override == null -> parsed
			override.kind in setOf("heading", "note", "equipment") -> parsed.copy(
				quantity = null,
				unit = null,
				parsedName = "",
				isMeasurable = false,
			)

			else -> {
				val resolvedQty = override.quantity.toBigDecimalOrNull() ?: parsed.quantity
				val resolvedUnit = override.unit.ifBlank { parsed.unit.orEmpty() }.ifBlank { null }
				val resolvedName = override.lookupName
					.takeIf(String::isNotBlank)
					?.let(NutritionNameNormalizer::forLookup)
					?: parsed.parsedName
				val isMeasurable = parsed.isMeasurable ||
					override.kind == "ingredient" ||
					override.quantity.isNotBlank() ||
					override.unit.isNotBlank() ||
					override.lookupName.isNotBlank()
				parsed.copy(
					quantity = resolvedQty,
					unit = resolvedUnit,
					parsedName = resolvedName,
					isMeasurable = isMeasurable,
				)
			}
		}

	private fun resolveBaseParsedLine(rawText: String): ParsedIngredientLine {
		val cached = ParsedIngredientLinesLoader.resolveSingleLine(rawText, parsedLines)
		val normalizedName = cached?.lookupName?.let(NutritionNameNormalizer::forLookup).orEmpty()
		return when {
			cached == null -> IngredientLineParser.parse(rawText)
			cached.kind in setOf("heading", "note", "equipment") -> ParsedIngredientLine(
				rawText = rawText,
				quantity = null,
				unit = null,
				parsedName = "",
				isMeasurable = false,
			)

			normalizedName.isBlank() -> IngredientLineParser.parse(rawText)
			else -> {
				val legacy = IngredientLineParser.parse(rawText)
				val quantity = legacy.quantity ?: cached.quantity.toBigDecimalOrNull()
				val unit = legacy.unit ?: cached.unit.ifBlank { null }
				ParsedIngredientLine(
					rawText = rawText,
					quantity = quantity,
					unit = unit,
					parsedName = normalizedName,
					isMeasurable = legacy.isMeasurable || (quantity != null && unit != null),
				)
			}
		}
	}

	private fun calculateIngredient(ingredient: RecipeIngredientRow): IngredientNutritionCalculationResult {
		val parsed = applyLineOverride(
			parsed = resolveBaseParsedLine(ingredient.rawText),
			override = lineOverrideFor(ingredient),
		)
		if (!parsed.isMeasurable) {
			return IngredientNutritionCalculationResult(
				ingredientId = ingredient.ingredientId,
				parsed = parsed,
				foodMatch = null,
				grams = null,
			)
		}

		val foodMatch = lookupIndex.findFood(parsed.parsedName)
		val quantity = parsed.quantity
		val unit = parsed.unit
		return if (foodMatch == null || quantity == null || unit == null) {
			IngredientNutritionCalculationResult(
				ingredientId = ingredient.ingredientId,
				parsed = parsed,
				foodMatch = foodMatch,
				grams = null,
			)
		} else {
			val resolved = IngredientGramWeightResolver.resolveGrams(
				quantity = quantity,
				unit = unit,
				foodMeasures = lookupIndex.measuresForFood(foodMatch.foodId),
			)
			IngredientNutritionCalculationResult(
				ingredientId = ingredient.ingredientId,
				parsed = parsed,
				foodMatch = foodMatch,
				grams = resolved?.grams,
				gramsSource = resolved?.source,
			)
		}
	}

	private fun resolveCountsTowardTotals(
		ingredients: List<RecipeIngredientRow>,
		results: List<IngredientNutritionCalculationResult>,
	): List<Boolean> {
		val chosenAlternativeIngredientId = linkedMapOf<Int, Int>()
		ingredients.zip(results).forEach { (ingredient, result) ->
			if (ingredient.requirement != "ALTERNATIVE") {
				return@forEach
			}
			val groupKey = ingredient.alternativeGroupKey ?: return@forEach
			val existingId = chosenAlternativeIngredientId[groupKey]
			val candidateMatched = result.foodMatch != null && result.grams != null
			when {
				existingId == null -> chosenAlternativeIngredientId[groupKey] = ingredient.ingredientId
				candidateMatched -> {
					val existingIndex = ingredients.indexOfFirst { row ->
						row.ingredientId == existingId
					}
					val existingMatched = existingIndex >= 0 &&
						results[existingIndex].foodMatch != null &&
						results[existingIndex].grams != null
					if (!existingMatched) {
						chosenAlternativeIngredientId[groupKey] = ingredient.ingredientId
					}
				}
			}
		}

		return ingredients.map { ingredient ->
			when (ingredient.requirement) {
				"OPTIONAL" -> false
				"ALTERNATIVE" -> {
					val groupKey = ingredient.alternativeGroupKey
						?: return@map true
					chosenAlternativeIngredientId[groupKey] == ingredient.ingredientId
				}

				else -> true
			}
		}
	}

	private fun addNullable(
		current: BigDecimal?,
		value: BigDecimal?,
		factor: BigDecimal,
	): BigDecimal? {
		if (value == null) {
			return current
		}
		val contribution = value.multiply(factor)
		return current?.add(contribution) ?: contribution
	}

	private companion object {

		val GRAMS_PER_100 = BigDecimal("100")
		const val NUTRIENT_SCALE = 2
	}
}
