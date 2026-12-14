package app.purecipes.backend.scraping

import java.util.Locale

data class RecipeHeadingContext(
	val recipeTitle: String = "",
	val recipeInstructions: String = "",
	val lineOverridesByRawText: Map<String, ScrapedLineOverride> = emptyMap(),
)

private data class GroupHeadingEvalInput(
	val rawItem: String,
	val itemIndex: Int,
	val items: List<ProcessedScrapedIngredient>,
	val groupName: String?,
	val hasOtherNamedGroups: Boolean,
	val context: RecipeHeadingContext,
)

private const val MAX_CONTEXTUAL_HEADING_WORDS = 4
private const val MIN_FOLLOWING_QUANTIFIED_LINES = 2
private const val FOLLOWING_QUANTIFIED_WINDOW = 4

private val compositeHeadingExactNames = setOf(
	"aioli",
	"batter",
	"brine",
	"broth",
	"buttercream",
	"chimichurri",
	"chutney",
	"compote",
	"crumble",
	"crust",
	"curd",
	"curry paste",
	"custard",
	"dip",
	"dough",
	"dressing",
	"filling",
	"frosting",
	"ganache",
	"glaze",
	"gravy",
	"hummus",
	"icing",
	"jam",
	"jelly",
	"levain",
	"marinade",
	"mayo",
	"mayonnaise",
	"meringue",
	"mousse",
	"paste",
	"pastry",
	"pesto",
	"pickles",
	"poolish",
	"puree",
	"purée",
	"ragu",
	"ragù",
	"relish",
	"remoulade",
	"rémoulade",
	"roux",
	"rub",
	"salad",
	"salsa",
	"sauce",
	"scald",
	"slaw",
	"starter",
	"stock",
	"streusel",
	"syrup",
	"topping",
	"toppings",
	"vinaigrette",
)

private val compositeHeadingLastWords = setOf(
	"aioli",
	"batter",
	"brine",
	"broth",
	"butter",
	"buttercream",
	"chimichurri",
	"chutney",
	"compote",
	"cream",
	"crumble",
	"crust",
	"curd",
	"custard",
	"dip",
	"dough",
	"dressing",
	"filling",
	"frosting",
	"ganache",
	"glaze",
	"gravy",
	"hummus",
	"icing",
	"levain",
	"marinade",
	"mayo",
	"mayonnaise",
	"meringue",
	"mixture",
	"mousse",
	"paste",
	"pastry",
	"pesto",
	"pickle",
	"pickles",
	"poolish",
	"puree",
	"purée",
	"ragu",
	"ragù",
	"relish",
	"remoulade",
	"rémoulade",
	"roux",
	"rub",
	"salad",
	"salsa",
	"sauce",
	"scald",
	"slaw",
	"spice",
	"spices",
	"starter",
	"stock",
	"streusel",
	"syrup",
	"topping",
	"toppings",
	"vinaigrette",
)

private val nonContextualHeadingFirstWords = setOf(
	"a",
	"an",
	"avocado",
	"baking",
	"boiling",
	"bunch",
	"can",
	"canola",
	"chopped",
	"clove",
	"coarsely",
	"coconut",
	"cold",
	"cooked",
	"cooking",
	"cracked",
	"crumbled",
	"cubed",
	"dash",
	"diced",
	"drizzle",
	"drop",
	"extra",
	"few",
	"filtered",
	"fine",
	"finely",
	"flaky",
	"fresh",
	"freshly",
	"glug",
	"good",
	"grated",
	"ground",
	"groundnut",
	"half",
	"handful",
	"hot",
	"ice",
	"iced",
	"jar",
	"juice",
	"knob",
	"kosher",
	"ladle",
	"large",
	"little",
	"maldon",
	"medium",
	"melted",
	"minced",
	"neutral",
	"nonstick",
	"olive",
	"one",
	"optional",
	"pack",
	"peanut",
	"peel",
	"piece",
	"pinch",
	"prepared",
	"pretzel",
	"quality",
	"quarter",
	"rapeseed",
	"regular",
	"reserved",
	"runny",
	"salted",
	"sea",
	"seasoned",
	"seasoning",
	"sesame",
	"several",
	"shot",
	"shredded",
	"slice",
	"sliced",
	"small",
	"smoked",
	"softened",
	"some",
	"splash",
	"sprig",
	"sprinkle",
	"squeeze",
	"sunflower",
	"thinly",
	"three",
	"thumb",
	"tons",
	"two",
	"unsalted",
	"unsweetened",
	"vegetable",
	"very",
	"warm",
	"zest",
)

