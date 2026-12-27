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
		"cornstarch", "cornflour", "flour", "all-purpose flour", "all purpose flour", "self-rising flour",
		"garlic powder", "onion powder", "ginger paste", "garlic paste",
		"white vinegar", "distilled white vinegar", "apple cider vinegar", "vinegar",
		"cream of tartar", "corn syrup", "worcestershire sauce",
		"ground cumin", "ground nutmeg", "ground cloves", "ground mace", "whole cloves", "bay leaf",
		"beef bouillon granules", "chicken bouillon granules", "bouillon", "cayenne pepper",
		"butter", "unsalted butter", "salted butter", "egg", "eggs", "egg yolk", "egg yolks",
		"milk", "buttermilk", "heavy cream", "confectioners' sugar", "powdered sugar", "icing sugar",
		"baking mix", "plain dry bread crumbs", "bread crumbs", "breadcrumbs",
	)

	private val trailingNoisePattern = Regex(
		"""(?:,?\s*(?:(?:or\s+more\s+)?(?:to\s+taste|as\s+needed|for\s+serving|for\s+garnish)|""" +
			"""or|divided|softened(?:\s+to\s+room\s+temperature)?|at\s+room\s+temperature|""" +
			"""melted|beaten|lightly\s+beaten|zested\s+and\s+juiced|patted\s+dry|""" +
			"""cut\s+into\s+[^,]+|peeled,?\s*cored,?\s*and\s*chopped|optional))$""",
		RegexOption.IGNORE_CASE,
	)

	private val heroVisualKeywords = listOf(
		"bacon", "chicken", "beef", "pork", "lamb", "sausage", "shrimp", "prawn", "scallop", "salmon",
		"fish", "tofu", "jalapeno", "jalapeño", "cheese", "mozzarella", "cheddar", "parmesan",
		"provolone", "feta", "ricotta", "burrata", "basil", "parsley", "cilantro", "chives", "mint",
		"walnut", "almond", "pecan", "pistachio", "chocolate", "tomato", "mushroom", "avocado",
		"lemon", "lime", "ramen", "zucchini", "apple",
	)

	private val savoryPieKeywords = listOf(
		"zucchini", "spinach", "feta", "mushroom", "chicken", "beef", "pork", "lamb",
		"shepherd", "cottage", "pot pie", "quiche", "frittata", "savory", "savoury",
		"meat", "vegetable", "leek", "broccoli", "onion", "cheese", "ham", "bacon",
	)

	private val bakedLayeredKeywords = listOf(
		"lasagna", "lasagne", "baked ziti", "casserole", "moussaka", "gratin", "mac and cheese",
		"enchilada", "enchiladas", "baked pasta", "cannelloni", "manicotti",
	)

	private val stuffedKeywords = listOf(
		"stuffed", "popper", "poppers", "dumpling", "dumplings", "spring roll", "spring rolls",
		"shawarma", "wrap", "sandwich", "burger", "taco", "tacos", "burrito", "quesadilla",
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
		"gnocchi", "ravioli", "orzo", "macaroni",
	)
	private val saladKeywords = listOf("salad", "slaw", "tabbouleh", "fattoush", "caprese", "bowl", "ceviche")
	private val dessertKeywords = listOf(
		"cake", "tart", "pie", "brownie", "brownies", "cookie", "cookies", "pudding", "mousse",
		"tiramisu", "cheesecake", "crumble", "custard", "sorbet", "ice cream", "panna cotta",
		"pastry", "muffin", "cupcake", "dessert",
	)

	private const val HOUSE_STYLE_DIRECTION =
		"Shot in soft, even natural daylight with open, gentle shadows—no harsh dark shadows, flash, " +
			"or artificial studio lighting. Real unedited home-cooking look with subtle natural imperfections " +
			"(slightly asymmetrical plating, uneven browned edges, occasional stray crumb or light sauce mark), " +
			"true-to-life muted color saturation, and natural grain rather than a glossy, overly polished " +
			"or hyper-perfect commercial stock look. " +
			"Show only the finished, ready-to-eat dish on a single serving vessel representing one " +
			"individual serving (unless the dish itself is a whole centerpiece such as a cake, loaf, pie, " +
			"giant cinnamon roll, or shareable platter); do not add a second bowl, extra small plates, or a " +
			"larger background serving dish, pot, or baking sheet. Do not place raw, whole, or uncooked " +
			"ingredients, prep scraps, or loose ingredient bowls around the table—include separate " +
			"accompaniments only when explicitly served alongside the dish. " +
			"No text, no watermarks, no logos, no labels, no hands, no clutter."

	fun classifyCategory(
		title: String,
		mealType: String? = null,
		cuisine: String? = null,
	): DishPhotoCategory {
		val normalizedTitle = title.lowercase()
		val combined = listOfNotNull(title, mealType, cuisine).joinToString(" ").lowercase()
		val isSavoryPie = normalizedTitle.contains("pie") && containsAny(normalizedTitle, savoryPieKeywords)
		return when {
			containsAny(normalizedTitle, fingerFoodKeywords) ||
				mealType.equals("SNACK", ignoreCase = true) ||
				mealType.equals("APPETIZER", ignoreCase = true) -> DishPhotoCategory.FINGER_FOOD

			containsAny(normalizedTitle, handheldKeywords) -> DishPhotoCategory.HANDHELD
			containsAny(normalizedTitle, bakedLayeredKeywords) || isSavoryPie -> DishPhotoCategory.GENERAL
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
		val framingNote = categoryFramingDirection(category, style, cleanedTitle)
		val cleanedCuisine = cleanCuisineLabel(cuisine)
		val cuisineClause = cleanedCuisine?.let { " ($it style)" }.orEmpty()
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
			"Candid natural-light home-kitchen photograph of $cleanedTitle$cuisineClause.",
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
				val cleaned = cleanVisualIngredient(parsed)
				val normalized = cleaned.lowercase()
				cleaned.takeIf { it.isNotBlank() && normalized !in nonVisualIngredients }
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

	private fun cleanVisualIngredient(raw: String): String {
		var result = raw.trim()
		var previous: String
		do {
			previous = result
			result = result.replace(trailingNoisePattern, "").trim(' ', ',', ';', '-')
		} while (result != previous)
		return result
	}

	private fun cleanCuisineLabel(rawCuisine: String?): String? {
		val parts = rawCuisine.orEmpty()
			.split(",")
			.map { it.trim().replace(Regex("""\s+inspired$""", RegexOption.IGNORE_CASE), "").trim() }
			.filter(String::isNotBlank)
			.distinctBy(String::lowercase)
		return parts.firstOrNull()
	}

	private fun categoryFramingDirection(
		category: DishPhotoCategory,
		style: DishVisualStyle,
		dishTitle: String,
	): String {
		val normalizedTitle = dishTitle.lowercase()
		val isBakedSlice = containsAny(normalizedTitle, bakedLayeredKeywords) || normalizedTitle.contains("pie")
		val isStuffed = containsAny(normalizedTitle, stuffedKeywords)
		return when (category) {
			DishPhotoCategory.FINGER_FOOD -> {
				val textureDetail = if (isStuffed) {
					"showing crisp textures and fillings"
				} else {
					"showing realistic crisp textures"
				}
				"Several realistic bite-sized portions arranged neatly on a serving platter in ${style.dishware}, " +
					"true-to-life proportions, ${style.angle} $textureDetail."
			}

			DishPhotoCategory.HANDHELD ->
				"Served whole or neatly halved on a small plate in ${style.dishware} to show " +
					"realistic handheld proportions and layered fillings, ${style.angle}."

			DishPhotoCategory.SOUP ->
				"Served steaming in a deep bowl in ${style.dishware}, realistic single-serving proportions, " +
					"${style.angle} showing rich broth sheen and fresh garnish."

			DishPhotoCategory.BREAD_SOURDOUGH ->
				"Artisan blistered crust sliced slightly to reveal an open airy crumb, " +
					"resting on a ${style.dishware} at realistic loaf scale, ${style.angle}."

			DishPhotoCategory.CURRY ->
				"Served in a bowl in ${style.dishware} with vibrant spiced sauce, herbs, and subtle steam, " +
					"realistic single-serving proportions, ${style.angle}."

			DishPhotoCategory.PASTA ->
				"Twirled generously in a shallow pasta bowl in ${style.dishware} with glossy sauce clinging " +
					"to every strand, realistic restaurant-portion scale, ${style.angle}."

			DishPhotoCategory.SALAD ->
				"Crisp vibrant textures tossed loosely in a wide shallow bowl in ${style.dishware}, " +
					"realistic portion scale, ${style.angle}."

			DishPhotoCategory.DESSERT ->
				"Plated neatly on a small dessert plate in ${style.dishware} with realistic bakery-portion scale " +
					"and clean crumb or glossy finish, ${style.angle}."

			DishPhotoCategory.GENERAL -> if (isBakedSlice) {
				"A neat slice served on a plate in ${style.dishware} showing distinct baked layers and golden top, " +
					"realistic single-serving portion scale, ${style.angle}."
			} else {
				"Plated generously on ${style.dishware} with realistic home-cooked portion scale " +
					"and fresh natural garnish, ${style.angle}."
			}
		}
	}

	private fun ensureTrailingPeriod(text: String): String =
		if (text.endsWith(".") || text.endsWith("!") || text.endsWith("?")) text else "$text."

	private fun containsAny(text: String, keywords: List<String>): Boolean =
		keywords.any { keyword ->
			Regex("""\b${Regex.escape(keyword)}\b""").containsMatchIn(text)
		}
}
