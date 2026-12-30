package app.purecipes.backend.ai.recipe

import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import io.kotest.matchers.string.shouldNotContain
import kotlin.test.Test

class RecipeImagePromptBuilderTest {

	@Test
	fun `classifyCategory identifies core calibration dish categories`() {
		RecipeImagePromptBuilder.classifyCategory("Roasted Tomato Soup") shouldBe DishPhotoCategory.SOUP
		RecipeImagePromptBuilder.classifyCategory("Country Sourdough Boule") shouldBe DishPhotoCategory.BREAD_SOURDOUGH
		RecipeImagePromptBuilder.classifyCategory("Chickpea Tikka Masala") shouldBe DishPhotoCategory.CURRY
		RecipeImagePromptBuilder.classifyCategory("Lemon Garlic Spaghetti") shouldBe DishPhotoCategory.PASTA
		RecipeImagePromptBuilder.classifyCategory("World's Best Lasagna") shouldBe DishPhotoCategory.GENERAL
		RecipeImagePromptBuilder.classifyCategory("Crustless Zucchini and Feta Pie") shouldBe DishPhotoCategory.GENERAL
		RecipeImagePromptBuilder.classifyCategory("Mediterranean Quinoa Salad") shouldBe DishPhotoCategory.SALAD
		RecipeImagePromptBuilder.classifyCategory("Dark Chocolate Tart") shouldBe DishPhotoCategory.DESSERT
		RecipeImagePromptBuilder.classifyCategory("Caramel Apple Loaf Cake") shouldBe DishPhotoCategory.DESSERT
		RecipeImagePromptBuilder.classifyCategory("Spicy Ramen-Stuffed Jalapenos", mealType = "DINNER") shouldBe
			DishPhotoCategory.FINGER_FOOD
		RecipeImagePromptBuilder.classifyCategory("Homemade Bagels", mealType = "SNACK") shouldBe
			DishPhotoCategory.BREAD_SOURDOUGH
		RecipeImagePromptBuilder.classifyCategory("Cheese Crackers", mealType = "SNACK") shouldBe
			DishPhotoCategory.FINGER_FOOD
		RecipeImagePromptBuilder.classifyCategory("Lamb Shawarma") shouldBe DishPhotoCategory.HANDHELD
		RecipeImagePromptBuilder.classifyCategory("Better Peanut Butter Sandwich") shouldBe DishPhotoCategory.HANDHELD
		RecipeImagePromptBuilder.classifyCategory("Herb Roasted Chicken") shouldBe DishPhotoCategory.GENERAL
	}

	@Test
	fun `extractVisualIngredients filters non-visual pantry basics`() {
		val visual = RecipeImagePromptBuilder.extractVisualIngredients(
			listOf(
				"500 g ripe tomatoes",
				"1 tsp kosher salt",
				"2 tbsp olive oil",
				"1 bunch fresh basil",
				"200 ml water",
				"100 g burrata",
			),
		)

		visual shouldContainExactly listOf("ripe tomatoes", "fresh basil", "burrata")
	}

	@Test
	fun `extractVisualIngredients retains late-list hero ingredients like jalapenos and bacon`() {
		val visual = RecipeImagePromptBuilder.extractVisualIngredients(
			ingredientLines = listOf(
				"1 (3 ounce) package cooked ramen noodles",
				"1 (8 ounce) package cream cheese, softened",
				"1 cup shredded mozzarella cheese",
				"1 tablespoon ginger paste",
				"1 tablespoon garlic paste",
				"2 teaspoons red pepper flakes",
				"1 teaspoon salt",
				"14 jalapeno peppers",
				"1 (16 ounce) package bacon, or as needed",
			),
			dishTitle = "Spicy Ramen-Stuffed Jalapenos",
		)

		visual.any { it.contains("jalapeno", ignoreCase = true) } shouldBe true
		visual.any { it.contains("bacon", ignoreCase = true) } shouldBe true
		visual.any { it.contains("ramen", ignoreCase = true) } shouldBe true
		visual.none { it.contains("ginger paste", ignoreCase = true) } shouldBe true
	}

	@Test
	fun `buildPrompt uses cleaned title visual ingredients and house style`() {
		val prompt = RecipeImagePromptBuilder.buildPrompt(
			dishTitle = "Jamie Oliver's Roasted Tomato Soup",
			ingredientLines = listOf("500 g tomatoes", "1 tsp salt", "1 bunch fresh basil", "2 tbsp cream"),
			cuisine = "Italian",
		)

		prompt shouldContain "Roasted Tomato Soup (Italian style)"
		prompt shouldContain "tomatoes"
		prompt shouldContain "fresh basil"
		prompt shouldContain "cream"
		prompt shouldContain "No text, no watermarks"
		prompt shouldNotContain "Jamie Oliver"
	}

