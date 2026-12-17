package app.purecipes.backend.ai.recipe

import app.purecipes.backend.db.RecipeDraftStatus
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.collections.shouldHaveSize
import io.kotest.matchers.shouldBe
import kotlin.test.Test

class RecipeGenerationValidatorTest {

	@Test
	fun `clean standardized recipe passes with zero warnings`() {
		val draft = sampleDraft(
			ingredients = listOf(
				DraftIngredientItem("500 g chicken breast"),
				DraftIngredientItem("2 tbsp olive oil"),
				DraftIngredientItem("2 cloves garlic, minced"),
				DraftIngredientItem("1 tsp butter", alternativeGroupKey = 1),
				DraftIngredientItem("1 tsp ghee", alternativeGroupKey = 1),
			),
		)
		val generated = StandardizedRecipeContent(
			title = "Garlic Pan-Seared Chicken",
			description = "Tender chicken breasts seared with aromatic garlic in olive oil.",
			steps = listOf(
				"Pat the chicken breast dry and season lightly.",
				"Warm the olive oil and butter in a skillet over medium-high heat.",
				"Sear the chicken with the garlic until cooked through and internal temperature reaches 74°C (165°F).",
			),
		)

		RecipeGenerationValidator.validate(draft, generated).shouldBeEmpty()
	}

	@Test
	fun `flags missing required and optional ingredients with appropriate severity`() {
		val draft = sampleDraft(
			ingredients = listOf(
				DraftIngredientItem("200 g spaghetti"),
				DraftIngredientItem("100 g parmesan"),
				DraftIngredientItem("1 bunch fresh basil", requirement = "OPTIONAL"),
			),
		)
		val generated = StandardizedRecipeContent(
			title = "Simple Spaghetti",
			description = "Classic pasta.",
			steps = listOf(
				"Boil the spaghetti in salted water until al dente, then drain and serve.",
			),
		)

		val warnings = RecipeGenerationValidator.validate(draft, generated)
		val missingWarnings = warnings.filter { it.category == RecipeValidationCategory.MISSING_INGREDIENT }
		missingWarnings shouldHaveSize 2
		missingWarnings.first { it.message.contains("parmesan") }.severity shouldBe RecipeValidationSeverity.ERROR
		missingWarnings.first { it.message.contains("basil") }.severity shouldBe RecipeValidationSeverity.WARNING
	}

	@Test
	fun `flags unsafe poultry internal temperature and missing seafood doneness cues`() {
		val poultryDraft = sampleDraft(
			ingredients = listOf(DraftIngredientItem("600 g chicken thighs")),
		)
		val unsafePoultry = StandardizedRecipeContent(
			title = "Roasted Chicken Thighs",
			description = "Juicy thighs.",
			steps = listOf("Roast the chicken thighs at 200°C until internal temperature reaches 60°C."),
		)
		val poultryWarnings = RecipeGenerationValidator.validate(poultryDraft, unsafePoultry)
		val safetyError = poultryWarnings.single { it.category == RecipeValidationCategory.FOOD_SAFETY }
		safetyError.severity shouldBe RecipeValidationSeverity.ERROR

		val seafoodDraft = sampleDraft(
			ingredients = listOf(DraftIngredientItem("2 salmon fillets")),
		)
		val vagueSeafood = StandardizedRecipeContent(
			title = "Baked Salmon",
			description = "Quick baked salmon.",
			steps = listOf("Place salmon fillets in a baking dish and bake briefly."),
		)
		val seafoodWarnings = RecipeGenerationValidator.validate(seafoodDraft, vagueSeafood)
		val seafoodWarning = seafoodWarnings.single { it.category == RecipeValidationCategory.FOOD_SAFETY }
		seafoodWarning.severity shouldBe RecipeValidationSeverity.WARNING

		val cevicheDraft = sampleDraft(
			rawTitle = "Citrus Salmon Ceviche",
			ingredients = listOf(DraftIngredientItem("300 g salmon fillets")),
		)
		val cevicheGenerated = StandardizedRecipeContent(
			title = "Citrus Salmon Ceviche",
			description = "Bright citrus-cured raw salmon.",
			steps = listOf("Dice the salmon and toss in lime juice, then chill for 15 minutes."),
		)
		RecipeGenerationValidator.validate(cevicheDraft, cevicheGenerated)
			.filter { it.category == RecipeValidationCategory.FOOD_SAFETY }
			.shouldBeEmpty()
	}

