package app.purecipes.shared.ui.component.organism

import app.purecipes.shared.domain.model.MeasurementSystem
import kotlin.math.roundToLong

data class NutritionSodiumDisplay(
	val label: String,
	val value: String,
)

fun sodiumMgToSaltGrams(sodiumMg: Double): Double =
	sodiumMg.coerceAtLeast(0.0) * SODIUM_TO_SALT_FACTOR / MILLIGRAMS_PER_GRAM

fun formatSodiumForDisplay(
	sodiumMg: Double,
	measurementSystem: MeasurementSystem,
): NutritionSodiumDisplay {
	val sanitizedSodiumMg = sodiumMg.coerceAtLeast(0.0)
	return when (measurementSystem) {
		MeasurementSystem.METRIC -> NutritionSodiumDisplay(
			label = "Salt",
			value = "${formatSaltGrams(sodiumMgToSaltGrams(sanitizedSodiumMg))} g",
		)

		MeasurementSystem.IMPERIAL,
		MeasurementSystem.MIXED,
			-> NutritionSodiumDisplay(
			label = "Sodium",
			value = "${formatSodiumMg(sanitizedSodiumMg)} mg",
		)
	}
}

private fun formatSaltGrams(saltGrams: Double): String {
	val hundredths = (saltGrams * SALT_DISPLAY_SCALE).roundToLong()
	val whole = hundredths / SALT_DISPLAY_SCALE_LONG
	val fraction = hundredths % SALT_DISPLAY_SCALE_LONG
	return when {
		fraction == 0L -> whole.toString()
		fraction % TENTH_DIVISOR == 0L -> "$whole.${fraction / TENTH_DIVISOR}"
		fraction < TENTH_DIVISOR -> "$whole.0$fraction"
		else -> "$whole.$fraction"
	}
}

private fun formatSodiumMg(sodiumMg: Double): String {
	val tenths = (sodiumMg * SODIUM_DISPLAY_SCALE).roundToLong()
	val whole = tenths / SODIUM_DISPLAY_SCALE_LONG
	val fraction = tenths % SODIUM_DISPLAY_SCALE_LONG
	return if (fraction == 0L) {
		whole.toString()
	} else {
		"$whole.$fraction"
	}
}

private const val SODIUM_TO_SALT_FACTOR = 2.5
private const val MILLIGRAMS_PER_GRAM = 1000.0
private const val SALT_DISPLAY_SCALE = 100.0
private const val SALT_DISPLAY_SCALE_LONG = 100L
private const val SODIUM_DISPLAY_SCALE = 10.0
private const val SODIUM_DISPLAY_SCALE_LONG = 10L
private const val TENTH_DIVISOR = 10L
