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
		RecipeImagePromptBuilder.classifyCategory("Mediterranean Quinoa Salad") shouldBe DishPhotoCategory.SALAD
		RecipeImagePromptBuilder.classifyCategory("Dark Chocolate Tart") shouldBe DishPhotoCategory.DESSERT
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
}