	@Test
	fun `flags residual publisher names and high raw text overlap`() {
		val copiedText = "Heat the olive oil in a large heavy pot over medium heat until shimmering and fragrant " +
			"then add the diced onions and cook slowly until translucent and lightly golden around the edges."
		val draft = sampleDraft(
			sourceUrl = "https://www.seriouseats.com/classic-soup",
			rawInstructions = copiedText,
			ingredients = listOf(
				DraftIngredientItem("2 tbsp olive oil"),
				DraftIngredientItem("1 onion, diced"),
			),
		)
		val generated = StandardizedRecipeContent(
			title = "Serious Eats Onion Base",
			description = "Inspired by Jamie Oliver.",
			steps = listOf(copiedText),
		)

		val warnings = RecipeGenerationValidator.validate(draft, generated)
		warnings.any { it.category == RecipeValidationCategory.PUBLISHER_OR_CELEBRITY } shouldBe true
		warnings.any { it.category == RecipeValidationCategory.RAW_TEXT_OVERLAP } shouldBe true
	}

	@Test
	fun `validates standardized ingredient count and matches steps against standardized names`() {
		val draft = sampleDraft(
			rawTitle = "Roasted Vegetables with California Walnuts",
			ingredients = listOf(
				DraftIngredientItem("4 ounces baby portabella mushrooms, halved"),
				DraftIngredientItem("1/2 cup California walnuts, coarsely chopped"),
				DraftIngredientItem("1/4 teaspoon sea salt"),
			),
		)
		val validGenerated = StandardizedRecipeContent(
			title = "Roasted Vegetables with Walnuts",
			description = "Tender-crisp roasted mushrooms finished with toasted walnuts.",
			ingredientGroups = listOf(
				DraftIngredientGroup(
					name = "",
					ingredients = listOf(
						DraftIngredientItem("4 ounces baby portobello mushrooms, halved"),
						DraftIngredientItem("1/2 cup walnuts, coarsely chopped"),
						DraftIngredientItem("1/4 teaspoon sea salt"),
					),
				),
			),
			steps = listOf(
				"Season the baby portobello mushrooms well and roast until browned.",
				"Scatter the chopped walnuts over the mushrooms and serve warm.",
			),
		)
		RecipeGenerationValidator.validate(draft, validGenerated).shouldBeEmpty()

		val droppedGenerated = validGenerated.copy(
			ingredientGroups = listOf(
				DraftIngredientGroup(
					name = "",
					ingredients = listOf(
						DraftIngredientItem("4 ounces baby portobello mushrooms, halved"),
					),
				),
			),
		)
		val mismatchWarnings = RecipeGenerationValidator.validate(draft, droppedGenerated)
			.filter { it.category == RecipeValidationCategory.INGREDIENT_MISMATCH }
		mismatchWarnings shouldHaveSize 1
		mismatchWarnings.single().severity shouldBe RecipeValidationSeverity.ERROR
	}

	private fun sampleDraft(
		rawTitle: String = "Test Recipe",
		sourceUrl: String? = "https://example.com/recipe",
		rawInstructions: String? = null,
		ingredients: List<DraftIngredientItem>,
	): RecipeDraftRecord = RecipeDraftRecord(
		id = 1,
		sourceUrl = sourceUrl,
		publishedRecipeId = null,
		status = RecipeDraftStatus.RAW,
		rawTitle = rawTitle,
		rawDescription = null,
		ingredientGroups = listOf(DraftIngredientGroup(name = "", ingredients = ingredients)),
		rawInstructions = rawInstructions,
		rawInstructionSteps = emptyList(),
		rawImageUrl = null,
		totalTime = null,
		prepTime = null,
		cookTime = null,
		yields = null,
		language = "en",
		cuisine = null,
		mealType = null,
		difficulty = null,
		cookingMethod = null,
		dietaryPreferences = emptyList(),
		tags = emptyList(),
		appliances = emptyList(),
		measurementSystem = null,
		generatedTitle = null,
		generatedDescription = null,
		generatedInstructionSteps = emptyList(),
		generatedImageUrl = null,
		validationWarnings = emptyList(),
		aiTextModel = null,
		aiImageModel = null,
	)
}
