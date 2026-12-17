package app.purecipes.backend.ai.recipe

import app.purecipes.backend.db.RecipeDraftStatus
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import io.kotest.matchers.string.shouldNotContain
import kotlin.test.Test

class RecipeStepPromptBuilderTest {

	@Test
	fun `cleanDishTitle strips chef and publisher branding`() {
		RecipeStepPromptBuilder.cleanDishTitle("Jamie Oliver's Classic Roast Chicken") shouldBe "Classic Roast Chicken"
		RecipeStepPromptBuilder.cleanDishTitle("Paul Hollywood's Sourdough Boule") shouldBe "Sourdough Boule"
		RecipeStepPromptBuilder.cleanDishTitle("Tomato Soup - BBC Good Food") shouldBe "Tomato Soup"
	}

	@Test
	fun `buildFactualSkeletonPrompt includes ingredients temps and durations without raw headnotes`() {
		val draft = RecipeDraftRecord(
			id = 7,
			sourceUrl = "https://www.bbcgoodfood.com/recipes/roast-chicken",
			publishedRecipeId = 101,
			status = RecipeDraftStatus.RAW,
			rawTitle = "BBC Good Food Roast Chicken",
			rawDescription = "My grandmother loved making this on rainy Sundays in Yorkshire.",
			ingredientGroups = listOf(
				DraftIngredientGroup(
					name = "Main",
					ingredients = listOf(
						DraftIngredientItem("1.5 kg whole chicken"),
						DraftIngredientItem("2 tbsp olive oil"),
						DraftIngredientItem("1 lemon, halved", requirement = "OPTIONAL"),
					),
				),
			),
			rawInstructions = "Heat oven to 200°C. Roast for 1 hour 15 minutes until golden.",
			rawInstructionSteps = emptyList(),
			rawImageUrl = "https://example.com/chicken.jpg",
			totalTime = 90,
			prepTime = 15,
			cookTime = 75,
			yields = "4 servings",
			language = "en",
			cuisine = "British",
			mealType = "Dinner",
			difficulty = "Easy",
			cookingMethod = "Roast",
			dietaryPreferences = listOf("Gluten-Free"),
			tags = emptyList(),
			appliances = listOf("Oven"),
			measurementSystem = "METRIC",
			generatedTitle = null,
			generatedDescription = null,
			generatedInstructionSteps = emptyList(),
			generatedImageUrl = null,
			validationWarnings = emptyList(),
			aiTextModel = null,
			aiImageModel = null,
		)

		val prompt = RecipeStepPromptBuilder.buildFactualSkeletonPrompt(draft)

		prompt shouldContain "Dish name: Roast Chicken"
		prompt shouldContain "1.5 kg whole chicken"
		prompt shouldContain "2 tbsp olive oil"
		prompt shouldContain "1 lemon, halved (optional)"
		prompt shouldContain "200°C"
		prompt shouldContain "1 hour"
		prompt shouldContain "15 minutes"
		prompt shouldContain "Appliances: Oven"
		prompt shouldNotContain "grandmother"
		prompt shouldNotContain "BBC Good Food"
		prompt shouldContain "ingredientGroups"
		prompt shouldContain "imageBrief"

		val request = RecipeStepPromptBuilder.buildRequest(draft)
		request.systemInstruction shouldContain "Standardize every ingredient line"
		request.systemInstruction shouldContain "imageBrief"
		request.systemInstruction shouldContain "heroIngredients"
		request.responseSchema.toString() shouldContain "ingredientGroups"
		request.responseSchema.toString() shouldContain "imageBrief"
		request.responseSchema.toString() shouldContain "portionScale"
	}
}
