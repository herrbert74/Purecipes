package app.purecipes.backend.feature.nutrition

import io.kotest.matchers.shouldBe
import java.math.BigDecimal
import java.nio.file.Files
import kotlin.test.Test

class ParsedIngredientLinesLoaderTest {

	@Test
	fun `roundtrip writes deterministic sorted TSV and loads back`() {
		val tempDir = Files.createTempDirectory("parsed-lines-test")
		val file = tempDir.resolve(ParsedIngredientLinesLoader.PARSED_LINES_FILE_NAME)
		val entries = mapOf(
			"2 tbsp pistachios, slivered" to listOf(
				CachedParsedIngredientLine(
					rawText = "2 tbsp pistachios, slivered",
					itemIndex = 0,
					kind = "ingredient",
					displayText = "2 tbsp pistachios, slivered",
					quantity = "2",
					unit = "tbsp",
					lookupName = "pistachios",
					requirement = "REQUIRED",
					confidence = "0.9979",
					parserVersion = "ingredient-parser-nlp:2.10.0",
				),
			),
			"1.4 L vegetable or chicken stock" to listOf(
				CachedParsedIngredientLine(
					rawText = "1.4 L vegetable or chicken stock",
					itemIndex = 0,
					kind = "ingredient",
					displayText = "vegetable stock",
					quantity = "1.4",
					unit = "l",
					lookupName = "vegetable stock",
					requirement = "ALTERNATIVE",
					alternativeGroupKey = 1,
					confidence = "0.9866",
					parserVersion = "ingredient-parser-nlp:2.10.0",
				),
				CachedParsedIngredientLine(
					rawText = "1.4 L vegetable or chicken stock",
					itemIndex = 1,
					kind = "ingredient",
					displayText = "chicken stock",
					quantity = "1.4",
					unit = "l",
					lookupName = "chicken stock",
					requirement = "ALTERNATIVE",
					alternativeGroupKey = 1,
					confidence = "0.9741",
					parserVersion = "ingredient-parser-nlp:2.10.0",
				),
			),
		)

		ParsedIngredientLinesLoader.writeParsedLines(file, entries)
		val loaded = ParsedIngredientLinesLoader.loadParsedLines(file)

		loaded.keys.toList() shouldBe listOf(
			"1.4 L vegetable or chicken stock",
			"2 tbsp pistachios, slivered",
		)
		loaded["2 tbsp pistachios, slivered"] shouldBe entries["2 tbsp pistachios, slivered"]
		loaded["1.4 L vegetable or chicken stock"] shouldBe entries["1.4 L vegetable or chicken stock"]
	}

	@Test
	fun `calculator applies line override over cached parse over legacy parser`() {
		val lookupIndex = NutritionLookupIndex(
			foodById = mapOf(
				1 to NutritionFoodRecord(
					id = 1,
					displayName = "Nuts, pistachio nuts, raw",
					normalizedName = "nuts pistachio nuts raw",
					nutrients = FdcNutrientsPer100g(
						calories = BigDecimal("560"),
						protein = BigDecimal("20"),
						carbohydrates = BigDecimal("27"),
						fat = BigDecimal("45"),
						fiber = BigDecimal("10"),
						sugar = BigDecimal("7"),
						sodium = BigDecimal("1"),
					),
				),
				2 to NutritionFoodRecord(
					id = 2,
					displayName = "Nuts, almonds",
					normalizedName = "nuts almonds",
					nutrients = FdcNutrientsPer100g(
						calories = BigDecimal("579"),
						protein = BigDecimal("21"),
						carbohydrates = BigDecimal("22"),
						fat = BigDecimal("50"),
						fiber = BigDecimal("12"),
						sugar = BigDecimal("4"),
						sodium = BigDecimal("1"),
					),
				),
			),
			foodIdByNormalizedAlias = mapOf(
				"pistachios" to 1,
				"almonds" to 2,
			),
			measuresByFoodId = emptyMap(),
		)

		val rawLine = "100 g mystery nuts, slivered"
		val sourceUrl = "https://example.com/recipe"
		val cachedParse = mapOf(
			rawLine to listOf(
				CachedParsedIngredientLine(
					rawText = rawLine,
					quantity = "100",
					unit = "g",
					lookupName = "pistachios",
				),
			),
		)
		val ingredientRow = RecipeIngredientRow(
			ingredientId = 10,
			rawText = rawLine,
			requirement = "REQUIRED",
			alternativeGroupKey = null,
			sourceUrl = sourceUrl,
		)

		val cachedResult = RecipeNutritionCalculator(
			lookupIndex = lookupIndex,
			parsedLines = cachedParse,
		).calculate(listOf(ingredientRow))
		cachedResult.ingredientResults.single().parsed.parsedName shouldBe "pistachios"
		cachedResult.totals?.calories shouldBe BigDecimal("560.00")

		val overrideResult = RecipeNutritionCalculator(
			lookupIndex = lookupIndex,
			lineOverrides = mapOf(
				IngredientLineOverrideKey(sourceUrl, rawLine) to IngredientLineOverride(
					sourceUrl = sourceUrl,
					rawText = rawLine,
					lookupName = "almonds",
				),
			),
			parsedLines = cachedParse,
		).calculate(listOf(ingredientRow))
		overrideResult.ingredientResults.single().parsed.parsedName shouldBe "almonds"
		overrideResult.totals?.calories shouldBe BigDecimal("579.00")
	}

	@Test
	fun `calculator ignores non-ingredient cached kinds`() {
		val lookupIndex = NutritionLookupIndex(
			foodById = emptyMap(),
			foodIdByNormalizedAlias = emptyMap(),
			measuresByFoodId = emptyMap(),
		)
		val rawLine = "Cook's Note: Use toasted sesame oil"
		val cachedParse = mapOf(
			rawLine to listOf(
				CachedParsedIngredientLine(
					rawText = rawLine,
					kind = "note",
				),
			),
		)
		val result = RecipeNutritionCalculator(
			lookupIndex = lookupIndex,
			parsedLines = cachedParse,
		).calculate(
			listOf(
				RecipeIngredientRow(
					ingredientId = 1,
					rawText = rawLine,
					requirement = "REQUIRED",
					alternativeGroupKey = null,
					sourceUrl = "https://example.com/note-recipe",
				),
			),
		)

		result.totals shouldBe null
		result.ingredientResults.single().parsed.isMeasurable shouldBe false
	}
}
