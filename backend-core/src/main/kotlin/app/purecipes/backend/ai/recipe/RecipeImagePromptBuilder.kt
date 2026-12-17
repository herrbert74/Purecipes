package app.purecipes.backend.ai.recipe

import app.purecipes.backend.ai.gemini.GeminiImageRequest
import app.purecipes.backend.feature.nutrition.IngredientLineParser

object RecipeImagePromptBuilder {

	private const val MAX_VISUAL_INGREDIENTS = 10
	private const val TITLE_MATCH_PRIORITY = 0
	private const val HERO_INGREDIENT_PRIORITY = 1
	private const val STANDARD_INGREDIENT_PRIORITY = 2
	private const val MIN_TITLE_TOKEN_LENGTH = 3

	private val nonVisualIngredients = setOf(
		"water", "warm water", "cold water", "hot water", "boiling water", "ice",
		"salt", "sea salt", "kosher salt", "table salt", "fine salt", "flaky salt",
		"pepper", "black pepper", "white pepper", "ground black pepper", "freshly ground black pepper",
		"oil", "olive oil", "extra virgin olive oil", "extra-virgin olive oil",
		"vegetable oil", "canola oil", "sunflower oil", "neutral oil",
		"baking powder", "baking soda", "bicarbonate of soda", "yeast", "instant yeast", "active dry yeast",
		"vanilla extract", "sugar", "caster sugar", "granulated sugar", "white sugar", "brown sugar",
		"cornstarch", "cornflour", "flour", "all-purpose flour", "all purpose flour",
		"garlic powder", "onion powder", "ginger paste", "garlic paste",
		"white vinegar", "distilled white vinegar", "apple cider vinegar",
	)

	private val heroVisualKeywords = listOf(
		"bacon", "chicken", "beef", "pork", "lamb", "sausage", "shrimp", "prawn", "scallop", "salmon",
		"fish", "tofu", "egg", "jalapeno", "jalapeño", "cheese", "mozzarella", "cheddar", "parmesan",
		"feta", "ricotta", "burrata", "basil", "parsley", "cilantro", "chives", "mint", "walnut",
		"almond", "pecan", "pistachio", "chocolate", "tomato", "mushroom", "avocado", "lemon", "lime",
	)

	private val fingerFoodKeywords = listOf(
		"stuffed jalapeno", "stuffed jalapenos", "stuffed jalapeño", "stuffed jalapeños",
		"stuffed mushroom", "stuffed mushrooms", "popper", "poppers", "appetizer", "bite", "bites",
		"skewer", "skewers", "crostini", "bruschetta", "dumpling", "dumplings", "spring roll",
		"spring rolls", "slider", "sliders", "wings", "meatball", "meatballs", "mini", "finger food",
	)
	private val handheldKeywords = listOf(
		"sandwich", "burger", "shawarma", "wrap", "taco", "tacos", "burrito", "quesadilla",
		"panini", "gyro", "pita", "sub", "hoagie",
	)
	private val soupKeywords = listOf(
		"soup", "broth", "chowder", "bisque", "ramen", "pho", "gazpacho", "veloute", "minestrone", "stew",
	)
	private val breadKeywords = listOf(
		"sourdough", "bread", "boule", "focaccia", "brioche", "baguette", "ciabatta", "roll", "bagel",
	)
	private val curryKeywords = listOf(
		"curry", "tikka", "masala", "korma", "vindaloo", "dal", "dahl", "rendang", "laksa", "biryani",
	)
	private val pastaKeywords = listOf(
		"pasta", "spaghetti", "penne", "rigatoni", "linguine", "fettuccine", "tagliatelle",
		"lasagna", "lasagne", "gnocchi", "ravioli", "orzo", "macaroni",
	)
	private val saladKeywords = listOf("salad", "slaw", "tabbouleh", "fattoush", "caprese", "bowl", "ceviche")
	private val dessertKeywords = listOf(
		"cake", "tart", "pie", "brownie", "brownies", "cookie", "cookies", "pudding", "mousse",
		"tiramisu", "cheesecake", "crumble", "custard", "sorbet", "ice cream", "panna cotta",
		"pastry", "muffin", "cupcake", "dessert",
	)

	private const val HOUSE_STYLE_DIRECTION =
		"Shallow depth of field, authentic home-cooked appetizing textures, crisp focus on the dish, " +
			"clean minimalist editorial composition. " +
			"Show only the finished, ready-to-eat dish on its serving vessel; do not place raw, whole, " +
			"or uncooked ingredients, prep scraps, or loose ingredient bowls around the table—include " +
			"separate accompaniments only when explicitly served alongside the dish. " +
			"No text, no watermarks, no logos, no labels, no hands, no clutter."

