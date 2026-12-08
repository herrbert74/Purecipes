package app.purecipes.recipepipeline.parse

import app.purecipes.backend.feature.nutrition.CachedParsedIngredientLine
import app.purecipes.backend.feature.nutrition.IngredientLineOverride
import io.kotest.matchers.shouldBe
import kotlin.test.Test

class ScrapedIngredientLinesBridgeTest {

	@Test
	fun `uses cached NLP parsed lines over legacy rules and expands alternatives`() {
		val bridge = ScrapedIngredientLinesBridge()
		val cached = mapOf(
			"1.4 L vegetable or chicken stock" to listOf(
				CachedParsedIngredientLine(
					rawText = "1.4 L vegetable or chicken stock",
					itemIndex = 0,
					kind = "ingredient",
					displayText = "1.4 L vegetable stock",
					requirement = "ALTERNATIVE",
					alternativeGroupKey = 1,
				),
				CachedParsedIngredientLine(
					rawText = "1.4 L vegetable or chicken stock",
					itemIndex = 1,
					kind = "ingredient",
					displayText = "1.4 L chicken stock",
					requirement = "ALTERNATIVE",
					alternativeGroupKey = 1,
				),
			),
			"Cook's Note: Use good stock" to listOf(
				CachedParsedIngredientLine(
					rawText = "Cook's Note: Use good stock",
					itemIndex = 0,
					kind = "note",
				),
			),
		)

		val result = bridge.processRecipeGroups(
			groups = listOf(
				ScrapedIngredientGroup(
					name = null,
					ingredients = listOf(
						ScrapedIngredientItem("1.4 L vegetable or chicken stock"),
						ScrapedIngredientItem("Cook's Note: Use good stock"),
					),
				),
			),
			context = ScrapedRecipeProcessingContext(parsedLinesByRawText = cached),
		)

		result shouldBe listOf(
			ScrapedIngredientGroup(
				name = null,
				ingredients = listOf(
					ScrapedIngredientItem(
						text = "1.4 L vegetable stock",
						requirement = "ALTERNATIVE",
						alternativeGroupKey = 1,
					),
					ScrapedIngredientItem(
						text = "1.4 L chicken stock",
						requirement = "ALTERNATIVE",
						alternativeGroupKey = 1,
					),
				),
			),
		)
	}

	@Test
	fun `line override takes precedence over cached NLP parse`() {
		val bridge = ScrapedIngredientLinesBridge()
		val raw = "For the sauce"
		val result = bridge.processRecipeGroups(
			groups = listOf(
				ScrapedIngredientGroup(
					name = null,
					ingredients = listOf(
						ScrapedIngredientItem(raw),
						ScrapedIngredientItem("2 tbsp olive oil"),
					),
				),
			),
			context = ScrapedRecipeProcessingContext(
				lineOverridesByRawText = mapOf(
					raw to IngredientLineOverride(
						sourceUrl = "https://example.com/recipe",
						rawText = raw,
						kind = "note",
					),
				),
				parsedLinesByRawText = mapOf(
					raw to listOf(
						CachedParsedIngredientLine(
							rawText = raw,
							kind = "ingredient",
							displayText = raw,
						),
					),
					"2 tbsp olive oil" to listOf(
						CachedParsedIngredientLine(
							rawText = "2 tbsp olive oil",
							kind = "ingredient",
							displayText = "2 tbsp olive oil",
						),
					),
				),
			),
		)

		result shouldBe listOf(
			ScrapedIngredientGroup(
				name = null,
				ingredients = listOf(ScrapedIngredientItem("2 tbsp olive oil")),
			),
		)
	}
}
