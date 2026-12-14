package app.purecipes.recipepipeline.scrape

import app.purecipes.backend.scraping.ProcessedScrapedIngredient
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonPrimitive
import java.util.Locale

fun parseNumber(value: String?): Double? {
	if (value.isNullOrBlank()) return null
	val match = Regex("""-?\d+(?:\.\d+)?""").find(value)
	return match?.value?.toDoubleOrNull()
}

private val scrapedNutrientKeyAliases = mapOf(
	"calories" to listOf("calories", "energy", "calorie"),
	"protein" to listOf("protein", "proteinContent"),
	"carbohydrates" to listOf("carbohydrates", "carbs", "carbohydrateContent"),
	"fat" to listOf("fat", "fatContent"),
	"fiber" to listOf("fiber", "fiberContent"),
	"sugar" to listOf("sugar", "sugarContent"),
	"sodium" to listOf("sodium", "sodiumContent"),
)

fun parseNutrientJsonValue(element: JsonElement): String? =
	when (element) {
		is JsonPrimitive -> when {
			element.isString -> element.content.trim().takeIf { it.isNotBlank() }
			else -> element.content.toDoubleOrNull()?.toString()
		}

		else -> null
	}

fun normalizeScrapedNutrients(raw: Map<String, String?>): Map<String, String?> {
	val rawByLowerKey = raw.mapKeys { (key, _) -> key.lowercase(Locale.ROOT) }
	return scrapedNutrientKeyAliases.mapNotNull { (canonical, aliases) ->
		val value = aliases.firstNotNullOfOrNull { alias ->
			raw[alias]?.takeIf { it.isNotBlank() }
				?: rawByLowerKey[alias.lowercase(Locale.ROOT)]?.takeIf { it.isNotBlank() }
		}
		value?.let { canonical to it }
	}.toMap()
}

internal data class ScrapedCategoryColumns(
	val mealType: String?,
	val difficulty: String?,
	val cookingMethod: String?,
	val dietaryPreferences: List<String>,
	val tags: List<String>,
	val unmatchedLabels: List<String>,
)

private fun splitCategoryLabels(category: String?): List<String> = category
	.orEmpty()
	.split(',', ';', '|', '/', '>')
	.asSequence()
	.map(String::trim)
	.filter(String::isNotBlank)
	.distinctBy(String::lowercase)
	.toList()

private fun normalizeCategoryLabel(label: String): String = label.lowercase()
	.replace("&", " and ")
	.replace(Regex("""[^a-z0-9+ -]"""), " ")
	.replace(Regex("""\s+"""), " ")
	.trim()

private fun matchesKeywords(token: String, keywords: List<String>): Boolean =
	keywords.any { keyword -> token.contains(keyword) }

private fun firstMappedValue(
	tokens: List<String>,
	mapping: List<Pair<String, List<String>>>,
): String? {
	for ((value, keywords) in mapping) {
		if (tokens.any { token -> matchesKeywords(token, keywords) }) {
			return value
		}
	}
	return null
}

private fun allMappedValues(
	tokens: List<String>,
	mapping: List<Pair<String, List<String>>>,
): List<String> {
	val results = mutableListOf<String>()
	for ((value, keywords) in mapping) {
		if (tokens.any { token -> matchesKeywords(token, keywords) }) {
			results += value
		}
	}
	return results.distinct()
}