private val nonContextualBareIngredientNames = setOf(
	"basil",
	"black pepper",
	"butter",
	"chives",
	"cilantro",
	"coriander",
	"cream",
	"crema",
	"crostini",
	"flour",
	"ice",
	"ketchup",
	"lemon",
	"lettuce",
	"lime",
	"marjoram",
	"mayonnaise",
	"milk",
	"mozarella",
	"mozzarella",
	"mustard",
	"oil",
	"oregano",
	"parsley",
	"pepper",
	"pita",
	"rosemary",
	"roti",
	"salt",
	"sour cream",
	"sugar",
	"thyme",
	"tomato",
	"vodka",
	"water",
	"white pepper",
)

private val parentheticalBackReferenceRegex = Regex(
	pattern = """\(\s*(?:see\b|all\s+of\b|recipe\b|for\s+serving|for\s+garnish|""" +
		"""for\s+dusting|for\s+coating|for\s+the\s+tins|to\s+taste)""",
	option = RegexOption.IGNORE_CASE,
)

private fun isUnquantifiedHeadingCandidate(rawItem: String): Boolean {
	val trimmed = rawItem.trim()
	val hasDisallowedPattern = trimmed.isEmpty() ||
		trimmed.any { ch -> ch.isDigit() || ch in "½⅓⅔¼¾⅛⅜⅝⅞,;" } ||
		parentheticalBackReferenceRegex.containsMatchIn(trimmed) ||
		trimmed.contains(" from above", ignoreCase = true) ||
		trimmed.contains(" to serve", ignoreCase = true) ||
		trimmed.contains(" to decorate", ignoreCase = true) ||
		trimmed.contains(" for sprinkling", ignoreCase = true) ||
		trimmed.contains(" for dusting", ignoreCase = true)
	val cleanLower = inlineParentheticalRegex.replace(trimmed, " ")
		.lowercase(Locale.ROOT)
		.trim()
	val words = cleanLower.split(Regex("""\s+""")).filter(String::isNotEmpty)
	val firstWord = words.firstOrNull()?.trim('.', ':').orEmpty()
	return !hasDisallowedPattern &&
		words.size in 1..MAX_CONTEXTUAL_HEADING_WORDS &&
		firstWord !in nonContextualHeadingFirstWords &&
		cleanLower !in nonContextualBareIngredientNames
}

private fun hasEnoughFollowingQuantifiedLines(
	items: List<ProcessedScrapedIngredient>,
	itemIndex: Int,
): Boolean {
	val nextItem = items.getOrNull(itemIndex + 1)?.text?.trim().orEmpty()
	if (nextItem.isEmpty() || !startsWithQuantity(nextItem)) {
		return false
	}
	val windowEnd = minOf(items.size, itemIndex + 1 + FOLLOWING_QUANTIFIED_WINDOW)
	var quantifiedCount = 0
	for (idx in (itemIndex + 1) until windowEnd) {
		val text = items[idx].text.trim()
		if (isIngredientGroupHeading(text)) {
			break
		}
		if (startsWithQuantity(text)) {
			quantifiedCount += 1
		}
	}
	return quantifiedCount >= MIN_FOLLOWING_QUANTIFIED_LINES
}

private fun isCompositeHeadingName(cleanLower: String): Boolean {
	val lastWord = cleanLower.split(Regex("""\s+""")).lastOrNull().orEmpty()
	return cleanLower in compositeHeadingExactNames || lastWord in compositeHeadingLastWords
}

