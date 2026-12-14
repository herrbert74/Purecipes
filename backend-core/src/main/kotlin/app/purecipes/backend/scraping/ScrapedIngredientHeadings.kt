package app.purecipes.backend.scraping

import java.util.Locale

val ingredientHeadingPrefixFilters = listOf(
	"for ",
	"pre-dough",
	"special equipment",
	"equipment list",
	"in the box",
	"from your cupboard",
	"shopping list",
	"serve with",
)

val ingredientHeadingExactFilters = setOf(
	"dough",
	"filling",
	"for",
	"garnish",
	"garnishes",
	"marinade",
	"salad",
	"sauce",
	"tag",
	"tags",
	"toppings",
)

val structuralHeadingExactFilters = setOf(
	"aromatic mix",
	"base",
	"batter",
	"bread spice",
	"cake mixture",
	"chocolate, almond and orange biscotti",
	"crumble",
	"crust",
	"custard",
	"enriched bread dough",
	"equipment",
	"equipment list",
	"final dough",
	"first dough",
	"frangipane",
	"frangipane filling",
	"hot water crust pastry",
	"inclusions",
	"lime filling",
	"lime fillng",
	"lye bath",
	"macaron paste",
	"main dough",
	"meringue",
	"oatmeal",
	"paste",
	"pastry",
	"pate",
	"pâté",
	"pizza dough",
	"poolish",
	"porridge",
	"rough puff pastry",
	"rum butter",
	"rye sourdough",
	"scald",
	"second dough",
	"shortcrust pastry",
	"slaw",
	"sourdough",
	"special equipment",
	"spice blend",
	"spice mix",
	"spice paste",
	"sponge cake",
	"stiff levain",
	"sweet pastry",
	"sweet shortcrust",
	"sweet shortcrust pastry",
	"sweet stiff levain",
	"swiss meringue",
	"to assemble",
	"to decorate",
	"to finish",
	"to serve",
	"tomato sauce",
	"topping",
	"toppings",
	"wash",
	"yeast",
)

private val headingLastWords = setOf(
	"additions",
	"alternative",
	"alternatives",
	"bath",
	"boiling",
	"boule",
	"buttercream",
	"conchas",
	"crumble",
	"crust",
	"custard",
	"ferment",
	"filling",
	"flavouring",
	"ingredients",
	"inclusions",
	"levain",
	"loaf",
	"meringue",
	"pastry",
	"percentages",
	"poolish",
	"porridge",
	"solution",
	"sourdough",
	"starter",
	"topping",
	"toppings",
	"wash",
)

private val doughHeadingLastWords = setOf(
	"batter",
	"dough",
)

private val doughHeadingFirstWords = setOf(
	"batter",
	"brioche",
	"dough",
	"donut",
	"final",
	"first",
	"main",
	"pasta",
	"second",
)

private const val MIN_ASTERISK_HEADING_WORDS = 2
private const val MIN_UPPERCASE_HEADING_WORDS = 2
private const val MAX_DOUGH_HEADING_WORDS = 3

private val excludedHeadingFirstWords = setOf(
	"all",
	"both",
	"cup",
	"cups",
	"dash",
	"each",
	"g",
	"half",
	"kg",
	"l",
	"lbs",
	"ml",
	"oz",
	"part",
	"pinch",
	"rest",
	"store",
	"store-bought",
	"tablespoon",
	"tablespoons",
	"tbsp",
	"tbsps",
	"teaspoon",
	"teaspoons",
	"tsp",
	"tsps",
)

private val percentLineRegex = Regex("""^(?:optional\s+|~\s*|approx(?:\.|\s+))?\d+(?:\.\d+)?\s*%""")

private val notePrefixes = listOf(
	"all of ",
	"all the ",
	"baker's percent",
	"baker’s percent",
	"bakers percent",
	"baker percent",
	"ingredient percentages",
	"see the notes",
	"see notes",
	"see below",
	"if possible",
	"the volume amounts",
	"volume measurements",
	"these recipes were",
	"(reduce",
	"~",
)

private val noteClauses = listOf(
	"approximations",
	"volumetric measures",
	"use a scale",
	"kitchen scale",
	"inherently inaccurate",
	"hours time",
	"hour time",
	"ascorbic acid",
	"vitamin c",
)

private val asteriskNoteOnlyPrefixes = listOf(
	"chestnut meal,",
	"chestnut flour and meal,",
	"dried fruit and candied peel alternative",
	"honey solution",
)

private val scaledDoughHeadingRegex = Regex(
	"""^(?:dough|batter|crust|pastry|filling|topping)\s+for\s+\d+\s+.*""",
	RegexOption.IGNORE_CASE,
)

private val parenthesizedRecipeFollowsRegex = Regex(
	"""\(\s*recipe\s+follows\s*\)""",
	RegexOption.IGNORE_CASE,
)

internal val trailingNoteRegex = Regex("""\s*[*†‡]\s*(?:see\s+notes?|see\s+below).*$""", RegexOption.IGNORE_CASE)

private fun isDoughStructuralHeading(
	firstWord: String,
	lastWord: String,
	wordCount: Int,
): Boolean =
	lastWord in doughHeadingLastWords &&
		firstWord in doughHeadingFirstWords &&
		wordCount <= MAX_DOUGH_HEADING_WORDS

