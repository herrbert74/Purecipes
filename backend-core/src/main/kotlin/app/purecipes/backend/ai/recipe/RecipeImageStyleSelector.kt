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
		"Bright crisp morning window light with gentle highlights and clean shadows",
		"Airy natural daylight from the side with soft delicate shadows",
		"Soft diffused daylight illuminating crisp textures and fresh colors",
	)

	private val warmEveningOptions = listOf(
		"Warm golden-hour side light with rich depth and appetizing contrast",
		"Moody directional late-afternoon window light with gentle shadows",
		"Natural diffused side daylight with warm highlights and rich tonal depth",
	)

	private val balancedDaylightOptions = listOf(
		"Natural diffused daylight from the side with gentle shadows",
		"Bright soft window light with crisp texture detail and natural color",
		"Warm late-morning side light with soft contrast and shallow depth of field",
	)

	private val elevatedAngles = listOf(
		"45-degree editorial angle",
		"high 60-degree three-quarter angle",
		"clean overhead flat-lay angle",
	)

	private val heroAngles = listOf(
		"45-degree editorial angle",
		"low 30-degree hero angle emphasizing height and texture",
		"intimate 45-degree three-quarter angle",
	)

	private val generalDishware = listOf(
		"speckled cream ceramic",
		"matte dark charcoal stoneware",
		"warm handmade stoneware",
		"classic white porcelain with a subtle organic rim",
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