private fun instructionsPrepareComponent(instructions: String, cleanLower: String): Boolean {
	if (instructions.isBlank() || cleanLower.isBlank()) {
		return false
	}
	val lowerInstructions = instructions.lowercase(Locale.ROOT)
	val phraseTriggers = listOf(
		"for the $cleanLower",
		"make the $cleanLower",
		"making the $cleanLower",
		"to make the $cleanLower",
		"to make $cleanLower",
		"prepare the $cleanLower",
		"preparing the $cleanLower",
		"$cleanLower ingredients",
	)
	return phraseTriggers.any { trigger -> lowerInstructions.contains(trigger) } ||
		instructionsHaveExplicitSectionHeader(instructions, cleanLower)
}

private fun instructionsHaveExplicitSectionHeader(instructions: String, cleanLower: String): Boolean {
	if (instructions.isBlank() || cleanLower.isBlank()) {
		return false
	}
	val lowerInstructions = instructions.lowercase(Locale.ROOT)
	val hasColonSection = lowerInstructions.contains("for the $cleanLower:") ||
		lowerInstructions.contains("for $cleanLower:")
	val hasStandaloneHeaderLine = instructions.lineSequence().any { rawLine ->
		val normalizedLine = inlineParentheticalRegex.replace(rawLine, " ")
			.trim()
			.removeSuffix(":")
			.trim()
			.lowercase(Locale.ROOT)
		normalizedLine == cleanLower ||
			normalizedLine == "for the $cleanLower" ||
			normalizedLine == "making the $cleanLower"
	}
	return hasColonSection || hasStandaloneHeaderLine
}

private fun isContextualGroupHeading(evalInput: GroupHeadingEvalInput): Boolean {
	val isEligible = isUnquantifiedHeadingCandidate(evalInput.rawItem) &&
		hasEnoughFollowingQuantifiedLines(evalInput.items, evalInput.itemIndex)
	if (!isEligible) {
		return false
	}
	val cleanLower = inlineParentheticalRegex.replace(evalInput.rawItem.trim(), " ")
		.lowercase(Locale.ROOT)
		.trim()
	val preparedComposite = isCompositeHeadingName(cleanLower) &&
		instructionsPrepareComponent(evalInput.context.recipeInstructions, cleanLower)
	val explicitInstructionSection =
		instructionsHaveExplicitSectionHeader(evalInput.context.recipeInstructions, cleanLower)
	val matchesMultiGroupTitle = evalInput.itemIndex == 0 &&
		evalInput.groupName.isNullOrBlank() &&
		evalInput.hasOtherNamedGroups &&
		evalInput.context.recipeTitle.trim().lowercase(Locale.ROOT).endsWith(cleanLower)
	return preparedComposite || explicitInstructionSection || matchesMultiGroupTitle
}

private val inlineForTheSplitRegex = Regex("""^(.+?)(For the .+)$""")
private val poolishInlineIngredientsRegex = Regex("""^(Poolish):\s*(\d.*)$""", RegexOption.IGNORE_CASE)
private val scaledDoughGroupNameRegex = Regex("""^a\s+\d+(?:\.\d+)?\s*kg\s+dough\b.*$""", RegexOption.IGNORE_CASE)

private val misclassifiedIngredientGroupNamePrefixes = listOf(
	"a dash of ",
	"a pinch of ",
	"a squeeze of ",
	"good pinch ",
	"l egg",
	"optional: ",
	"salt and pepper to season",
)

private fun appendDemotedItems(
	normalized: MutableList<Pair<String?, MutableList<ProcessedScrapedIngredient>>>,
	demotedItems: List<ProcessedScrapedIngredient>,
) {
	if (normalized.isNotEmpty()) {
		normalized.last().second.addAll(demotedItems)
	} else {
		normalized += (null to demotedItems.toMutableList())
	}
}

private fun demoteRecipeFollowsItems(
	groups: List<Pair<String?, List<ProcessedScrapedIngredient>>>,
	trimmedName: String,
	lowerName: String,
	rawItems: List<ProcessedScrapedIngredient>,
): List<ProcessedScrapedIngredient> {
	val hasMatchingSubrecipeGroup = groups.any { (otherName, _) ->
		val other = otherName?.trim()?.lowercase(Locale.ROOT).orEmpty()
		other.isNotEmpty() && other != lowerName && lowerName.contains(other)
	}
	return if (hasMatchingSubrecipeGroup) {
		rawItems
	} else {
		val strippedLine = trimmedName.replace(
			Regex(""",\s*recipe\s+follows\b""", RegexOption.IGNORE_CASE),
			"",
		).trim()
		listOf(ProcessedScrapedIngredient(text = strippedLine)) + rawItems
	}
}

