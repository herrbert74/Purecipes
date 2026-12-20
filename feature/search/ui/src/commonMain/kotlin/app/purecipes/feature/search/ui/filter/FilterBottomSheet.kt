package app.purecipes.feature.search.ui.filter

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.tooling.preview.Devices
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.purecipes.feature.analytics.domain.model.AnalyticsPremiumFeature
import app.purecipes.shared.domain.model.Appliance
import app.purecipes.shared.domain.model.CalorieRange
import app.purecipes.shared.domain.model.CookingMethod
import app.purecipes.shared.domain.model.CookingTimeRange
import app.purecipes.shared.domain.model.Cuisine
import app.purecipes.shared.domain.model.DietaryPreference
import app.purecipes.shared.domain.model.DifficultyLevel
import app.purecipes.shared.domain.model.IngredientMatchResponse
import app.purecipes.shared.domain.model.MealType
import app.purecipes.shared.domain.model.NutritionFilter
import app.purecipes.shared.domain.model.SearchFilters
import app.purecipes.shared.ui.component.atom.PurecipesButton
import app.purecipes.shared.ui.component.atom.VerticalScrollbar
import app.purecipes.shared.ui.icon.appliance.icon
import app.purecipes.shared.ui.theme.PurecipesTheme
import com.mohamedrejeb.calf.ui.sheet.AdaptiveBottomSheet
import com.mohamedrejeb.calf.ui.sheet.rememberAdaptiveSheetState
import kotlinx.collections.immutable.ImmutableSet
import kotlinx.collections.immutable.persistentSetOf
import kotlinx.collections.immutable.toImmutableList
import kotlinx.collections.immutable.toImmutableSet

private const val FILTER_TAB_CONTENT_SMALL_SCREEN_HEIGHT_DP = 720
private const val FILTER_TAB_CONTENT_HEIGHT_FRACTION_LARGE = 0.8f
private const val FILTER_TAB_CONTENT_HEIGHT_FRACTION_SMALL = 0.9f

internal const val FILTER_BOTTOM_SHEET_SIGN_IN_PROMPT_TITLE_TAG = "filterBottomSheetSignInPromptTitle"
internal const val FILTER_BOTTOM_SHEET_GO_TO_ACCOUNT_BUTTON_TAG = "filterBottomSheetGoToAccountButton"
internal const val FILTER_BOTTOM_SHEET_PANTRY_TAB_TAG = "filterBottomSheetPantryTab"
internal const val FILTER_BOTTOM_SHEET_RECIPE_FILTERS_TAB_TAG = "filterBottomSheetRecipeFiltersTab"
internal const val FILTER_BOTTOM_SHEET_PANTRY_INTRO_TAG = "filterBottomSheetPantryIntro"
internal const val FILTER_BOTTOM_SHEET_RECIPE_FILTERS_INTRO_TAG = "filterBottomSheetRecipeFiltersIntro"
internal const val FILTER_BOTTOM_SHEET_SCROLL_TAG = "filterBottomSheetScroll"

@Composable
internal fun FilterBottomSheet(
	filters: SearchFilters,
	isSignedIn: Boolean,
	pantryIngredients: ImmutableSet<String>,
	excludedIngredients: ImmutableSet<String>,
	customPantryIngredients: ImmutableSet<String>,
	keyIngredients: ImmutableSet<String>,
	ingredientMatchPreview: IngredientMatchResponse?,
	isIngredientMatchLoading: Boolean,
	onDismiss: () -> Unit,
	onFiltersChange: (SearchFilters) -> Unit,
	onKeyIngredientsChange: (Set<String>) -> Unit,
	onIngredientSelectionChange: (pantryIngredients: Set<String>, excludedIngredients: Set<String>) -> Unit,
	onCustomIngredientToggle: (String) -> Unit,
	onRemoveCustomIngredient: (String) -> Unit,
	onAddIngredientQueryChange: (String) -> Unit,
	onAddIngredient: (String) -> Unit,
	onClearIngredientMatchPreview: () -> Unit,
	onRequestLogIn: () -> Unit,
	selectedTab: FilterTab = FilterTab.Pantry,
	onSelectedTabChange: (FilterTab) -> Unit = {},
	isPremium: Boolean = false,
	onOpenPaywall: (String) -> Unit = {},
) {
	AdaptiveBottomSheet(
		onDismissRequest = onDismiss,
		adaptiveSheetState = rememberAdaptiveSheetState(skipPartiallyExpanded = true),
	) {
		FilterBottomSheetContent(
			filters = filters,
			isSignedIn = isSignedIn,
			pantryIngredients = pantryIngredients,
			excludedIngredients = excludedIngredients,
			customPantryIngredients = customPantryIngredients,
			keyIngredients = keyIngredients,
			ingredientMatchPreview = ingredientMatchPreview,
			isIngredientMatchLoading = isIngredientMatchLoading,
			onFiltersChange = onFiltersChange,
			onKeyIngredientsChange = onKeyIngredientsChange,
			onIngredientSelectionChange = onIngredientSelectionChange,
			onCustomIngredientToggle = onCustomIngredientToggle,
			onRemoveCustomIngredient = onRemoveCustomIngredient,
			onAddIngredientQueryChange = onAddIngredientQueryChange,
			onAddIngredient = onAddIngredient,
			onClearIngredientMatchPreview = onClearIngredientMatchPreview,
			onRequestLogIn = onRequestLogIn,
			selectedTab = selectedTab,
			onSelectedTabChange = onSelectedTabChange,
			isPremium = isPremium,
			onOpenPaywall = onOpenPaywall,
		)
	}
}

