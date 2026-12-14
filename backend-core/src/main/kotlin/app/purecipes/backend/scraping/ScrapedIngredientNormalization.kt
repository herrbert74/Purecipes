package app.purecipes.backend.scraping

import kotlin.math.abs
import kotlin.math.floor

const val MAX_INGREDIENT_LENGTH = 255
const val FRACTION_MATCH_TOLERANCE = 0.02
const val WHOLE_NUMBER_ONE = 1
const val MAX_PUNCTUATION_BOUND_UNIT_LENGTH = 4

private val commonCookingFractionTexts = listOf(
	"1/2",
	"1/3",
	"2/3",
	"1/4",
	"3/4",
	"1/8",
	"3/8",
	"5/8",
	"7/8",
)

val leadingDecimalQuantityRegex = Regex("""^(\d+\.\d+)(\s+)(?<rest>.*)$""")

private const val INGREDIENT_QUANTITY_PATTERN = """(?:\d+(?:\.\d+)?|\d+\s+\d+/\d+|\d+/\d+)"""

private const val INGREDIENT_UNIT_TOKEN_PATTERN = """[A-Za-z][A-Za-z'-]*"""

private const val QUANTITY_UNIT_BOUNDARY_PATTERN = """(?=[\s,.;]|\z)"""

val ingredientQuantityWithUnitPattern =
	"""$INGREDIENT_QUANTITY_PATTERN$INGREDIENT_UNIT_TOKEN_PATTERN$QUANTITY_UNIT_BOUNDARY_PATTERN"""

val concatenatedIngredientSplitRegex = Regex(
	pattern = """(?<=[\p{L})])(?=$ingredientQuantityWithUnitPattern)|(?<=\))(?=\d)""",
	options = setOf(RegexOption.IGNORE_CASE),
)

val quantityWithoutSpaceBeforeUnitRegex = Regex(
	pattern =
		"""(?<![\p{L}\d.])(?<qty>$INGREDIENT_QUANTITY_PATTERN)""" +
			"""(?<unit>$INGREDIENT_UNIT_TOKEN_PATTERN)$QUANTITY_UNIT_BOUNDARY_PATTERN""",
	options = setOf(RegexOption.IGNORE_CASE),
)

private val retailerBrandPhraseRegex = Regex(
	pattern =
		"""(?:,?\s*)?\b(?:by\s+)?(?:sainsbury(?:['’]s|s)?|tesco(?:['’]s)?|waitrose|asda|aldi|lidl|""" +
			"""morrisons?|m\s*&\s*s|marks\s*(?:&\s*|and\s+)?spencer)(?![\p{L}])""",
	options = setOf(RegexOption.IGNORE_CASE),
)

private val soakedInClauseRegex = Regex(""",\s*(soaked in .*)$""", RegexOption.IGNORE_CASE)
private val citrusJuiceFromFruitRegex = Regex(
	""",?\s*from\s+(?:about\s+)?(?:[½¼⅓\d/]+|\d+|one|two|three)\s*""" +
		"""(?:large\s+|medium\s+|small\s+)?(?:lime|lemon|orange)s?\b""",
	RegexOption.IGNORE_CASE,
)
private val lowSodiumChickenBrothRegex = Regex(
	"""\b((?:store-bought\s+)?low-sodium\s+chicken)\b""" +
		"""(?!\s+(?:breast|thigh|wing|drumstick|leg|meat|cutlet|stock|broth))""",
	RegexOption.IGNORE_CASE,
)
private val mobDuplicatedChickenBreastRegex = Regex(
	"""^(\d+(?:\.\d+)?)\s+(?:breast|breasts)\s+(?:skinless\s+|boneless\s+)?chicken(?:\s+breasts?)?\b(.*)$""",
	RegexOption.IGNORE_CASE,
)
private val mobDuplicatedChickenThighRegex = Regex(
	"""^(\d+(?:\.\d+)?)\s+(?:thigh|thighs)\s+(?:skinless\s+|boneless\s+)?chicken(?:\s+thighs?)?\b(.*)$""",
	RegexOption.IGNORE_CASE,
)
private val informalPalmMeasurementSuffixRegex = Regex(
	pattern = """[,;]?\s*(?:\b(?:half\s+a|\d+/\d+|\d+|a\s+(?:couple\s+of\s+)?)\s*palm\s*ful(?:l)?s?""" +
		"""|\bpalm\s*ful(?:l)?s?)\s*$""",
	options = setOf(RegexOption.IGNORE_CASE),
)
private val glaceScrapingArtifactRegex = Regex("""\bglac(?:\s*é|\b)""", RegexOption.IGNORE_CASE)
private val ttbspTypoRegex = Regex("""\bttbsp\b""", RegexOption.IGNORE_CASE)

fun formatQuantityAsFraction(value: Double): String? {
	val whole = floor(value).toInt()
	val remainder = value - whole

	return when {
		remainder < FRACTION_MATCH_TOLERANCE -> whole.toString()
		WHOLE_NUMBER_ONE - remainder < FRACTION_MATCH_TOLERANCE -> (whole + WHOLE_NUMBER_ONE).toString()
		else -> {
			val matchedFraction = commonCookingFractionTexts.firstOrNull { fractionText ->
				val parts = fractionText.split('/')
				val numerator = parts.first().toInt()
				val denominator = parts.last().toInt()
				abs(remainder - numerator.toDouble() / denominator) < FRACTION_MATCH_TOLERANCE
			}
			matchedFraction?.let { fraction ->
				if (whole > 0) {
					"$whole $fraction"
				} else {
					fraction
				}
			}
		}
	}
}