private fun demoteMisclassifiedGroupItems(
	trimmedName: String,
	lowerName: String,
	rawItems: List<ProcessedScrapedIngredient>,
): List<ProcessedScrapedIngredient> {
	val fixedLine = if (lowerName.startsWith("l egg")) {
		"1" + trimmedName.drop(1)
	} else {
		trimmedName
	}
	return listOf(ProcessedScrapedIngredient(text = fixedLine)) + rawItems
}

private fun normalizeStoredRecipeGroups(
	groups: List<Pair<String?, List<ProcessedScrapedIngredient>>>,
): List<Pair<String?, List<ProcessedScrapedIngredient>>> {
	if (groups.isEmpty()) {
		return emptyList()
	}
	val normalized = mutableListOf<Pair<String?, MutableList<ProcessedScrapedIngredient>>>()
	groups.forEach { (rawGroupName, rawItems) ->
		val trimmedName = rawGroupName?.trim()?.ifBlank { null }
		val lowerName = trimmedName?.lowercase(Locale.ROOT).orEmpty()
		val inlineForTheMatch = trimmedName?.let(inlineForTheSplitRegex::matchEntire)
		val poolishMatch = trimmedName?.let(poolishInlineIngredientsRegex::matchEntire)
		when {
			poolishMatch != null -> {
				val extraItems = splitIngredientLine(poolishMatch.groupValues[2])
					.map { line -> ProcessedScrapedIngredient(text = line) }
				normalized += ("Poolish" to (extraItems + rawItems).toMutableList())
			}

			inlineForTheMatch != null -> {
				val prefixIngredient = ProcessedScrapedIngredient(text = inlineForTheMatch.groupValues[1].trim())
				if (normalized.isNotEmpty()) {
					normalized.last().second += prefixIngredient
				}
				val resolvedHeading = normalizeIngredientGroupName(inlineForTheMatch.groupValues[2])
				normalized += (resolvedHeading to rawItems.toMutableList())
			}

			trimmedName != null && scaledDoughGroupNameRegex.matches(trimmedName) -> {
				normalized += ("Dough" to rawItems.toMutableList())
			}

			trimmedName != null && lowerName.contains(", recipe follows") -> {
				val demoted = demoteRecipeFollowsItems(groups, trimmedName, lowerName, rawItems)
				appendDemotedItems(normalized, demoted)
			}

			trimmedName != null && misclassifiedIngredientGroupNamePrefixes.any { lowerName.startsWith(it) } -> {
				val demoted = demoteMisclassifiedGroupItems(trimmedName, lowerName, rawItems)
				appendDemotedItems(normalized, demoted)
			}

			else -> normalized += (trimmedName to rawItems.toMutableList())
		}
	}
	return normalized.map { (name, items) -> name to items.toList() }
}

fun processRecipeScrapedIngredientGroups(
	groups: List<Pair<String?, List<ProcessedScrapedIngredient>>>,
	context: RecipeHeadingContext = RecipeHeadingContext(),
): List<Pair<String?, List<ProcessedScrapedIngredient>>> {
	val repairedGroups = normalizeStoredRecipeGroups(groups)
	val hasOtherNamedGroups = repairedGroups.count { (name, _) -> !name.isNullOrBlank() } >= 1
	return repairedGroups.flatMap { (groupName, storedItems) ->
		processStoredGroupWithContext(
			groupName = groupName,
			storedItems = storedItems,
			hasOtherNamedGroups = hasOtherNamedGroups,
			context = context,
		)
	}
}

fun processStoredScrapedIngredientGroups(
	groupName: String?,
	storedItems: List<ProcessedScrapedIngredient>,
): List<Pair<String?, List<ProcessedScrapedIngredient>>> =
	processStoredGroupWithContext(
		groupName = groupName,
		storedItems = storedItems,
		hasOtherNamedGroups = false,
		context = RecipeHeadingContext(),
	)