	fun classifyCategory(
		title: String,
		mealType: String? = null,
		cuisine: String? = null,
	): DishPhotoCategory {
		val normalizedTitle = title.lowercase()
		val combined = listOfNotNull(title, mealType, cuisine).joinToString(" ").lowercase()
		return when {
			containsAny(normalizedTitle, fingerFoodKeywords) ||
				mealType.equals("SNACK", ignoreCase = true) ||
				mealType.equals("APPETIZER", ignoreCase = true) -> DishPhotoCategory.FINGER_FOOD

			containsAny(normalizedTitle, handheldKeywords) -> DishPhotoCategory.HANDHELD
			containsAny(combined, dessertKeywords) -> DishPhotoCategory.DESSERT
			containsAny(combined, soupKeywords) -> DishPhotoCategory.SOUP
			containsAny(combined, breadKeywords) -> DishPhotoCategory.BREAD_SOURDOUGH
			containsAny(combined, curryKeywords) -> DishPhotoCategory.CURRY
			containsAny(combined, pastaKeywords) -> DishPhotoCategory.PASTA
			containsAny(combined, saladKeywords) -> DishPhotoCategory.SALAD
			else -> DishPhotoCategory.GENERAL
		}
	}

	fun buildRequestForDraft(
		draft: RecipeDraftRecord,
		model: String? = null,
	): GeminiImageRequest {
		val title = draft.generatedTitle?.takeIf(String::isNotBlank)
			?: RecipeStepPromptBuilder.cleanDishTitle(draft.rawTitle)
		val ingredientLines = draft.effectiveIngredientGroups.flatMap { group -> group.ingredients.map { it.text } }
		val category = classifyCategory(title = title, mealType = draft.mealType, cuisine = draft.cuisine)
		return GeminiImageRequest(
			prompt = buildPrompt(
				dishTitle = title,
				ingredientLines = ingredientLines,
				category = category,
				cuisine = draft.cuisine,
				mealType = draft.mealType,
				imageBrief = draft.imageBrief,
			),
			model = model,
		)
	}

	fun buildRequestForOpenSourceRecipe(
		recipe: OpenSourceRecipeImageRecord,
		model: String? = null,
	): GeminiImageRequest {
		val title = RecipeStepPromptBuilder.cleanDishTitle(recipe.title)
		val category = classifyCategory(title = title, mealType = recipe.mealType, cuisine = recipe.cuisine)
		return GeminiImageRequest(
			prompt = buildPrompt(
				dishTitle = title,
				ingredientLines = recipe.ingredientTexts,
				category = category,
				cuisine = recipe.cuisine,
				mealType = recipe.mealType,
			),
			model = model,
		)
	}

	fun buildPrompt(
		dishTitle: String,
		ingredientLines: List<String>,
		category: DishPhotoCategory = classifyCategory(dishTitle),
		cuisine: String? = null,
		mealType: String? = null,
		imageBrief: RecipeImageBrief? = null,
	): String {
		val cleanedTitle = RecipeStepPromptBuilder.cleanDishTitle(dishTitle)
		val briefHeroes = imageBrief?.heroIngredients
			?.map(String::trim)
			?.filter(String::isNotBlank)
			?.distinctBy(String::lowercase)
			.orEmpty()
		val visualIngredients = briefHeroes.ifEmpty {
			extractVisualIngredients(ingredientLines, cleanedTitle)
		}
		val style = RecipeImageStyleSelector.select(
			dishTitle = cleanedTitle,
			category = category,
			mealType = mealType,
			cuisine = cuisine,
		)
		val framingNote = categoryFramingDirection(category, style)
		val cuisineClause = cuisine?.trim()?.takeIf(String::isNotBlank)?.let { " ($it style)" }.orEmpty()
		val ingredientsClause = if (visualIngredients.isNotEmpty()) {
			"The finished plated dish visibly features ${visualIngredients.joinToString(", ")}."
		} else {
			""
		}
		val platingClause = imageBrief?.platingNotes?.trim()?.takeIf(String::isNotBlank)?.let { notes ->
			ensureTrailingPeriod(notes)
		}.orEmpty()
		val scaleClause = imageBrief?.portionScale?.trim()?.takeIf(String::isNotBlank)?.let { scale ->
			"Realistic scale and portion: ${ensureTrailingPeriod(scale)}"
		}.orEmpty()
		val environmentClause = "${style.lighting}, styled ${style.surfaceAndLinen}."
		return listOf(
			"Editorial food photography of $cleanedTitle$cuisineClause.",
			ingredientsClause,
			platingClause,
			scaleClause,
			framingNote,
			environmentClause,
			HOUSE_STYLE_DIRECTION,
		).filter(String::isNotBlank).joinToString(" ")
	}

