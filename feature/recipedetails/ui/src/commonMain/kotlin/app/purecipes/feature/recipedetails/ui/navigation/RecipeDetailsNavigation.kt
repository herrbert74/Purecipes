package app.purecipes.feature.recipedetails.ui.navigation

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.adaptive.navigation3.ListDetailSceneStrategy
import androidx.compose.ui.Modifier
import androidx.navigation3.runtime.EntryProviderScope
import androidx.navigation3.runtime.NavKey
import app.purecipes.feature.ads.ui.BannerAdViewModel
import app.purecipes.feature.navigation.RecipeDetailsDestination
import app.purecipes.feature.recipedetails.ui.RecipeDetailsScreen
import app.purecipes.shared.ui.navigation.Navigator
import dev.zacsweers.metrox.viewmodel.metroViewModel

fun EntryProviderScope<NavKey>.installRecipeDetailsFlow(
	navigator: Navigator,
	canManageFavorites: Boolean,
	sessionKey: String?,
	onStartCooking: (Int) -> Unit,
	onOpenMeasurementPreferences: () -> Unit,
) {
	entry<RecipeDetailsDestination>(
		metadata = ListDetailSceneStrategy.detailPane(),
	) { destination ->
		RecipeDetailsScreen(
			recipeId = destination.recipeId,
			origin = destination.origin,
			transitionKey = destination.transitionKey,
			canManageFavorites = canManageFavorites,
			onOpenMeasurementPreferences = onOpenMeasurementPreferences,
			onBack = { navigator.back() },
			onStartCooking = onStartCooking,
			sessionKey = sessionKey,
			bannerAdViewModel = metroViewModel<BannerAdViewModel>(),
			modifier = Modifier.fillMaxSize(),
		)
	}
}
