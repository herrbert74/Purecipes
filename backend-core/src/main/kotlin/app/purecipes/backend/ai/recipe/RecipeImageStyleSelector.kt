package app.purecipes.backend.ai.recipe

import kotlin.math.abs

internal data class DishVisualStyle(
	val surfaceAndLinen: String,
	val lighting: String,
	val angle: String,
	val dishware: String,
)

internal object RecipeImageStyleSelector {

	private const val LIGHTING_SEED_OFFSET = 1
	private const val ANGLE_SEED_OFFSET = 2
	private const val DISHWARE_SEED_OFFSET = 3

	private val mediterraneanCuisines = setOf(
		"italian", "greek", "mediterranean", "spanish", "french", "lebanese", "middle eastern", "turkish", "moroccan",
	)
	private val asianCuisines = setOf(
		"japanese", "chinese", "korean", "thai", "vietnamese", "indian", "asian", "indonesian", "malaysian",
	)
	private val latinSouthernCuisines = setOf(
		"mexican", "tex-mex", "latin", "southern", "cajun", "creole", "caribbean", "brazilian", "peruvian",
	)

	private val mediterraneanSurfaces = listOf(
		"on a sun-warmed travertine stone surface with a folded cream linen napkin",
		"on rustic pale timber with a textured terracotta-striped cloth",
		"on honed light marble with a relaxed off-white linen napkin",
	)

	private val asianSurfaces = listOf(
		"on a matte dark slate tabletop with a woven charcoal cloth",
		"on warm dark walnut wood with an indigo-dyed linen napkin",
		"on brushed dark oak with subtle wood grain and a natural woven placemat",
	)

	private val latinSouthernSurfaces = listOf(
		"on weathered warm cedar wood with a woven cotton runner",
		"on a warm terracotta-toned tabletop with a casual chambray napkin",
		"on rustic dark pine wood with a soft oatmeal cloth",
	)

	private val morningDessertSurfaces = listOf(
		"on a bright pale marble countertop with a soft striped linen napkin",
		"on light bleached oak with a crisp white waffle-weave cloth",
		"on a soft cream terrazzo surface with a pale sage linen napkin",
	)

	private val generalSurfaces = listOf(
		"on a warm light oak table with a relaxed oatmeal linen napkin",
		"on a honed pale grey limestone surface with a soft charcoal cloth",
		"on a rich dark walnut tabletop with a folded cream linen napkin",
		"on a matte cream ceramic-tile surface with a soft sage-green linen napkin",
		"on a rustic butcher-block wood table with a folded striped kitchen towel",
		"on a cool speckled terrazzo counter with subtle natural texture",
	)

	private val brightDaylightOptions = listOf(
		"Bright, even morning natural light from a nearby window with soft open shadows",
		"Soft overcast natural daylight with gentle highlights and no dark shadows",
		"Diffused natural daylight illuminating authentic everyday textures and natural colors",
	)

	private val warmEveningOptions = listOf(
		"Soft diffused natural window light from the side with gentle, lifted shadows",
		"Even natural late-afternoon daylight with warm tones and open, soft shadows",
		"Gentle indirect natural daylight with realistic color and soft shadows",
	)

	private val balancedDaylightOptions = listOf(
		"Even diffused natural daylight from a window with soft, open shadows",
		"Soft overcast daylight with realistic home-kitchen contrast and natural color",
		"Gentle late-morning natural daylight with soft edges and minimal shadows",
	)

	private val elevatedAngles = listOf(
		"casual 45-degree angle",
		"high three-quarter angle",
		"straight-down overhead angle",
	)

	private val heroAngles = listOf(
		"casual 45-degree angle",
		"slightly low 30-degree angle showing height and texture",
		"relaxed three-quarter angle",
	)

	private val generalDishware = listOf(
		"speckled cream ceramic",
		"matte dark charcoal stoneware",
		"warm handmade stoneware",
		"classic white porcelain",
		"glazed slate-blue ceramic",
	)

	fun select(
		dishTitle: String,
		category: DishPhotoCategory,
		mealType: String?,
		cuisine: String?,
	): DishVisualStyle {
		val seed = abs(dishTitle.trim().lowercase().hashCode())
		val normalizedCuisine = cuisine?.trim()?.lowercase().orEmpty()
		val normalizedMealType = mealType?.trim()?.lowercase().orEmpty()

		return DishVisualStyle(
			surfaceAndLinen = pickSurface(seed, normalizedCuisine, normalizedMealType, category),
			lighting = pickLighting(seed, normalizedMealType, category),
			angle = pickAngle(seed, category),
			dishware = pickDishware(seed, normalizedCuisine, category),
		)
	}

	private fun pickSurface(
		seed: Int,
		normalizedCuisine: String,
		normalizedMealType: String,
		category: DishPhotoCategory,
	): String = when {
		mediterraneanCuisines.any { normalizedCuisine.contains(it) } -> pick(mediterraneanSurfaces, seed)
		asianCuisines.any { normalizedCuisine.contains(it) } -> pick(asianSurfaces, seed)
		latinSouthernCuisines.any { normalizedCuisine.contains(it) } -> pick(latinSouthernSurfaces, seed)
		category == DishPhotoCategory.DESSERT ||
			normalizedMealType.contains("breakfast") ||
			normalizedMealType.contains("brunch") -> pick(morningDessertSurfaces, seed)

		else -> pick(generalSurfaces, seed)
	}

	private fun pickLighting(
		seed: Int,
		normalizedMealType: String,
		category: DishPhotoCategory,
	): String = when {
		normalizedMealType.contains("breakfast") ||
			normalizedMealType.contains("brunch") ||
			category == DishPhotoCategory.SALAD -> pick(brightDaylightOptions, seed + LIGHTING_SEED_OFFSET)

		normalizedMealType.contains("dinner") ||
			category == DishPhotoCategory.SOUP ||
			category == DishPhotoCategory.CURRY -> pick(warmEveningOptions, seed + LIGHTING_SEED_OFFSET)

		else -> pick(balancedDaylightOptions, seed + LIGHTING_SEED_OFFSET)
	}

	private fun pickAngle(seed: Int, category: DishPhotoCategory): String = when (category) {
		DishPhotoCategory.SALAD,
		DishPhotoCategory.FINGER_FOOD,
		DishPhotoCategory.PASTA,
			-> pick(elevatedAngles, seed + ANGLE_SEED_OFFSET)

		else -> pick(heroAngles, seed + ANGLE_SEED_OFFSET)
	}

	private fun pickDishware(
		seed: Int,
		normalizedCuisine: String,
		category: DishPhotoCategory,
	): String = when {
		asianCuisines.any { normalizedCuisine.contains(it) } ->
			pick(
				listOf("pale celadon ceramic", "matte dark charcoal stoneware", "hand-thrown speckled stoneware"),
				seed,
			)

		category == DishPhotoCategory.BREAD_SOURDOUGH ->
			pick(listOf("warm walnut wooden board", "rustic oak carving board"), seed)

		else -> pick(generalDishware, seed + DISHWARE_SEED_OFFSET)
	}

	private fun pick(options: List<String>, seed: Int): String = options[abs(seed) % options.size]
}