private fun isStructuralHeading(
	original: String,
	lower: String,
	includeAsteriskNotes: Boolean = false,
): Boolean {
	val withoutParentheses = lower.replace(Regex("""\([^)]*\)"""), " ")
	val stripped = withoutParentheses.replace(Regex("""\*.*$"""), " ").trim()
	val words = stripped
		.split(Regex("""\s+"""))
		.map { word -> word.trim(',', ':', '.') }
		.filter { word -> word.isNotEmpty() }
	val firstWord = words.firstOrNull().orEmpty()
	val hasDigitOrFraction = stripped.any { it.isDigit() || it in "½⅓⅔¼¾⅛⅜⅝⅞" }
	if (words.isEmpty() || hasDigitOrFraction || firstWord in excludedHeadingFirstWords) {
		return false
	}
	val lastWord = words.last()
	val hasAsteriskNote = includeAsteriskNotes &&
		lower.contains('*') &&
		words.size >= MIN_ASTERISK_HEADING_WORDS
	val isUppercaseHeading = original == original.uppercase(Locale.ROOT) &&
		original.any(Char::isLetter) &&
		words.size >= MIN_UPPERCASE_HEADING_WORDS
	return hasAsteriskNote ||
		isUppercaseHeading ||
		lastWord in headingLastWords ||
		isDoughStructuralHeading(firstWord, lastWord, words.size)
}

fun isSharedSectionHeading(line: String): Boolean {
	val trimmed = line.trim()
	val lower = trimmed.lowercase(Locale.ROOT)
	val withoutParentheses = lower.replace(Regex("""\([^)]*\)"""), " ").trim()
	val isExplicitNote = isIgnorableInstructionOrNote(trimmed) ||
		asteriskNoteOnlyPrefixes.any { prefix -> lower.startsWith(prefix) }
	return !isExplicitNote && (
		lower.startsWith("dough for") ||
			lower.startsWith("pre-dough") ||
			lower in structuralHeadingExactFilters ||
			withoutParentheses in structuralHeadingExactFilters ||
			isStructuralHeading(trimmed, lower, includeAsteriskNotes = false)
		)
}

fun isSharedSectionHeadingOrNote(line: String): Boolean {
	val trimmed = line.trim()
	val lower = trimmed.lowercase(Locale.ROOT)
	val withoutParentheses = lower.replace(Regex("""\([^)]*\)"""), " ").trim()
	return isIgnorableInstructionOrNote(trimmed) ||
		asteriskNoteOnlyPrefixes.any { prefix -> lower.startsWith(prefix) } ||
		lower.startsWith("dough for") ||
		lower.startsWith("pre-dough") ||
		lower in structuralHeadingExactFilters ||
		withoutParentheses in structuralHeadingExactFilters ||
		isStructuralHeading(trimmed, lower, includeAsteriskNotes = true)
}

fun isIgnorableInstructionOrNote(raw: String): Boolean {
	val lower = raw.trim().lowercase(Locale.ROOT)
	return lower.startsWith("%") ||
		percentLineRegex.containsMatchIn(lower) ||
		notePrefixes.any { prefix -> lower.startsWith(prefix) } ||
		noteClauses.any { clause -> lower.contains(clause) }
}

fun isIngredientGroupHeading(raw: String): Boolean {
	val normalizedWhitespace = raw.trim().removePrefix("-").removePrefix("*").trim()
	if (normalizedWhitespace.isBlank() || isIgnorableInstructionOrNote(normalizedWhitespace)) {
		return false
	}

	val lower = normalizedWhitespace.lowercase(Locale.ROOT)
	val isOptionalHeading = lower == "optional" || lower == "optional:"
	val withoutParentheses = lower.replace(Regex("""\([^)]*\)"""), " ").trim()
	val isRecipeFollowsHeading = parenthesizedRecipeFollowsRegex.containsMatchIn(lower) &&
		!startsWithQuantity(withoutParentheses)

	return isOptionalHeading ||
		lower.endsWith(':') ||
		ingredientHeadingPrefixFilters.any { lower.startsWith(it) } ||
		ingredientHeadingExactFilters.contains(lower) ||
		withoutParentheses in structuralHeadingExactFilters ||
		scaledDoughHeadingRegex.matches(withoutParentheses) ||
		isStructuralHeading(normalizedWhitespace, lower) ||
		isRecipeFollowsHeading
}

fun normalizeIngredientGroupName(raw: String): String? {
	val withoutTrailingNote = trailingNoteRegex.replace(raw, "").trim()
	val normalizedWhitespace = withoutTrailingNote.removePrefix("-").removePrefix("*").trim()
	if (normalizedWhitespace.isBlank()) {
		return null
	}

	val withoutColon = normalizedWhitespace.removeSuffix(":").trim()
	val withoutPrefix = withoutColon
		.removePrefix("For the ")
		.removePrefix("for the ")
		.removePrefix("For ")
		.removePrefix("for ")
		.trim()

	return withoutPrefix.ifBlank { null }
}

fun isEquipmentGroupName(name: String?): Boolean {
	if (name.isNullOrBlank()) {
		return false
	}
	val lower = name.trim().lowercase(Locale.ROOT)
	return lower == "equipment" ||
		lower == "equipment list" ||
		lower == "special equipment" ||
		lower.startsWith("equipment ") ||
		lower.endsWith(" equipment")
}

fun isIgnorableGroupName(name: String?): Boolean {
	if (name.isNullOrBlank()) {
		return false
	}
	val lower = name.trim().lowercase(Locale.ROOT).removeSuffix(":")
	return isEquipmentGroupName(lower) || lower == "tag" || lower == "tags"
}
