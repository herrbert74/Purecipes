package app.purecipes.recipepipeline.parse

import app.purecipes.backend.feature.nutrition.ParsedIngredientLinesLoader
import io.kotest.matchers.collections.shouldHaveSize
import io.kotest.matchers.shouldBe
import java.nio.file.Files
import kotlin.io.path.writeText
import kotlin.test.Test

class ParseScrapedIngredientsToolTest {

	@Test
	fun `maps fractions, composite amounts, optional purpose, and confidence gating`() {
		val sampleJson = """
			{
			  "parser": "ingredient-parser-nlp",
			  "version": "2.10.0",
			  "results": [
			    {
			      "sentence": "175 g block fresh extra firm tofu, chopped into long strips",
			      "names": [{"text": "fresh extra firm tofu", "confidence": 0.9996, "starting_index": 3}],
			      "amounts": [
			        {"composite": false, "text": "1 block", "quantity": "1", "unit": "block", "confidence": 0.99},
			        {"composite": false, "text": "175 g", "quantity": "175", "unit": "g", "confidence": 0.99}
			      ],
			      "preparation": {"text": "chopped into long strips", "confidence": 0.98, "starting_index": 7},
			      "purpose": null,
			      "comment": null
			    },
			    {
			      "sentence": "6 large tomatoes, brunoise or small dice",
			      "names": [
			        {"text": "tomatoes", "confidence": 0.9896, "starting_index": 2},
			        {"text": "brunoise dice", "confidence": 0.5398, "starting_index": 4},
			        {"text": "small dice", "confidence": 0.5955, "starting_index": 6}
			      ],
			      "amounts": [{"composite": false, "text": "6", "quantity": "6", "unit": "", "confidence": 0.99}],
			      "preparation": null,
			      "purpose": null,
			      "comment": null
			    },
			    {
			      "sentence": "Toasted sesame oil, to prevent sticking",
			      "names": [{"text": "Toasted sesame oil", "confidence": 0.997, "starting_index": 0}],
			      "amounts": [],
			      "preparation": null,
			      "purpose": {"text": "to prevent sticking", "confidence": 0.99, "starting_index": 4},
			      "comment": null
			    },
			    {
			      "sentence": "1/4 cup raw sugar, pulverized",
			      "names": [{"text": "raw sugar", "confidence": 0.9999, "starting_index": 2}],
			      "amounts": [{"composite": false, "text": "1/4 cups", "quantity": "1/4", "unit": "cups", "confidence": 0.99}],
			      "preparation": {"text": "pulverized", "confidence": 0.99, "starting_index": 4},
			      "purpose": null,
			      "comment": null
			    },
			    {
			      "sentence": "1 tsp finely chopped seeded chipotle with 1/2 tsp adobo",
			      "names": [],
			      "amounts": [{"composite": false, "text": "1 tsp", "quantity": "1", "unit": "tsp", "confidence": 0.99}],
			      "preparation": null,
			      "purpose": null,
			      "comment": null
			    }
			  ]
			}
		""".trimIndent()

		val mapped = ParseScrapedIngredientsTool().mapBatchJsonOutput(sampleJson)

		val tofu = mapped["175 g block fresh extra firm tofu, chopped into long strips"]!!.single()
		tofu.quantity shouldBe "175"
		tofu.unit shouldBe "g"
		tofu.lookupName shouldBe "extra firm tofu"
		tofu.requirement shouldBe "REQUIRED"
		tofu.parserVersion shouldBe "ingredient-parser-nlp:2.10.0"

		val tomatoes = mapped["6 large tomatoes, brunoise or small dice"]!!
		tomatoes shouldHaveSize 1
		tomatoes.single().quantity shouldBe "6"
		tomatoes.single().unit shouldBe "piece"
		tomatoes.single().lookupName shouldBe "tomatoes"
		tomatoes.single().requirement shouldBe "REQUIRED"

		val sesame = mapped["Toasted sesame oil, to prevent sticking"]!!.single()
		sesame.requirement shouldBe "OPTIONAL"
		sesame.lookupName shouldBe "sesame oil"

		val sugar = mapped["1/4 cup raw sugar, pulverized"]!!.single()
		sugar.quantity shouldBe "0.25"
		sugar.unit shouldBe "cup"
		sugar.lookupName shouldBe "raw sugar"

		mapped.containsKey("1 tsp finely chopped seeded chipotle with 1/2 tsp adobo") shouldBe false
	}

