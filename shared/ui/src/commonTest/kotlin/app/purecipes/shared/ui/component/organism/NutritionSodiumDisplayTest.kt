package app.purecipes.shared.ui.component.organism

import app.purecipes.shared.domain.model.MeasurementSystem
import io.kotest.matchers.doubles.plusOrMinus
import io.kotest.matchers.shouldBe
import kotlin.test.Test

class NutritionSodiumDisplayTest {

	@Test
	fun sodiumMgToSaltGramsConvertsUsingEuFactor() {
		sodiumMgToSaltGrams(0.0) shouldBe (0.0 plusOrMinus 1e-9)
		sodiumMgToSaltGrams(400.0) shouldBe (1.0 plusOrMinus 1e-9)
		sodiumMgToSaltGrams(500.0) shouldBe (1.25 plusOrMinus 1e-9)
		sodiumMgToSaltGrams(1000.0) shouldBe (2.5 plusOrMinus 1e-9)
	}

	@Test
	fun sodiumMgToSaltGramsClampsNegativeValuesToZero() {
		sodiumMgToSaltGrams(-50.0) shouldBe (0.0 plusOrMinus 1e-9)
	}

	@Test
	fun formatSodiumForDisplayShowsSaltInGramsForMetric() {
		formatSodiumForDisplay(0.0, MeasurementSystem.METRIC) shouldBe NutritionSodiumDisplay(
			label = "Salt",
			value = "0 g",
		)
		formatSodiumForDisplay(10.0, MeasurementSystem.METRIC) shouldBe NutritionSodiumDisplay(
			label = "Salt",
			value = "0.03 g",
		)
		formatSodiumForDisplay(40.0, MeasurementSystem.METRIC) shouldBe NutritionSodiumDisplay(
			label = "Salt",
			value = "0.1 g",
		)
		formatSodiumForDisplay(100.0, MeasurementSystem.METRIC) shouldBe NutritionSodiumDisplay(
			label = "Salt",
			value = "0.25 g",
		)
		formatSodiumForDisplay(400.0, MeasurementSystem.METRIC) shouldBe NutritionSodiumDisplay(
			label = "Salt",
			value = "1 g",
		)
		formatSodiumForDisplay(500.0, MeasurementSystem.METRIC) shouldBe NutritionSodiumDisplay(
			label = "Salt",
			value = "1.25 g",
		)
		formatSodiumForDisplay(1000.0, MeasurementSystem.METRIC) shouldBe NutritionSodiumDisplay(
			label = "Salt",
			value = "2.5 g",
		)
		formatSodiumForDisplay(1234.0, MeasurementSystem.METRIC) shouldBe NutritionSodiumDisplay(
			label = "Salt",
			value = "3.09 g",
		)
	}

	@Test
	fun formatSodiumForDisplayShowsSodiumInMilligramsForImperialAndMixed() {
		formatSodiumForDisplay(500.0, MeasurementSystem.IMPERIAL) shouldBe NutritionSodiumDisplay(
			label = "Sodium",
			value = "500 mg",
		)
		formatSodiumForDisplay(125.46, MeasurementSystem.IMPERIAL) shouldBe NutritionSodiumDisplay(
			label = "Sodium",
			value = "125.5 mg",
		)
		formatSodiumForDisplay(500.0, MeasurementSystem.MIXED) shouldBe NutritionSodiumDisplay(
			label = "Sodium",
			value = "500 mg",
		)
	}
}
