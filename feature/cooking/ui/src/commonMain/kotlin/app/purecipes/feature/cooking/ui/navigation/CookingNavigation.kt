package app.purecipes.feature.cooking.ui.navigation

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.navigation3.runtime.EntryProviderScope
import androidx.navigation3.runtime.NavKey
import app.purecipes.feature.cooking.ui.StepByStepCookingRoute
import app.purecipes.feature.navigation.RecipeCookingDestination
import app.purecipes.shared.ui.navigation.Navigator

fun EntryProviderScope<NavKey>.installCookingFlow(
	navigator: Navigator,
	canManageFavorites: Boolean,
	sessionKey: String?,
	onFindMoreRecipes: () -> Unit,
) {
	entry<RecipeCookingDestination> { destination ->
		StepByStepCookingRoute(
			recipeId = destination.recipeId,
			canManageFavorites = canManageFavorites,
			onBack = { navigator.back() },
			onFindMoreRecipes = onFindMoreRecipes,
			sessionKey = sessionKey,
			modifier = Modifier.fillMaxSize(),
		)
	}
}
