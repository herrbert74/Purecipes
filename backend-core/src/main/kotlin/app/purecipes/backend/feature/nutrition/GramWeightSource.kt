package app.purecipes.backend.feature.nutrition

import java.math.BigDecimal

data class ResolvedIngredientGrams(
	val grams: BigDecimal,
	val source: String,
)

object GramWeightSource {

	const val MASS = "mass"
	const val MEASURE = "measure"
	const val DENSITY = "density"
}
