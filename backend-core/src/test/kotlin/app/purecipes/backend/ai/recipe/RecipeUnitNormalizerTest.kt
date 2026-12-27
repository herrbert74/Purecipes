package app.purecipes.backend.ai.recipe

import io.kotest.matchers.shouldBe
import kotlin.test.Test

class RecipeUnitNormalizerTest {

	@Test
	fun `normalizes common long and punctuated units to short form`() {
		RecipeUnitNormalizer.normalize("2 tablespoons olive oil") shouldBe "2 tbsp olive oil"
		RecipeUnitNormalizer.normalize("1 Tbsp. butter") shouldBe "1 tbsp butter"
		RecipeUnitNormalizer.normalize("1/2 teaspoon salt") shouldBe "1/2 tsp salt"
		RecipeUnitNormalizer.normalize("1 (8-ounce) package cream cheese") shouldBe "1 (8 oz) package cream cheese"
		RecipeUnitNormalizer.normalize("4 ounces baby portobello mushrooms") shouldBe
			"4 oz baby portobello mushrooms"
		RecipeUnitNormalizer.normalize("1.5 pounds lean ground beef") shouldBe "1.5 lb lean ground beef"
		RecipeUnitNormalizer.normalize("2 tbsp (4g) fresh herbs") shouldBe "2 tbsp (4 g) fresh herbs"
		RecipeUnitNormalizer.normalize("250 grams flour") shouldBe "250 g flour"
		RecipeUnitNormalizer.normalize("100 millilitres warm water") shouldBe "100 ml warm water"
		RecipeUnitNormalizer.normalize("2 cups oats, 3 cloves garlic") shouldBe "2 cups oats, 3 cloves garlic"
	}
}
