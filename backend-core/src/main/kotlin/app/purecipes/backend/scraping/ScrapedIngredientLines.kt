package app.purecipes.backend.scraping

import java.util.Locale

const val SCRAPED_INGREDIENT_RULES_CHECKSUM = "contextual-headings-v30"

data class ScrapedLineOverride(
	val kind: String = "",
	val groupName: String = "",
)

data class ProcessedScrapedIngredient(
	val text: String,
	val requirement: String = "REQUIRED",
	val alternativeGroupKey: Int? = null,
)

private val optionalPrefixRegex = Regex(
	pattern = """^optional[:\s,-]+(.+)$""",
	options = setOf(RegexOption.IGNORE_CASE),
)
private val prepLabelPrefixRegex = Regex(
	pattern = """^(?:egg wash|glaze|wash):\s*""",
	options = setOf(RegexOption.IGNORE_CASE),
)
private val optionalParentheticalRegex = Regex(
	pattern = """\(\s*optional\s*\)""",
	options = setOf(RegexOption.IGNORE_CASE),
)
private val toGarnishOrServeSuffixRegex = Regex(
	pattern = """[,;]?\s*\(?\s*(to garnish|to serve|for garnish|for serving)\s*\)?\s*$""",
	options = setOf(RegexOption.IGNORE_CASE),
)
private val plusExtraToServeSuffixRegex = Regex(
	pattern = """\bplus extra\b.*\bto serve\s*$""",
	options = setOf(RegexOption.IGNORE_CASE),
)

val ingredientToolKeywords = listOf(
	"baking sheet",
	"blender",
	"board",
	"bowl",
	"cutter",
	"colander",
	"food processor",
	"grill pan",
	"instant pot",
	"kitchen paper",
	"knife",
	"mandoline",
	"microplane",
	"pan",
	"pastry bag",
	"pot",
	"pressure cooker",
	"saucepan",
	"sheet",
	"skewer",
	"slotted spoon",
	"spoon",
	"toothpick",
	"whisk",
)

val standaloneEquipmentKeywords = listOf(
	"biscuit cutter",
	"cookie cutter",
	"flan ring",
	"paper straw",
	"paper straws",
	"pastry cutter",
	"pudding ring",
	"pudding rings",
	"skewer",
	"skewers",
	"tart ring",
	"toothpick",
	"toothpicks",
)

internal val inlineParentheticalRegex = Regex(
	pattern = """\([^)]*\)""",
)

fun parseIngredientRequirement(raw: String): ProcessedScrapedIngredient {
	var text = raw.trim().removePrefix("-").removePrefix("*").trim()
	var requirement = "REQUIRED"

	optionalPrefixRegex.matchEntire(text)?.let { match ->
		val stripped = match.groupValues[1].trim()
		if (stripped.isNotBlank()) {
			text = prepLabelPrefixRegex.replace(stripped, "").trim()
			requirement = "OPTIONAL"
		}
	}

	text = prepLabelPrefixRegex.replace(text, "").trim()

	if (requirement == "REQUIRED" && optionalParentheticalRegex.containsMatchIn(text)) {
		text = optionalParentheticalRegex.replace(text, "").trim().trimEnd(',', ';')
		requirement = "OPTIONAL"
	}

	if (
		requirement == "REQUIRED" &&
		(
			toGarnishOrServeSuffixRegex.containsMatchIn(text) ||
				plusExtraToServeSuffixRegex.containsMatchIn(text)
			)
	) {
		requirement = "OPTIONAL"
	}

	return ProcessedScrapedIngredient(text = text, requirement = requirement)
}

fun sanitizeIngredientLine(raw: String): ProcessedScrapedIngredient? {
	val withoutTrailingNote = trailingNoteRegex.replace(raw, "").trim()
	val normalizedWhitespace = withoutTrailingNote.removePrefix("-").removePrefix("*").removeSuffix("*").trim()
	if (normalizedWhitespace.isBlank() || isIgnorableInstructionOrNote(normalizedWhitespace)) {
		return null
	}

	val lower = normalizedWhitespace.lowercase(Locale.ROOT)
	val hasDigit = lower.any(Char::isDigit)
	val isHeadingLike =
		isIngredientGroupHeading(raw) ||
			ingredientHeadingExactFilters.contains(lower) ||
			structuralHeadingExactFilters.contains(lower) ||
			lower.contains("recipe follows")
	val isStandaloneEquipment = standaloneEquipmentKeywords.any { keyword ->
		lower.contains(keyword) && !lower.contains("strawb")
	}
	val isEquipmentLike = isStandaloneEquipment ||
		(
			(!hasDigit || lower.contains("set of")) &&
				ingredientToolKeywords.any { keyword -> lower.contains(keyword) }
			)

	return if (isHeadingLike || isEquipmentLike) {
		null
	} else {
		val normalizedText = normalizeIngredientText(normalizedWhitespace)
		parseIngredientRequirement(normalizedText)
	}
}

internal fun startsWithQuantity(text: String): Boolean {
	val first = text.firstOrNull() ?: return false
	return first.isDigit() || first in "½⅓⅔¼¾⅛⅜⅝⅞"
}

fun appendSanitizedIngredientLines(
	currentItems: MutableList<ProcessedScrapedIngredient>,
	rawItem: String,
	storedRequirement: String = "REQUIRED",
) {
	splitIngredientLine(rawItem).forEach { line ->
		sanitizeIngredientLine(line)?.let { sanitizedItem ->
			val effectiveSanitized = if (storedRequirement == "OPTIONAL" && sanitizedItem.requirement == "REQUIRED") {
				sanitizedItem.copy(requirement = "OPTIONAL")
			} else {
				sanitizedItem
			}
			currentItems.add(effectiveSanitized)
		}
	}
}

fun processScrapedIngredientGroups(
	groupName: String?,
	rawItems: List<String>,
): List<Pair<String?, List<ProcessedScrapedIngredient>>> =
	processStoredScrapedIngredientGroups(
		groupName = groupName,
		storedItems = rawItems.map { rawItem -> ProcessedScrapedIngredient(text = rawItem) },
	)