@Composable
private fun FilterBottomSheetContent(
	filters: SearchFilters,
	isSignedIn: Boolean,
	pantryIngredients: ImmutableSet<String>,
	excludedIngredients: ImmutableSet<String>,
	customPantryIngredients: ImmutableSet<String>,
	keyIngredients: ImmutableSet<String>,
	ingredientMatchPreview: IngredientMatchResponse?,
	isIngredientMatchLoading: Boolean,
	onFiltersChange: (SearchFilters) -> Unit,
	onKeyIngredientsChange: (Set<String>) -> Unit,
	onIngredientSelectionChange: (pantryIngredients: Set<String>, excludedIngredients: Set<String>) -> Unit,
	onCustomIngredientToggle: (String) -> Unit,
	onRemoveCustomIngredient: (String) -> Unit,
	onAddIngredientQueryChange: (String) -> Unit,
	onAddIngredient: (String) -> Unit,
	onClearIngredientMatchPreview: () -> Unit,
	onRequestLogIn: () -> Unit,
	selectedTab: FilterTab,
	onSelectedTabChange: (FilterTab) -> Unit,
	isPremium: Boolean,
	onOpenPaywall: (String) -> Unit,
) {
	if (!isSignedIn) {
		FilterLoginRequiredContent(onRequestLogIn = onRequestLogIn)
	} else {
		BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
			val sheetHeightFraction = if (maxHeight < FILTER_TAB_CONTENT_SMALL_SCREEN_HEIGHT_DP.dp) {
				FILTER_TAB_CONTENT_HEIGHT_FRACTION_SMALL
			} else {
				FILTER_TAB_CONTENT_HEIGHT_FRACTION_LARGE
			}
			val sheetHeightModifier = if (maxHeight != Dp.Infinity) {
				Modifier.height(maxHeight * sheetHeightFraction)
			} else {
				Modifier
			}
			Column(
				modifier = Modifier
					.fillMaxWidth()
					.then(sheetHeightModifier),
			) {
				PrimaryTabRow(selectedTabIndex = selectedTab.ordinal) {
					Tab(
						selected = selectedTab == FilterTab.Pantry,
						onClick = { onSelectedTabChange(FilterTab.Pantry) },
						modifier = Modifier.testTag(FILTER_BOTTOM_SHEET_PANTRY_TAB_TAG),
						text = { Text(text = "Pantry") },
					)
					Tab(
						selected = selectedTab == FilterTab.RecipeFilters,
						onClick = { onSelectedTabChange(FilterTab.RecipeFilters) },
						modifier = Modifier.testTag(FILTER_BOTTOM_SHEET_RECIPE_FILTERS_TAB_TAG),
						text = { Text(text = "Recipe filters") },
					)
				}
				Box(
					modifier = Modifier
						.fillMaxWidth()
						.weight(1f),
				) {
					when (selectedTab) {
						FilterTab.Pantry -> PantryFilterTabContent(
							pantryIngredients = pantryIngredients,
							excludedIngredients = excludedIngredients,
							customPantryIngredients = customPantryIngredients,
							ingredientMatchPreview = ingredientMatchPreview,
							isIngredientMatchLoading = isIngredientMatchLoading,
							onIngredientSelectionChange = onIngredientSelectionChange,
							onCustomIngredientToggle = onCustomIngredientToggle,
							onRemoveCustomIngredient = onRemoveCustomIngredient,
							onAddIngredientQueryChange = onAddIngredientQueryChange,
							onAddIngredient = onAddIngredient,
							onClearIngredientMatchPreview = onClearIngredientMatchPreview,
						)

						FilterTab.RecipeFilters -> RecipeFiltersTabContent(
							filters = filters,
							keyIngredients = keyIngredients,
							pantryIngredients = pantryIngredients,
							isPremium = isPremium,
							onFiltersChange = onFiltersChange,
							onKeyIngredientsChange = onKeyIngredientsChange,
							onGoToPantry = { onSelectedTabChange(FilterTab.Pantry) },
							onOpenPaywall = onOpenPaywall,
						)
					}
				}
			}
		}
	}
}