internal fun mapCategoryToColumns(category: String?): ScrapedCategoryColumns {
	val rawLabels = splitCategoryLabels(category)
	val tokens = rawLabels.map(::normalizeCategoryLabel)

	val mealTypeMapping = listOf(
		"BREAKFAST" to listOf("breakfast"),
		"BRUNCH" to listOf("brunch"),
		"LUNCH" to listOf("lunch"),
		"DINNER" to listOf("dinner", "main course", "main"),
		"SNACK" to listOf("snack"),
		"DESSERT" to listOf("dessert", "sweet", "pudding", "baking", "cake"),
		"APPETIZER" to listOf("appetizer", "starter", "small plate"),
		"DRINK" to listOf("drink", "cocktail", "smoothie", "juice", "beverage"),
		"SIDE_DISH" to listOf("side", "side dish"),
	)
	val difficultyMapping = listOf(
		"EASY" to listOf("easy", "simple", "quick", "beginner", "beginner friendly"),
		"MEDIUM" to listOf("medium", "intermediate"),
		"HARD" to listOf("hard", "advanced", "challenging", "expert"),
	)
	val cookingMethodMapping = listOf(
		"AIR_FRY" to listOf("air fry", "air fryer"),
		"STIR_FRY" to listOf("stir fry", "stir-fry", "wok"),
		"SLOW_COOK" to listOf("slow cook", "slow cooker", "crockpot"),
		"PRESSURE_COOK" to listOf("pressure cook", "pressure cooker", "instant pot"),
		"MICROWAVE" to listOf("microwave"),
		"SMOKE" to listOf("smoke", "smoked"),
		"ROAST" to listOf("roast", "roasted"),
		"BAKE" to listOf("bake", "baked", "traybake", "tray bake"),
		"GRILL" to listOf("grill", "grilled", "bbq", "barbecue", "barbeque"),
		"FRY" to listOf("fry", "fried", "deep fried", "pan fried"),
		"STEAM" to listOf("steam", "steamed"),
		"BOIL" to listOf("boil", "boiled", "simmered"),
		"RAW" to listOf("raw", "no cook", "no-cook"),
	)
	val dietaryPreferenceMapping = listOf(
		"VEGAN" to listOf("vegan", "plant based", "plant-based"),
		"VEGETARIAN" to listOf("vegetarian", "veggie", "meat free", "meat-free", "meatless"),
		"PESCATARIAN" to listOf("pescatarian"),
		"GLUTEN_FREE" to listOf("gluten free", "gluten-free", "glutenfree"),
		"DAIRY_FREE" to listOf("dairy free", "dairy-free", "lactose free", "lactose-free"),
		"NUT_FREE" to listOf("nut free", "nut-free", "peanut free", "peanut-free", "no nuts"),
		"EGG_FREE" to listOf("egg free", "egg-free", "eggless"),
		"SHELLFISH_FREE" to listOf("shellfish free", "shellfish-free"),
		"ALLIUM_FREE" to listOf("allium free", "allium-free"),
		"HALAL" to listOf("halal"),
		"KOSHER" to listOf("kosher"),
		"LOW_FODMAP" to listOf("low fodmap", "low-fodmap"),
		"PALEO" to listOf("paleo"),
		"KETO" to listOf("keto", "ketogenic"),
	)
	val tagMapping = listOf(
		"COMFORT" to listOf("comfort", "comfort food"),
		"HEALTHY" to listOf("healthy", "lighter"),
		"SPEEDY" to listOf("speedy"),
		"DINNER_PARTY" to listOf("dinner party", "entertaining"),
		"SEASONAL" to listOf("spring", "summer", "autumn", "fall", "winter"),
		"FAKEAWAY" to listOf("fakeaway", "takeaway fakeout"),
		"FAMILY" to listOf("family", "kid friendly", "kids", "family favourites"),
		"BUDGET" to listOf("budget", "cheap", "affordable"),
		"BATCH_COOK" to listOf("batch cook", "batch cooking", "freezer friendly"),
		"MEAL_PREP" to listOf("meal prep", "make ahead", "make-ahead"),
		"ONE_POT" to listOf("one pot", "one-pot", "one pan", "one-pan"),
		"PICNIC" to listOf("picnic", "packed lunch", "lunchbox"),
		"PARTY" to listOf("party food", "party", "celebration"),
	)

	val mealType = firstMappedValue(tokens, mealTypeMapping)
	val difficulty = firstMappedValue(tokens, difficultyMapping)
	val cookingMethod = firstMappedValue(tokens, cookingMethodMapping)
	val dietaryPreferences = allMappedValues(tokens, dietaryPreferenceMapping)
	val tagKeywordGroups = tagMapping.map { (_, keywords) -> keywords }
	val tags = rawLabels.filter { label ->
		val token = normalizeCategoryLabel(label)
		tagKeywordGroups.any { keywords -> matchesKeywords(token, keywords) }
	}
	val allKeywordGroups = (
		mealTypeMapping +
			difficultyMapping +
			cookingMethodMapping +
			dietaryPreferenceMapping +
			tagMapping
		)
		.map { (_, keywords) -> keywords }
	val unmatchedLabels = rawLabels.filterNot { label ->
		val token = normalizeCategoryLabel(label)
		allKeywordGroups.any { keywords -> matchesKeywords(token, keywords) }
	}

	return ScrapedCategoryColumns(
		mealType = mealType,
		difficulty = difficulty,
		cookingMethod = cookingMethod,
		dietaryPreferences = dietaryPreferences,
		tags = tags,
		unmatchedLabels = unmatchedLabels,
	)
}

fun detectMeasurementSystem(ingredientGroups: List<Pair<String?, List<ProcessedScrapedIngredient>>>): String? {
	var imperialHits = 0
	var metricHits = 0
	ingredientGroups.asSequence()
		.flatMap { (_, ingredients) -> ingredients.asSequence() }
		.forEach { ingredient ->
			val normalized = ingredient.text.lowercase()
			if (imperialUnitRegex.containsMatchIn(normalized)) {
				imperialHits += 1
			}
			if (metricUnitRegex.containsMatchIn(normalized)) {
				metricHits += 1
			}
		}
	return when {
		imperialHits == 0 && metricHits == 0 -> null
		imperialHits > 0 && metricHits > 0 -> "MIXED"
		imperialHits > 0 -> "IMPERIAL"
		else -> "METRIC"
	}
}
