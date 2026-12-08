package app.purecipes.recipepipeline.review

import app.purecipes.shared.domain.ingredient.IngredientLookup
import app.purecipes.shared.domain.ingredient.IngredientNameMatching
import app.purecipes.shared.domain.model.IngredientCatalogue

internal object PantryItemResolver {

	private data class IndexedCatalogueItem(
		val item: String,
		val normalizedItem: String,
		val ownForms: Set<String>,
		val wordCount: Int,
	)

	private val trailingFormWords = setOf(
		"breast",
		"breasts",
		"bulb",
		"bulbs",
		"cheese",
		"chunk",
		"chunks",
		"clove",
		"cloves",
		"cube",
		"cubes",
		"fillet",
		"fillets",
		"floret",
		"florets",
		"half",
		"halves",
		"head",
		"heads",
		"kernel",
		"kernels",
		"leaf",
		"leaves",
		"leg",
		"legs",
		"peel",
		"peels",
		"piece",
		"pieces",
		"quarter",
		"quarters",
		"ring",
		"rings",
		"slice",
		"slices",
		"spear",
		"spears",
		"sprig",
		"sprigs",
		"stalk",
		"stalks",
		"strip",
		"strips",
		"thigh",
		"thighs",
		"wedge",
		"wedges",
		"wing",
		"wings",
		"zest",
		"zests",
	)

	private val nonDairyModifiers = setOf(
		"almond",
		"almonds",
		"apple",
		"cashew",
		"cashews",
		"cocoa",
		"coconut",
		"hazelnut",
		"hazelnuts",
		"oat",
		"oats",
		"peanut",
		"peanuts",
		"pistachio",
		"pistachios",
		"pumpkin",
		"rice",
		"sesame",
		"shea",
		"soy",
		"soya",
		"sunflower",
		"tartar",
	)

	private val singleWordDairyItems = setOf("Butter", "Cream", "Milk")
	private val genericUmbrellaItems = setOf("Cheese", "Fish")

	private val indexedCatalogue: List<IndexedCatalogueItem> by lazy {
		IngredientCatalogue.allItems
			.map { item ->
				val normalized = IngredientNameMatching.normalizeIngredientName(item)
				val singular = singularizeLastWord(normalized)
				val plural = pluralizeLastWord(singular)
				IndexedCatalogueItem(
					item = item,
					normalizedItem = normalized,
					ownForms = setOf(normalized, singular, plural).filter(String::isNotBlank).toSet(),
					wordCount = normalized.split(' ').size,
				)
			}
			.sortedWith(
				compareBy<IndexedCatalogueItem> { it.item in genericUmbrellaItems }
					.thenByDescending { it.wordCount }
					.thenByDescending { it.normalizedItem.length }
					.thenBy { it.item },
			)
	}

	private val sortedCatalogueNames: List<String> by lazy {
		indexedCatalogue.map(IndexedCatalogueItem::item)
	}

	private val defaultPantryFallbacks: List<Pair<String, String>> = listOf(
		"bicarbonate of soda" to "Baking Soda",
		"baking soda" to "Baking Soda",
		"vegetable oil" to "Vegetable Oil",
		"water" to "Water",
		"salt" to "Salt",
	)

	fun resolve(
		lookupName: String,
		pinnedPantryByLookupName: Map<String, String> = emptyMap(),
	): String {
		if (pinnedPantryByLookupName.containsKey(lookupName)) {
			return pinnedPantryByLookupName[lookupName].orEmpty()
		}
		return resolveSingleText(lookupName)
	}

	private fun resolveSingleText(text: String): String {
		val trimmed = text.trim()
		if (trimmed.isEmpty()) {
			return ""
		}
		return resolveOwnCatalogueMatch(trimmed)
			?: IngredientLookup.resolveCatalogueIngredient(trimmed, sortedCatalogueNames)
			?: bestTrailingHeadMatch(trimmed)
			?: resolveDefaultPantryFallback(trimmed)
	}

	private fun resolveOwnCatalogueMatch(text: String): String? {
		val normalized = IngredientNameMatching.normalizeIngredientName(text)
		if (normalized.isBlank()) {
			return null
		}
		val singular = singularizeLastWord(normalized)
		return indexedCatalogue.firstOrNull { entry ->
			normalized in entry.ownForms || singular in entry.ownForms
		}?.item
	}

