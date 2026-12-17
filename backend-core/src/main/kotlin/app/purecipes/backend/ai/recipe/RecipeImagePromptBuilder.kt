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
		"Natural diffused daylight from the side, shallow depth of field, matte handmade stoneware dishware " +
			"on a warm neutral linen and light oak surface, authentic home-cooked appetizing textures, " +
			"crisp focus on the dish, clean minimalist composition. " +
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
			),
			model = model,
		)
	}

	fun buildPrompt(
		dishTitle: String,
		ingredientLines: List<String>,
		category: DishPhotoCategory = classifyCategory(dishTitle),
		cuisine: String? = null,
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
		val framingNote = categoryFramingDirection(category)
		val cuisineClause = cuisine?.trim()?.takeIf(String::isNotBlank)?.let { " ($it style)" }.orEmpty()
		val ingredientsClause = if (visualIngredients.isNotEmpty()) {
			"Visibly showcasing ${visualIngredients.joinToString(", ")}."
		} else {
			""
		}
		val platingClause = imageBrief?.platingNotes?.trim()?.takeIf(String::isNotBlank)?.let { notes ->
			ensureTrailingPeriod(notes)
		}.orEmpty()
		val scaleClause = imageBrief?.portionScale?.trim()?.takeIf(String::isNotBlank)?.let { scale ->
			"Realistic scale and portion: ${ensureTrailingPeriod(scale)}"
		}.orEmpty()
		return listOf(
			"Editorial food photography of $cleanedTitle$cuisineClause.",
			ingredientsClause,
			platingClause,
			scaleClause,
			framingNote,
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

	private fun categoryFramingDirection(category: DishPhotoCategory): String = when (category) {
		DishPhotoCategory.FINGER_FOOD ->
			"Several realistic bite-sized pieces arranged neatly on a ceramic serving platter, " +
				"true-to-life handheld proportions, 45-degree editorial angle showing crisp textures and fillings."

		DishPhotoCategory.HANDHELD ->
			"Served whole or neatly halved on a small stoneware plate or wooden board to show " +
				"realistic handheld proportions and layered fillings, 45-degree angle."

		DishPhotoCategory.SOUP ->
			"Served steaming in a deep matte ceramic bowl, realistic single-serving proportions, " +
				"45-degree angle showing rich broth sheen and fresh garnish."

		DishPhotoCategory.BREAD_SOURDOUGH ->
			"Artisan blistered crust sliced slightly to reveal an open airy crumb, " +
				"resting on a wooden board at realistic loaf scale, 45-degree angle."

		DishPhotoCategory.CURRY ->
			"Served in a warm stoneware bowl with vibrant spiced sauce, herbs, and subtle steam, " +
				"realistic single-serving proportions, 45-degree angle."

		DishPhotoCategory.PASTA ->
			"Twirled generously in a shallow pasta bowl with glossy sauce clinging to every strand, " +
				"realistic restaurant-portion scale, 45-degree angle."

		DishPhotoCategory.SALAD ->
			"Crisp vibrant textures tossed loosely in a wide shallow ceramic bowl, " +
				"realistic portion scale, overhead to 60-degree editorial angle."

		DishPhotoCategory.DESSERT ->
			"Plated neatly on a small handmade dessert plate with realistic bakery-portion scale " +
				"and clean crumb or glossy finish, 45-degree angle."

		DishPhotoCategory.GENERAL ->
			"Plated generously in matte stoneware with realistic home-cooked portion scale " +
				"and fresh natural garnish, 45-degree editorial angle."
	}

	private fun ensureTrailingPeriod(text: String): String =
		if (text.endsWith(".") || text.endsWith("!") || text.endsWith("?")) text else "$text."

	private fun containsAny(text: String, keywords: List<String>): Boolean =
		keywords.any { keyword ->
			Regex("""\b${Regex.escape(keyword)}\b""").containsMatchIn(text)
		}
}
