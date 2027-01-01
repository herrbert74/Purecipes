package app.purecipes.backend.ai.recipe

import kotlin.math.abs

internal data class DishVisualStyle(
	val surfaceAndLinen: String,
	val lighting: String,
	val angle: String,
	val dishware: String,
)

internal object RecipeImageStyleSelector {

	private const val LIGHTING_SEED_OFFSET = 17
	private const val ANGLE_SEED_OFFSET = 31
	private const val DISHWARE_SEED_OFFSET = 53
	private const val SURFACE_SEED_OFFSET = 7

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
		"on a bare sun-warmed travertine table with no cloth",
		"on a classic red-and-white checkered bistro tablecloth",
		"on weathered outdoor wooden slats with a crumpled white paper napkin",
		"on honed light marble with a blue-striped tea towel",
		"on a rustic painted terracotta tabletop with a simple cork trivet",
	)

	private val asianSurfaces = listOf(
		"on a bare dark walnut tabletop with no cloth",
		"on matte dark slate with a plain folded brown paper napkin",
		"on a casual dark Formica diner-style table with wooden chopsticks resting beside the bowl",
		"on brushed dark oak with a woven bamboo placemat",
		"on speckled grey stone with a simple indigo cloth",
	)

	private val latinSouthernSurfaces = listOf(
		"on a weathered cedar picnic table with a plain brown paper napkin",
		"on a cheerful yellow-and-white gingham oilcloth",
		"on a bare rustic pine kitchen table with no cloth or runner",
		"on a warm terracotta-tiled counter with a crumpled white paper napkin",
		"on dark stained wood with a woven geometric runner",
	)

	private val morningDessertSurfaces = listOf(
		"on a bare pale marble countertop with no cloth",
		"on a light blue-and-white checkered kitchen tablecloth",
		"on bleached oak with a plain folded white paper napkin",
		"on a vintage pastel laminate table with a small stainless fork",
		"on cream terrazzo with a simple woven coaster",
		"on a warm wooden breakfast table with a crumpled cream linen napkin",
	)

	private val generalSurfaces = listOf(
		"on a bare worn oak kitchen table with no cloth",
		"on a classic red-and-white checkered tablecloth",
		"on a blue-and-white gingham tablecloth",
		"on a honed pale grey limestone counter with a plain folded white paper napkin",
		"on a bare dark walnut tabletop with no props",
		"on a speckled laminate home countertop with a crumpled brown paper napkin",
		"on a rustic butcher-block counter with a simple cork trivet",
		"on a vintage white-tiled kitchen table with a casual striped cloth",
		"on a warm matte wood table with a soft sage-green linen napkin",
		"on a cool concrete-look countertop with no cloth",
	)

	private val brightDaylightOptions = listOf(
		"Bright sunny morning window light with crisp, cheerful highlights",
		"Soft overcast daylight with even, natural tones",
		"Direct late-morning sunlight casting gentle dappled shadows across the table",
		"Slightly cool, bright natural daylight near a kitchen window",
	)

	private val warmEveningOptions = listOf(
		"Slightly dim, cozy evening kitchen light with warm ambient tones and soft shadows",
		"Golden-hour side light streaming across the table with gentle contrast",
		"Warm indoor dining-table lighting with relaxed, authentic shadow falloff",
		"Soft late-afternoon natural window light with rich, slightly moody warmth",
	)

	private val balancedDaylightOptions = listOf(
		"Bright natural daylight from the side with crisp everyday textures",
		"Slightly moody overcast afternoon light with muted, true-to-life color",
		"Warm indoor ambient kitchen light blended with soft window light",
		"Soft diffused morning light with relaxed, unedited contrast",
		"Gentle dappled sunlight filtering onto the tabletop",
	)

	private val elevatedAngles = listOf(
		"straight-down overhead flat-lay angle",
		"tight close-up macro crop focusing on textures",
		"casual 45-degree angle",
		"high three-quarter angle slightly off-center",
	)

	private val heroAngles = listOf(
		"tight close-up shot focusing on glaze, crumb, and texture",
		"low eye-level angle showing height and layers",
		"casual 45-degree angle",
		"straight-down overhead angle",
		"relaxed off-center three-quarter angle",
	)

	private val generalDishware = listOf(
		"everyday plain white porcelain",
		"speckled cream ceramic",
		"matte dark charcoal stoneware",
		"slightly rustic handmade stoneware",
		"glazed slate-blue ceramic",
		"vintage floral-rimmed plate",
		"simple chipped-look cream enamelware",
		"warm earthy terracotta ceramic",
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
			surfaceAndLinen = pickSurface(seed + SURFACE_SEED_OFFSET, normalizedCuisine, normalizedMealType, category),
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
