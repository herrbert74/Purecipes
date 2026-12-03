package app.purecipes.feature.newrecipe.ui.navigation

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.navigation3.runtime.EntryProviderScope
import androidx.navigation3.runtime.NavKey
import app.purecipes.feature.navigation.CreateDestination
import app.purecipes.feature.navigation.CreateEditorDestination
import app.purecipes.feature.newrecipe.ui.CreateRecipeScreen
import app.purecipes.shared.ui.navigation.Navigator

fun EntryProviderScope<NavKey>.installCreateFlow(
	navigator: Navigator,
	canUploadRecipes: Boolean,
	onSaveSuccess: (String) -> Unit,
	onRequestLogIn: () -> Unit,
	onOpenPaywall: (String) -> Unit,
) {
	entry<CreateDestination> {
		CreateRecipeScreen(
			canUploadRecipes = canUploadRecipes,
			onSaveSuccess = onSaveSuccess,
			onRequestLogIn = onRequestLogIn,
			onOpenPaywall = onOpenPaywall,
			modifier = Modifier.fillMaxSize(),
		)
	}
	entry<CreateEditorDestination> { destination ->
		CreateRecipeScreen(
			canUploadRecipes = canUploadRecipes,
			recipeId = destination.recipeId,
			onBack = { navigator.back() },
			onSaveSuccess = onSaveSuccess,
			onRequestLogIn = onRequestLogIn,
			onOpenPaywall = onOpenPaywall,
			modifier = Modifier.fillMaxSize(),
		)
	}
}