private fun shouldSkipStoredLine(overrideKind: String, rawItem: String): Boolean =
	overrideKind == "note" ||
		overrideKind == "equipment" ||
		(overrideKind != "ingredient" && isIgnorableInstructionOrNote(rawItem))

private fun isStoredLineHeading(
	overrideKind: String,
	evalInput: GroupHeadingEvalInput,
): Boolean =
	when (overrideKind) {
		"heading" -> true
		"ingredient" -> false
		else -> isIngredientGroupHeading(evalInput.rawItem) || isContextualGroupHeading(evalInput)
	}

private fun appendStoredIngredientItem(
	currentItems: MutableList<ProcessedScrapedIngredient>,
	storedItem: ProcessedScrapedIngredient,
	overrideKind: String,
) {
	val rawItem = storedItem.text
	val keepNormalizedSingle = overrideKind == "ingredient" ||
		(storedItem.requirement == "ALTERNATIVE" && storedItem.alternativeGroupKey != null)
	if (keepNormalizedSingle) {
		currentItems += storedItem.copy(text = normalizeIngredientText(rawItem))
	} else {
		val startIndex = currentItems.size
		appendSanitizedIngredientLines(
			currentItems = currentItems,
			rawItem = rawItem,
			storedRequirement = storedItem.requirement,
		)
		preserveStoredRequirement(currentItems, startIndex, storedItem)
	}
}

private fun processStoredGroupWithContext(
	groupName: String?,
	storedItems: List<ProcessedScrapedIngredient>,
	hasOtherNamedGroups: Boolean,
	context: RecipeHeadingContext,
): List<Pair<String?, List<ProcessedScrapedIngredient>>> {
	if (storedItems.isEmpty()) {
		return emptyList()
	}

	val processedGroups = mutableListOf<Pair<String?, List<ProcessedScrapedIngredient>>>()
	var currentGroupName = groupName
	var currentItems = mutableListOf<ProcessedScrapedIngredient>()

	storedItems.forEachIndexed { itemIndex, storedItem ->
		val rawItem = storedItem.text
		val override = context.lineOverridesByRawText[rawItem.trim()]
		val overrideKind = override?.kind.orEmpty()
		if (shouldSkipStoredLine(overrideKind, rawItem)) {
			return@forEachIndexed
		}
		val evalInput = GroupHeadingEvalInput(
			rawItem = rawItem,
			itemIndex = itemIndex,
			items = storedItems,
			groupName = currentGroupName,
			hasOtherNamedGroups = hasOtherNamedGroups,
			context = context,
		)
		if (isStoredLineHeading(overrideKind, evalInput)) {
			if (currentItems.isNotEmpty() && !isIgnorableGroupName(currentGroupName)) {
				processedGroups += (currentGroupName to currentItems.toList())
			}
			val overrideGroupName = override?.groupName?.takeIf(String::isNotBlank)
			currentGroupName = overrideGroupName ?: normalizeIngredientGroupName(rawItem) ?: currentGroupName
			currentItems = mutableListOf()
		} else {
			appendStoredIngredientItem(
				currentItems = currentItems,
				storedItem = storedItem,
				overrideKind = overrideKind,
			)
		}
	}

	if (currentItems.isNotEmpty() && !isIgnorableGroupName(currentGroupName)) {
		processedGroups += (currentGroupName to currentItems.toList())
	}

	return processedGroups
}

private fun preserveStoredRequirement(
	currentItems: MutableList<ProcessedScrapedIngredient>,
	startIndex: Int,
	storedItem: ProcessedScrapedIngredient,
) {
	if (storedItem.requirement == "REQUIRED") {
		return
	}
	for (i in startIndex until currentItems.size) {
		val added = currentItems[i]
		if (added.requirement == "REQUIRED") {
			currentItems[i] = added.copy(
				requirement = storedItem.requirement,
				alternativeGroupKey = storedItem.alternativeGroupKey,
			)
		}
	}
}