	private fun bestTrailingHeadMatch(text: String): String? {
		val normalizedText = IngredientNameMatching.normalizeIngredientText(text)
		if (normalizedText.isBlank()) {
			return null
		}
		val strippedText = stripTrailingFormWords(normalizedText)
		return if (strippedText != normalizedText) {
			findTrailingHeadMatch(strippedText) ?: findTrailingHeadMatch(normalizedText)
		} else {
			findTrailingHeadMatch(normalizedText)
		}
	}

	private fun findTrailingHeadMatch(phrase: String): String? {
		if (phrase.isBlank()) {
			return null
		}
		return indexedCatalogue.firstOrNull { entry ->
			matchesTrailingOwnForm(phrase, entry)
		}?.item
	}

	private fun stripTrailingFormWords(normalizedText: String): String {
		val words = normalizedText.split(' ').filter(String::isNotBlank).toMutableList()
		while (words.size > 1 && words.last() in trailingFormWords) {
			words.removeAt(words.lastIndex)
		}
		return words.joinToString(" ")
	}

	private fun matchesTrailingOwnForm(phrase: String, entry: IndexedCatalogueItem): Boolean {
		val matchedForm = entry.ownForms.firstOrNull { form ->
			phrase == form || phrase.endsWith(" $form")
		} ?: return false
		val hasNonDairyModifier = entry.item in singleWordDairyItems &&
			phrase != matchedForm &&
			phrase.removeSuffix(matchedForm).trim().split(' ').any { word -> word in nonDairyModifiers }
		return !hasNonDairyModifier
	}

	private fun resolveDefaultPantryFallback(text: String): String =
		defaultPantryFallbacks.firstOrNull { (phrase, _) ->
			val normalized = IngredientNameMatching.normalizeIngredientText(text)
			normalized == phrase || normalized.endsWith(" $phrase")
		}?.second.orEmpty()

	private const val IES_SUFFIX_LENGTH = 3
	private const val S_SUFFIX_LENGTH = 1
	private const val SES_DROP_LENGTH = 2

	private fun singularizeLastWord(value: String): String {
		val words = value.split(' ').filter(String::isNotBlank)
		if (words.isEmpty()) {
			return value
		}
		val lastWord = words.last()
		val singularLastWord = when {
			lastWord.endsWith("ies") && lastWord.length > IES_SUFFIX_LENGTH ->
				lastWord.dropLast(IES_SUFFIX_LENGTH) + "y"

			lastWord.endsWith("ses") && lastWord.length > IES_SUFFIX_LENGTH ->
				lastWord.dropLast(SES_DROP_LENGTH)

			lastWord.endsWith("oes") && lastWord.length > IES_SUFFIX_LENGTH ->
				lastWord.dropLast(IES_SUFFIX_LENGTH) + "o"

			lastWord.endsWith("ves") && lastWord.length > IES_SUFFIX_LENGTH ->
				lastWord.dropLast(IES_SUFFIX_LENGTH) + "f"

			lastWord.endsWith("s") && !lastWord.endsWith("ss") && lastWord.length > S_SUFFIX_LENGTH ->
				lastWord.dropLast(S_SUFFIX_LENGTH)

			else -> lastWord
		}
		return (words.dropLast(1) + singularLastWord).joinToString(separator = " ")
	}

	private fun pluralizeLastWord(value: String): String {
		val words = value.split(' ').filter(String::isNotBlank)
		if (words.isEmpty()) {
			return value
		}
		val lastWord = words.last()
		val pluralLastWord = when {
			lastWord.endsWith("y") && lastWord.length > 1 && lastWord[lastWord.length - 2] !in "aeiou" ->
				lastWord.dropLast(1) + "ies"

			lastWord.endsWith("s") || lastWord.endsWith("sh") || lastWord.endsWith("ch") || lastWord.endsWith("x") ->
				"${lastWord}es"

			else -> "${lastWord}s"
		}
		return (words.dropLast(1) + pluralLastWord).joinToString(separator = " ")
	}
}