	internal fun extractVisualIngredients(
		ingredientLines: List<String>,
		dishTitle: String = "",
	): List<String> {
		val titleTokens = dishTitle.lowercase()
			.replace(Regex("""[^a-z0-9\s]"""), " ")
			.split(' ')
			.filter { it.length >= MIN_TITLE_TOKEN_LENGTH }
			.toSet()

		val parsedItems = ingredientLines
			.mapNotNull { line ->
				val parsed = IngredientLineParser.parse(line).parsedName.trim()
				val normalized = parsed.lowercase()
				parsed.takeIf { it.isNotBlank() && normalized !in nonVisualIngredients }
			}
			.distinctBy(String::lowercase)

		if (parsedItems.size <= MAX_VISUAL_INGREDIENTS) {
			return parsedItems
		}

		val selectedIndices = parsedItems.indices
			.sortedWith(
				compareBy<Int>(
					{ index -> visualPriority(parsedItems[index].lowercase(), titleTokens) },
					{ it },
				),
			)
			.take(MAX_VISUAL_INGREDIENTS)
			.sorted()

		return selectedIndices.map { parsedItems[it] }
	}

	private fun visualPriority(normalizedIngredient: String, titleTokens: Set<String>): Int = when {
		titleTokens.any { token -> normalizedIngredient.contains(token) } -> TITLE_MATCH_PRIORITY
		heroVisualKeywords.any { keyword -> normalizedIngredient.contains(keyword) } -> HERO_INGREDIENT_PRIORITY
		else -> STANDARD_INGREDIENT_PRIORITY
	}

	private fun categoryFramingDirection(
		category: DishPhotoCategory,
		style: DishVisualStyle,
	): String = when (category) {
		DishPhotoCategory.FINGER_FOOD ->
			"Several realistic bite-sized pieces arranged neatly on a ${style.dishware} serving platter, " +
				"true-to-life handheld proportions, ${style.angle} showing crisp textures and fillings."

		DishPhotoCategory.HANDHELD ->
			"Served whole or neatly halved on a small ${style.dishware} plate or wooden board to show " +
				"realistic handheld proportions and layered fillings, ${style.angle}."

		DishPhotoCategory.SOUP ->
			"Served steaming in a deep ${style.dishware} bowl, realistic single-serving proportions, " +
				"${style.angle} showing rich broth sheen and fresh garnish."

		DishPhotoCategory.BREAD_SOURDOUGH ->
			"Artisan blistered crust sliced slightly to reveal an open airy crumb, " +
				"resting on a ${style.dishware} at realistic loaf scale, ${style.angle}."

		DishPhotoCategory.CURRY ->
			"Served in a ${style.dishware} bowl with vibrant spiced sauce, herbs, and subtle steam, " +
				"realistic single-serving proportions, ${style.angle}."

		DishPhotoCategory.PASTA ->
			"Twirled generously in a shallow ${style.dishware} pasta bowl with glossy sauce clinging " +
				"to every strand, realistic restaurant-portion scale, ${style.angle}."

		DishPhotoCategory.SALAD ->
			"Crisp vibrant textures tossed loosely in a wide shallow ${style.dishware} bowl, " +
				"realistic portion scale, ${style.angle}."

		DishPhotoCategory.DESSERT ->
			"Plated neatly on a small ${style.dishware} dessert plate with realistic bakery-portion scale " +
				"and clean crumb or glossy finish, ${style.angle}."

		DishPhotoCategory.GENERAL ->
			"Plated generously on ${style.dishware} with realistic home-cooked portion scale " +
				"and fresh natural garnish, ${style.angle}."
	}

	private fun ensureTrailingPeriod(text: String): String =
		if (text.endsWith(".") || text.endsWith("!") || text.endsWith("?")) text else "$text."

	private fun containsAny(text: String, keywords: List<String>): Boolean =
		keywords.any { keyword ->
			Regex("""\b${Regex.escape(keyword)}\b""").containsMatchIn(text)
		}
}