@Composable
private fun PantryFilterTabContent(
	pantryIngredients: ImmutableSet<String>,
	excludedIngredients: ImmutableSet<String>,
	customPantryIngredients: ImmutableSet<String>,
	ingredientMatchPreview: IngredientMatchResponse?,
	isIngredientMatchLoading: Boolean,
	onIngredientSelectionChange: (pantryIngredients: Set<String>, excludedIngredients: Set<String>) -> Unit,
	onCustomIngredientToggle: (String) -> Unit,
	onRemoveCustomIngredient: (String) -> Unit,
	onAddIngredientQueryChange: (String) -> Unit,
	onAddIngredient: (String) -> Unit,
	onClearIngredientMatchPreview: () -> Unit,
) {
	FilterScrollableColumn {
		item {
			Text(
				text = "Tap an ingredient to mark it as in your pantry. Tap again to exclude it from " +
					"search results. Tap a third time to clear the selection. Red chips exclude recipes " +
					"that contain that ingredient.",
				style = PurecipesTheme.typography.bodyMedium,
				modifier = Modifier
					.testTag(FILTER_BOTTOM_SHEET_PANTRY_INTRO_TAG)
					.padding(
						start = PurecipesTheme.space.m,
						end = PurecipesTheme.space.m,
						top = PurecipesTheme.space.s,
					),
			)
		}
		item {
			IngredientFilterLegend(
				modifier = Modifier.padding(
					top = PurecipesTheme.space.s,
					bottom = PurecipesTheme.space.xs,
				),
			)
		}
		item {
			IngredientFilterSection(
				pantryIngredients = pantryIngredients,
				excludedIngredients = excludedIngredients,
				onSelectionChange = onIngredientSelectionChange,
			)
		}
		item {
			YourIngredientsSection(
				customPantryIngredients = customPantryIngredients,
				pantryIngredients = pantryIngredients,
				excludedIngredients = excludedIngredients,
				ingredientMatchPreview = ingredientMatchPreview,
				isIngredientMatchLoading = isIngredientMatchLoading,
				onCustomIngredientToggle = onCustomIngredientToggle,
				onRemoveCustomIngredient = onRemoveCustomIngredient,
				onAddIngredientQueryChange = onAddIngredientQueryChange,
				onAddIngredient = onAddIngredient,
				onClearIngredientMatchPreview = onClearIngredientMatchPreview,
			)
		}
	}
}

