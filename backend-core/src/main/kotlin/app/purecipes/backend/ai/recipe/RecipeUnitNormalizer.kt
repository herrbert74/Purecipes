package app.purecipes.backend.ai.recipe

object RecipeUnitNormalizer {

	private val unitReplacements: List<Pair<Regex, String>> = listOf(
		Regex("""(?i)\b(?:tablespoons?|tbsps?\.?)(?=\s|,|$|[)\]])""") to "tbsp",
		Regex("""(?i)\b(?:teaspoons?|tsps?\.?)(?=\s|,|$|[)\]])""") to "tsp",
		Regex("""(?i)\b(?:fluid\s+ounces?|fl\.?\s*oz\.?)(?=\s|,|$|[)\]])""") to "fl oz",
		Regex("""(?i)\b(?:ounces?|oz\.?)(?=\s|,|$|[)\]])""") to "oz",
		Regex("""(?i)\b(?:pounds?|lbs?\.?)(?=\s|,|$|[)\]])""") to "lb",
		Regex("""(?i)\b(?:kilograms?|kgs?\.?)(?=\s|,|$|[)\]])""") to "kg",
		Regex("""(?i)\b(?:grams?|g\.?)(?=\s|,|$|[)\]])""") to "g",
		Regex("""(?i)\b(?:millilit(?:er|re)s?|mls?\.?)(?=\s|,|$|[)\]])""") to "ml",
		Regex("""(?i)(?<=\d|\s)(?:lit(?:er|re)s?)(?=\s|,|$|[)\]])""") to "l",
	)

	private val compactMetricPattern = Regex("""(\d)(g|kg|ml|oz|lb|tbsp|tsp)\b""", RegexOption.IGNORE_CASE)
	private val hyphenatedUnitPattern = Regex("""(\d+)-(g|kg|ml|oz|lb|tbsp|tsp)\b""", RegexOption.IGNORE_CASE)

	fun normalize(text: String): String {
		var result = text
		unitReplacements.forEach { (pattern, replacement) ->
			result = result.replace(pattern, replacement)
		}
		result = result.replace(hyphenatedUnitPattern) { match ->
			"${match.groupValues[1]} ${match.groupValues[2].lowercase()}"
		}
		result = result.replace(compactMetricPattern) { match ->
			"${match.groupValues[1]} ${match.groupValues[2].lowercase()}"
		}
		return result.replace(Regex("""\s{2,}"""), " ").trim()
	}
}
