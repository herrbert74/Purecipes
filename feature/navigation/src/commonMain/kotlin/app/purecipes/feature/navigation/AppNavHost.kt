package app.purecipes.feature.navigation

import app.purecipes.shared.domain.model.CookbookSummary
import app.purecipes.shared.domain.model.HomeShelf
import app.purecipes.shared.ui.navigation.Navigator
import app.purecipes.shared.ui.navigation.PostLoginAction

interface AppNavHost {
	val navigator: Navigator
	val sessionKey: String?
	val isSignedIn: Boolean
	val canManageFavorites: Boolean
	val googleWebClientId: String?

	fun onRecipeSelected(recipeId: Int, transitionKey: String?)

	fun onStartCooking(recipeId: Int)

	fun onOpenSettings()

	fun onBack(): Boolean

	fun onOpenShelf(shelf: HomeShelf)

	fun onOpenFeatureRequests()

	fun onRequestLogIn(action: PostLoginAction)

	fun onOpenPaywall(feature: String, origin: String)

	fun onCookbookSelect(cookbook: CookbookSummary)

	fun onCookbookImportSuccess(cookbookId: Int, name: String, recipeCount: Int)

	fun onCreateRecipe()

	fun onEditCreatedRecipe(recipeId: Int)

	fun onRecipeSaveSuccess(message: String)

	fun onFindMoreRecipes()

	fun onOpenEmailRegistration()

	fun onOpenEmailSignIn()

	fun onRegistrationSuccess(email: String)

	fun markHomeFeedStale()
}