	@Test
	fun `buildPrompt incorporates RecipeImageBrief hero ingredients plating notes and portion scale`() {
		val prompt = RecipeImagePromptBuilder.buildPrompt(
			dishTitle = "Spicy Ramen-Stuffed Jalapenos",
			ingredientLines = listOf("14 jalapeno peppers", "1 package bacon"),
			category = DishPhotoCategory.FINGER_FOOD,
			imageBrief = RecipeImageBrief(
				heroIngredients = listOf(
					"roasted green jalapeño halves",
					"crispy smoky bacon wrap",
					"bubbling melted mozzarella and ramen filling",
				),
				platingNotes = "Arranged in a single neat row on a matte stoneware platter with toasted chili flakes",
				portionScale = "6 bite-sized stuffed jalapeño halves at true handheld appetizer scale",
			),
		)

		prompt shouldContain "crispy smoky bacon wrap"
		prompt shouldContain "bubbling melted mozzarella and ramen filling"
		prompt shouldContain "Arranged in a single neat row on a matte stoneware platter"
		prompt shouldContain "Realistic scale and portion: 6 bite-sized stuffed jalapeño halves"
		prompt shouldNotContain "serving platter in"
		prompt shouldContain "single serving vessel"
		prompt shouldContain "no raw or uncooked ingredients"
	}

	@Test
	fun `buildPrompt omits conflicting category vessel when platingNotes is provided`() {
		val prompt = RecipeImagePromptBuilder.buildPrompt(
			dishTitle = "Homemade Bagels",
			ingredientLines = listOf("3 cups bread flour", "1 tbsp sesame seeds"),
			category = DishPhotoCategory.BREAD_SOURDOUGH,
			mealType = "SNACK",
			imageBrief = RecipeImageBrief(
				heroIngredients = listOf("plump chewy golden-brown bagel crust", "sesame seeds"),
				platingNotes = "A single bagel sliced horizontally rests on a small white ceramic plate",
				portionScale = "1 whole bagel sliced in half on a small plate",
			),
		)

		prompt shouldContain "A single bagel sliced horizontally rests on a small white ceramic plate"
		prompt shouldNotContain "wooden board"
		prompt shouldNotContain "loaf scale"
		prompt shouldNotContain "bite-sized portions"
	}

	@Test
	fun `buildPrompt varies surface lighting dishware and angle across cuisines and meal types`() {
		val breakfastStyle = RecipeImageStyleSelector.select(
			dishTitle = "Egg Bake with Sausage, Bacon, and Veggies",
			category = DishPhotoCategory.GENERAL,
			mealType = "BREAKFAST",
			cuisine = null,
		)
		val italianDinnerStyle = RecipeImageStyleSelector.select(
			dishTitle = "World's Best Lasagna",
			category = DishPhotoCategory.PASTA,
			mealType = "DINNER",
			cuisine = "Italian",
		)
		val thaiCurryStyle = RecipeImageStyleSelector.select(
			dishTitle = "Green Chickpea Curry",
			category = DishPhotoCategory.CURRY,
			mealType = "DINNER",
			cuisine = "Thai",
		)

		val surfaces = setOf(
			breakfastStyle.surfaceAndLinen,
			italianDinnerStyle.surfaceAndLinen,
			thaiCurryStyle.surfaceAndLinen,
		)
		surfaces.size shouldBe 3
		(breakfastStyle.lighting != italianDinnerStyle.lighting) shouldBe true
	}

	@Test
	fun `buildPrompt cleans noisy ingredients avoids pasta twirling on lasagna and deduplicates cuisine`() {
		val lasagnaPrompt = RecipeImagePromptBuilder.buildPrompt(
			dishTitle = "World's Best Lasagna",
			ingredientLines = listOf(
				"1 pound sweet Italian sausage",
				"1 teaspoon salt, divided, or to taste",
				"1 tablespoon olive oil, divided",
				"12 lasagna noodles",
				"16 ounces ricotta cheese",
			),
			cuisine = "Italian Inspired,Italian",
		)

		lasagnaPrompt shouldContain "(Italian style)"
		lasagnaPrompt shouldNotContain "Italian Inspired,Italian"
		lasagnaPrompt shouldNotContain "Twirled"
		lasagnaPrompt shouldNotContain "strand"
		lasagnaPrompt shouldContain "A neat slice served on a plate"
		lasagnaPrompt shouldNotContain "divided"
		lasagnaPrompt shouldNotContain "to taste"

		val walnutPrompt = RecipeImagePromptBuilder.buildPrompt(
			dishTitle = "Toasted Walnuts",
			ingredientLines = listOf("1/4 cup California walnuts"),
			category = DishPhotoCategory.FINGER_FOOD,
		)
		walnutPrompt shouldNotContain "fillings"

		val jalapenoPrompt = RecipeImagePromptBuilder.buildPrompt(
			dishTitle = "Spicy Ramen-Stuffed Jalapenos",
			ingredientLines = listOf(
				"1 (8 ounce) package cream cheese, softened",
				"14 jalapeno peppers",
				"1 (16 ounce) package bacon, or as needed",
			),
			category = DishPhotoCategory.FINGER_FOOD,
		)
		jalapenoPrompt shouldNotContain "or as needed"
		jalapenoPrompt shouldNotContain "softened"
	}
}