@Composable
private fun RecipeFiltersTabContent(
	filters: SearchFilters,
	keyIngredients: ImmutableSet<String>,
	pantryIngredients: ImmutableSet<String>,
	isPremium: Boolean,
	onFiltersChange: (SearchFilters) -> Unit,
	onKeyIngredientsChange: (Set<String>) -> Unit,
	onGoToPantry: () -> Unit,
	onOpenPaywall: (String) -> Unit,
) {
	FilterScrollableColumn {
		item {
			Text(
				text = "With the filters below you can get a more tailored result.",
				style = PurecipesTheme.typography.bodyMedium,
				modifier = Modifier
					.testTag(FILTER_BOTTOM_SHEET_RECIPE_FILTERS_INTRO_TAG)
					.padding(
						start = PurecipesTheme.space.m,
						end = PurecipesTheme.space.m,
						top = PurecipesTheme.space.s,
					),
			)
		}
		item {
			KeyIngredientsSection(
				keyIngredients = keyIngredients,
				pantryIngredients = pantryIngredients,
				onKeyIngredientsChange = onKeyIngredientsChange,
				onGoToPantry = onGoToPantry,
				isLocked = !isPremium,
				onLockedClick = { onOpenPaywall(AnalyticsPremiumFeature.KEY_INGREDIENTS) },
			)
		}
		item {
			FilterChipSection(
				title = "Dietary Preferences",
				items = DietaryPreference.entries.toImmutableList(),
				selected = filters.dietaryPreferences.toImmutableSet(),
				itemLabel = { it.displayName },
				onSelectionChange = { onFiltersChange(filters.copy(dietaryPreferences = it)) },
			)
		}
		item {
			FilterChipSection(
				title = "Cuisine",
				items = Cuisine.entries.toImmutableList(),
				selected = filters.cuisines.toImmutableSet(),
				itemLabel = { it.displayName },
				onSelectionChange = { onFiltersChange(filters.copy(cuisines = it)) },
			)
		}
		item {
			FilterChipSection(
				title = "Meal Type",
				items = MealType.entries.toImmutableList(),
				selected = filters.mealTypes.toImmutableSet(),
				itemLabel = { it.displayName },
				onSelectionChange = { onFiltersChange(filters.copy(mealTypes = it)) },
			)
		}
		item {
			FilterChipSection(
				title = "Cooking Time",
				items = CookingTimeRange.entries.toImmutableList(),
				selected = filters.cookingTimeRanges.toImmutableSet(),
				itemLabel = { it.displayName },
				onSelectionChange = { onFiltersChange(filters.copy(cookingTimeRanges = it)) },
			)
		}
		item {
			FilterChipSection(
				title = "Difficulty Level",
				items = DifficultyLevel.entries.toImmutableList(),
				selected = filters.difficultyLevels.toImmutableSet(),
				itemLabel = { it.displayName },
				onSelectionChange = { onFiltersChange(filters.copy(difficultyLevels = it)) },
			)
		}
		item {
			FilterChipSection(
				title = "Cooking Method",
				items = CookingMethod.entries.toImmutableList(),
				selected = filters.cookingMethods.toImmutableSet(),
				itemLabel = { it.displayName },
				onSelectionChange = { onFiltersChange(filters.copy(cookingMethods = it)) },
			)
		}
		item {
			FilterChipSection(
				title = "Appliances",
				items = Appliance.entries.toImmutableList(),
				selected = filters.appliances.toImmutableSet(),
				itemLabel = { it.displayName },
				leadingIcon = { appliance ->
					Icon(
						imageVector = appliance.icon,
						contentDescription = null,
						modifier = Modifier.size(FilterChipDefaults.IconSize),
					)
				},
				onSelectionChange = { onFiltersChange(filters.copy(appliances = it)) },
			)
		}
		item {
			FilterChipSection(
				title = "Calorie Range",
				items = CalorieRange.entries.toImmutableList(),
				selected = filters.calorieRanges.toImmutableSet(),
				itemLabel = { it.displayName },
				onSelectionChange = { onFiltersChange(filters.copy(calorieRanges = it)) },
				isLocked = !isPremium,
				onLockedClick = { onOpenPaywall(AnalyticsPremiumFeature.CALORIE_FILTER) },
			)
		}
		item {
			FilterChipSection(
				title = "Nutrition",
				items = NutritionFilter.entries.toImmutableList(),
				selected = filters.nutritionFilters.toImmutableSet(),
				itemLabel = { it.displayName },
				onSelectionChange = { onFiltersChange(filters.copy(nutritionFilters = it)) },
				isLocked = !isPremium,
				onLockedClick = { onOpenPaywall(AnalyticsPremiumFeature.NUTRITION_FILTER) },
			)
		}
	}
}

@Composable
private fun FilterScrollableColumn(
	content: LazyListScope.() -> Unit,
) {
	val scrollState = rememberLazyListState()
	Box(modifier = Modifier.fillMaxSize()) {
		LazyColumn(
			modifier = Modifier
				.fillMaxSize()
				.testTag(FILTER_BOTTOM_SHEET_SCROLL_TAG),
			state = scrollState,
			contentPadding = PaddingValues(bottom = PurecipesTheme.space.xxl),
			content = content,
		)
		VerticalScrollbar(
			state = scrollState,
			modifier = Modifier.align(Alignment.CenterEnd),
		)
	}
}