	@Test
	fun `skips already cached lines when parsing directory`() {
		val tempDir = Files.createTempDirectory("parse-dir-test")
		val jsonDir = tempDir.resolve("recipes")
		Files.createDirectories(jsonDir)
		jsonDir.resolve("01650-sample.json").writeText(
			"""{"title":"Sample","ingredients":["2 tbsp olive oil","1 cup flour"]}""",
		)
		val outputPath = tempDir.resolve("parsed-lines.tsv")
		var invokedSentences: List<String> = emptyList()
		val tool = ParseScrapedIngredientsTool(
			pythonRunner = { sentences ->
				invokedSentences = sentences
				"""{"parser":"ingredient-parser-nlp","version":"2.10.0","results":[
					{"sentence":"2 tbsp olive oil","names":[{"text":"olive oil","confidence":0.99}],"amounts":[{"composite":false,"text":"2 tbsp","quantity":"2","unit":"tbsp","confidence":0.99}],"purpose":null,"comment":null},
					{"sentence":"1 cup flour","names":[{"text":"flour","confidence":0.99}],"amounts":[{"composite":false,"text":"1 cup","quantity":"1","unit":"cup","confidence":0.99}],"purpose":null,"comment":null}
				]}"""
			},
		)

		val first = tool.parseFromJsonDirectory(jsonDir = jsonDir, outputPath = outputPath)
		first.newlyParsedLines shouldBe 2
		first.skippedCachedLines shouldBe 0
		invokedSentences shouldBe listOf("2 tbsp olive oil", "1 cup flour")

		invokedSentences = emptyList()
		val second = tool.parseFromJsonDirectory(jsonDir = jsonDir, outputPath = outputPath)
		second.newlyParsedLines shouldBe 0
		second.skippedCachedLines shouldBe 2
		invokedSentences shouldBe emptyList()
		ParsedIngredientLinesLoader.loadParsedLines(outputPath).size shouldBe 2
	}

	@Test
	fun `prefers non-singular total amount and scales singular container sizes`() {
		val sampleJson = """
			{
			  "parser": "ingredient-parser-nlp",
			  "version": "2.10.0",
			  "results": [
			    {
			      "sentence": "⅓ 14-oz. package soft, medium, or firm tofu (about 4½ oz.), drained, diced",
			      "names": [
			        {"text": "soft tofu", "confidence": 0.937},
			        {"text": "medium tofu", "confidence": 0.8349},
			        {"text": "firm tofu", "confidence": 0.9218}
			      ],
			      "amounts": [
			        {"composite": false, "text": "⅓ packages", "quantity": "1/3", "unit": "packages", "singular": false, "approximate": false},
			        {"composite": false, "text": "14 oz", "quantity": "14", "unit": "oz", "singular": true, "approximate": false},
			        {"composite": false, "text": "4½ oz", "quantity": "9/2", "unit": "oz", "singular": false, "approximate": true}
			      ],
			      "purpose": null,
			      "comment": null
			    },
			    {
			      "sentence": "2 (14-oz.) cans diced tomatoes",
			      "names": [{"text": "diced tomatoes", "confidence": 0.99}],
			      "amounts": [
			        {"composite": false, "text": "2 cans", "quantity": "2", "unit": "cans", "singular": false, "approximate": false},
			        {"composite": false, "text": "14 oz", "quantity": "14", "unit": "oz", "singular": true, "approximate": false}
			      ],
			      "purpose": null,
			      "comment": null
			    }
			  ]
			}
		""".trimIndent()

		val mapped = ParseScrapedIngredientsTool().mapBatchJsonOutput(sampleJson)

		val tofu = mapped["⅓ 14-oz. package soft, medium, or firm tofu (about 4½ oz.), drained, diced"]!!
		tofu shouldHaveSize 3
		tofu.forEach { entry ->
			entry.quantity shouldBe "4.5"
			entry.unit shouldBe "oz"
		}

		val tomatoes = mapped["2 (14-oz.) cans diced tomatoes"]!!.single()
		tomatoes.quantity shouldBe "28"
		tomatoes.unit shouldBe "oz"
	}
}
