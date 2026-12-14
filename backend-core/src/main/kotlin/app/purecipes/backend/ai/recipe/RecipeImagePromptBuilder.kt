package app.purecipes.backend.ai.recipe

import app.purecipes.backend.ai.gemini.GeminiImageRequest
import app.purecipes.backend.feature.nutrition.IngredientLineParser

object RecipeImagePromptBuilder {

	private const val MAX_VISUAL_INGREDIENTS = 7

	private val nonVisualIngredients = setOf(
		"water", "warm water", "cold water", "hot water", "boiling water", "ice",
		"salt", "sea salt", "kosher salt", "table salt", "fine salt", "flaky salt",
		"pepper", "black pepper", "white pepper", "ground black pepper",
		"oil", "olive oil", "vegetable oil", "canola oil", "sunflower oil", "neutral oil",
		"baking powder", "baking soda", "bicarbonate of soda", "yeast", "instant yeast", "active dry yeast",
		"vanilla extract", "sugar", "caster sugar", "granulated sugar", "cornstarch", "cornflour",
	)

	private val soupKeywords = listOf(
		"soup", "broth", "chowder", "bisque", "ramen", "pho", "gazpacho", "veloute", "minestrone",
	)
	private val breadKeywords = listOf(
		"sourdough", "bread", "boule", "focaccia", "brioche", "baguette", "ciabatta", "loaf", "roll", "bagel",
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
		"cake", "tart", "pie", "brownie", "cookie", "pudding", "mousse", "tiramisu", "cheesecake",
		"crumble", "custard", "sorbet", "ice cream", "panna cotta", "pastry", "muffin", "cupcake", "dessert",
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
		val combined = listOfNotNull(title, mealType, cuisine).joinToString(" ").lowercase()
		return when {
			containsAny(combined, soupKeywords) -> DishPhotoCategory.SOUP
			containsAny(combined, breadKeywords) -> DishPhotoCategory.BREAD_SOURDOUGH
			containsAny(combined, curryKeywords) -> DishPhotoCategory.CURRY
			containsAny(combined, pastaKeywords) -> DishPhotoCategory.PASTA
			containsAny(combined, saladKeywords) -> DishPhotoCategory.SALAD
			containsAny(combined, dessertKeywords) -> DishPhotoCategory.DESSERT
			else -> DishPhotoCategory.GENERAL
		}
	}

	fun buildRequestForDraft(
		draft: RecipeDraftRecord,
		model: String? = null,
	): GeminiImageRequest {
		val title = draft.generatedTitle?.takeIf(String::isNotBlank)
			?: RecipeStepPromptBuilder.cleanDishTitle(draft.rawTitle)
		val ingredientLines = draft.ingredientGroups.flatMap { group -> group.ingredients.map { it.text } }
		val category = classifyCategory(title = title, mealType = draft.mealType, cuisine = draft.cuisine)
		return GeminiImageRequest(
			prompt = buildPrompt(
				dishTitle = title,
				ingredientLines = ingredientLines,
				category = category,
				cuisine = draft.cuisine,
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
	): String {
		val cleanedTitle = RecipeStepPromptBuilder.cleanDishTitle(dishTitle)
		val visualIngredients = extractVisualIngredients(ingredientLines)
		val framingNote = categoryFramingDirection(category)
		val cuisineClause = cuisine?.trim()?.takeIf(String::isNotBlank)?.let { " ($it style)" }.orEmpty()
		val ingredientsClause = if (visualIngredients.isNotEmpty()) {
			"Visibly showcasing ${visualIngredients.joinToString(", ")}."
		} else {
			""
		}
		return listOf(
			"Editorial food photography of $cleanedTitle$cuisineClause.",
			ingredientsClause,
			framingNote,
			HOUSE_STYLE_DIRECTION,
		).filter(String::isNotBlank).joinToString(" ")
	}

	internal fun extractVisualIngredients(ingredientLines: List<String>): List<String> =
		ingredientLines
			.mapNotNull { line ->
				val parsed = IngredientLineParser.parse(line).parsedName.trim()
				val normalized = parsed.lowercase()
				parsed.takeIf { it.isNotBlank() && normalized !in nonVisualIngredients }
			}
			.distinctBy(String::lowercase)
			.take(MAX_VISUAL_INGREDIENTS)

	private fun categoryFramingDirection(category: DishPhotoCategory): String = when (category) {
		DishPhotoCategory.SOUP ->
			"Served steaming in a deep matte ceramic bowl, 45-degree angle showing rich broth sheen and fresh garnish."
		DishPhotoCategory.BREAD_SOURDOUGH ->
			"Artisan blistered crust sliced slightly to reveal an open airy crumb, " +
				"resting on a wooden board, 45-degree angle."
		DishPhotoCategory.CURRY ->
			"Served in a warm stoneware bowl with vibrant spiced sauce, herbs, and subtle steam, 45-degree angle."
		DishPhotoCategory.PASTA ->
			"Twirled generously in a shallow pasta bowl with glossy sauce clinging to every strand, 45-degree angle."
		DishPhotoCategory.SALAD ->
			"Crisp vibrant textures tossed loosely in a wide shallow ceramic bowl, " +
				"overhead to 60-degree editorial angle."
		DishPhotoCategory.DESSERT ->
			"Plated neatly on a small handmade dessert plate with clean crumb or glossy finish, 45-degree angle."
		DishPhotoCategory.GENERAL ->
			"Plated generously in matte stoneware with fresh natural garnish, 45-degree editorial angle."
	}

	private fun containsAny(text: String, keywords: List<String>): Boolean =
		keywords.any { keyword ->
			Regex("""\b${Regex.escape(keyword)}\b""").containsMatchIn(text)
		}
}