@Composable
private fun FilterLoginRequiredContent(
	onRequestLogIn: () -> Unit,
	modifier: Modifier = Modifier,
) {
	Column(
		modifier = modifier
			.fillMaxWidth()
			.padding(
				start = PurecipesTheme.space.m,
				end = PurecipesTheme.space.m,
				top = PurecipesTheme.space.s,
				bottom = PurecipesTheme.space.xxl,
			),
		horizontalAlignment = Alignment.CenterHorizontally,
		verticalArrangement = Arrangement.spacedBy(PurecipesTheme.space.m),
	) {
		Text(
			text = "Sign in to use filters",
			style = PurecipesTheme.typography.titleMedium,
			modifier = Modifier.testTag(FILTER_BOTTOM_SHEET_SIGN_IN_PROMPT_TITLE_TAG),
		)
		Text(
			text = "Pantry matching and your filter choices apply to search once you are signed in.",
			style = PurecipesTheme.typography.bodyMedium,
			color = PurecipesTheme.colorScheme.onSurfaceVariant,
		)
		PurecipesButton(
			text = "Go to Account",
			onClick = onRequestLogIn,
			modifier = Modifier.testTag(FILTER_BOTTOM_SHEET_GO_TO_ACCOUNT_BUTTON_TAG),
		)
	}
}

@Preview(
	name = "Filter Bottom Sheet Light Phone",
	device = Devices.PIXEL_4,
	showBackground = true,
	backgroundColor = 0xFFF5F5F5,
)
@Preview(
	name = "Filter Bottom Sheet Light Tablet",
	device = Devices.TABLET,
	showBackground = true,
	backgroundColor = 0xFFF5F5F5,
)
@Composable
private fun FilterBottomSheetLightPreview() {
	FilterBottomSheetPreviewContent(darkTheme = false)
}

@Preview(
	name = "Filter Bottom Sheet Dark Phone",
	device = Devices.PIXEL_4,
	showBackground = true,
	backgroundColor = 0xFF121212,
)
@Preview(
	name = "Filter Bottom Sheet Dark Tablet",
	device = Devices.TABLET,
	showBackground = true,
	backgroundColor = 0xFF121212,
)
@Composable
private fun FilterBottomSheetDarkPreview() {
	FilterBottomSheetPreviewContent(darkTheme = true)
}

@Preview(
	name = "Filter Bottom Sheet Font 85",
	device = Devices.PIXEL_4,
	fontScale = 0.85f,
	showBackground = true,
	backgroundColor = 0xFFF5F5F5,
)
@Preview(
	name = "Filter Bottom Sheet Font 130",
	device = Devices.PIXEL_4,
	fontScale = 1.3f,
	showBackground = true,
	backgroundColor = 0xFFF5F5F5,
)
@Composable
private fun FilterBottomSheetFontScalePreview() {
	FilterBottomSheetPreviewContent(darkTheme = false)
}

@Preview(
	name = "Filter Bottom Sheet Sign In Required Light",
	device = Devices.PIXEL_4,
	showBackground = true,
	backgroundColor = 0xFFF5F5F5,
)
@Composable
private fun FilterBottomSheetSignInRequiredLightPreview() {
	FilterBottomSheetPreviewContent(darkTheme = false, isSignedIn = false)
}

@Preview(
	name = "Filter Bottom Sheet Sign In Required Dark",
	device = Devices.PIXEL_4,
	showBackground = true,
	backgroundColor = 0xFF121212,
)
@Composable
private fun FilterBottomSheetSignInRequiredDarkPreview() {
	FilterBottomSheetPreviewContent(darkTheme = true, isSignedIn = false)
}

@Composable
private fun FilterBottomSheetPreviewContent(
	darkTheme: Boolean,
	isSignedIn: Boolean = true,
) {
	PurecipesTheme(darkTheme = darkTheme) {
		Surface(
			modifier = Modifier.fillMaxSize(),
			color = PurecipesTheme.colorScheme.surfaceContainerLow,
		) {
			FilterBottomSheetContent(
				filters = SearchFilters.default(),
				isSignedIn = isSignedIn,
				pantryIngredients = persistentSetOf("Chicken", "Rice"),
				excludedIngredients = persistentSetOf(),
				customPantryIngredients = persistentSetOf(),
				keyIngredients = persistentSetOf("Tomato"),
				ingredientMatchPreview = null,
				isIngredientMatchLoading = false,
				onFiltersChange = {},
				onKeyIngredientsChange = {},
				onIngredientSelectionChange = { _, _ -> },
				onCustomIngredientToggle = {},
				onRemoveCustomIngredient = {},
				onAddIngredientQueryChange = {},
				onAddIngredient = {},
				onClearIngredientMatchPreview = {},
				onRequestLogIn = {},
				selectedTab = FilterTab.Pantry,
				onSelectedTabChange = {},
				isPremium = true,
				onOpenPaywall = {},
			)
		}
	}
}