fun restoreFractionalQuantities(ingredient: String): String {
	val match = leadingDecimalQuantityRegex.find(ingredient)
	val value = match?.groupValues?.get(1)?.toDoubleOrNull()
	val formatted = value?.let(::formatQuantityAsFraction)
	return if (match != null && formatted != null) {
		formatted + match.groupValues[2] + match.groups["rest"]!!.value
	} else {
		ingredient
	}
}

fun allowsPunctuationAfterUnit(unit: String): Boolean =
	unit.first().isUpperCase() || unit.length <= MAX_PUNCTUATION_BOUND_UNIT_LENGTH

fun addSpaceBetweenQuantityAndUnit(ingredient: String): String =
	quantityWithoutSpaceBeforeUnitRegex.replace(ingredient) { match ->
		val qty = match.groups["qty"]!!.value
		val unit = match.groups["unit"]!!.value
		val boundaryChar = ingredient.getOrNull(match.range.last + 1)
		if (boundaryChar != null && boundaryChar in ",.;" && !allowsPunctuationAfterUnit(unit)) {
			return@replace match.value
		}
		"$qty $unit"
	}

fun stripRetailerBrands(ingredient: String): String {
	val stripped = retailerBrandPhraseRegex.replace(ingredient, " ")
	if (stripped == ingredient) {
		return ingredient
	}
	return stripped
		.replace(Regex("""\s*,\s*,"""), ",")
		.replace(Regex("""\s{2,}"""), " ")
		.replace(Regex("""\s+,"""), ",")
		.trim()
		.trimStart(',', ';', '.')
		.trimEnd(',', ';', '.')
		.replace(Regex("""\s{2,}"""), " ")
		.trim()
}

fun normalizeIngredientText(raw: String): String {
	val normalizedWhitespace = raw.trim().removePrefix("-").removePrefix("*").trim()
	if (normalizedWhitespace.isBlank()) {
		return raw
	}
	val withoutPalmMeasurement = informalPalmMeasurementSuffixRegex.replace(normalizedWhitespace, "").trim()
	val withParenthesizedSoak = soakedInClauseRegex.replace(withoutPalmMeasurement, " ($1)")
	val withoutCitrusFromFruit = citrusJuiceFromFruitRegex.replace(withParenthesizedSoak, "")
	val withChickenBroth = lowSodiumChickenBrothRegex.replace(withoutCitrusFromFruit, "$1 broth")
	val withChickenCut = mobDuplicatedChickenThighRegex.replace(
		mobDuplicatedChickenBreastRegex.replace(withChickenBroth, "$1 chicken breasts$2"),
		"$1 chicken thighs$2",
	)
	val withGlace = glaceScrapingArtifactRegex.replace(withChickenCut, "glacé")
	val withCorrectedUnits = ttbspTypoRegex.replace(withGlace, "tbsp")
	val transformed = stripRetailerBrands(
		restoreFractionalQuantities(addSpaceBetweenQuantityAndUnit(withCorrectedUnits)),
	)
	return if (transformed.length <= MAX_INGREDIENT_LENGTH) {
		transformed
	} else {
		transformed.take(MAX_INGREDIENT_LENGTH)
	}
}

fun splitConcatenatedIngredient(line: String): List<String> {
	val splitPositions = concatenatedIngredientSplitRegex
		.findAll(line)
		.map { it.range.first }
		.filter { it > 0 }
		.toList()
	if (splitPositions.isEmpty()) {
		return listOf(line)
	}

	val parts = mutableListOf<String>()
	var start = 0
	splitPositions.forEach { position ->
		val part = line.substring(start, position).trim()
		if (part.isNotBlank()) {
			parts += part
		}
		start = position
	}
	val lastPart = line.substring(start).trim()
	if (lastPart.isNotBlank()) {
		parts += lastPart
	}
	return parts.ifEmpty { listOf(line) }
}

fun splitIngredientLine(raw: String): List<String> {
	val normalized = raw.replace("\r\n", "\n").trim()
	if (normalized.isBlank()) {
		return emptyList()
	}

	val lineParts = normalized
		.split('\n')
		.map { line -> line.trim() }
		.filter { line -> line.isNotBlank() }
	return joinOrContinuedLines(lineParts).flatMap { trimmedLine ->
		val shouldSplitConcatenated =
			trimmedLine.length > MAX_INGREDIENT_LENGTH ||
				concatenatedIngredientSplitRegex.findAll(trimmedLine).any { it.range.first > 0 }
		if (shouldSplitConcatenated) {
			splitConcatenatedIngredient(trimmedLine)
		} else {
			listOf(trimmedLine)
		}
	}
}

internal fun joinOrContinuedLines(lines: List<String>): List<String> {
	if (lines.isEmpty()) {
		return emptyList()
	}
	val joined = mutableListOf<String>()
	var index = 0
	while (index < lines.size) {
		var line = lines[index]
		while (
			line.endsWith(" or", ignoreCase = true) &&
			index + 1 < lines.size
		) {
			index++
			line = "${line.trimEnd()} ${lines[index]}"
		}
		joined += line
		index++
	}
	return joined
}
