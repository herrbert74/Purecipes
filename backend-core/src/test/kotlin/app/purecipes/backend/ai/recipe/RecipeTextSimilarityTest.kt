package app.purecipes.backend.ai.recipe

import io.kotest.matchers.nulls.shouldBeNull
import io.kotest.matchers.nulls.shouldNotBeNull
import io.kotest.matchers.shouldBe
import kotlin.test.Test

class RecipeTextSimilarityTest {

	@Test
	fun `compareSteps returns null when generated or raw text is empty`() {
		RecipeTextSimilarity.compareSteps(null, listOf("Cook."), emptyList()).shouldBeNull()
		RecipeTextSimilarity.compareSteps(null, emptyList(), listOf("Cook.")).shouldBeNull()
	}

	@Test
	fun `compareSteps distinguishes high overlap copy from rewritten instructions`() {
		val raw = listOf(
			"Heat the olive oil in a large heavy pot over medium heat until shimmering and fragrant.",
			"Add the diced onions and cook slowly until translucent and lightly golden around the edges.",
		)
		val copied = RecipeTextSimilarity.compareSteps(
			rawInstructions = null,
			rawSteps = raw,
			generatedSteps = raw,
		).shouldNotBeNull()
		copied.ngramOverlapPercent shouldBe 100
		copied.tokenOverlapPercent shouldBe 100
		copied.level shouldBe SimilarityLevel.HIGH

		val rewritten = RecipeTextSimilarity.compareSteps(
			rawInstructions = null,
			rawSteps = raw,
			generatedSteps = listOf(
				"Warm oil in a saucepan, then gently soften the onion until sweet and translucent.",
			),
		).shouldNotBeNull()
		rewritten.ngramOverlapPercent shouldBe 0
		rewritten.level shouldBe SimilarityLevel.LOW
		rewritten.rawStepCount shouldBe 2
		rewritten.generatedStepCount shouldBe 1
	}
}
