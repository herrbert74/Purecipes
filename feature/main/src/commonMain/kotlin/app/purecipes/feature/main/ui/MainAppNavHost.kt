package app.purecipes.feature.main.ui

import app.purecipes.feature.navigation.AppNavHost
import app.purecipes.feature.navigation.FeatureRequestsDestination
import app.purecipes.feature.navigation.HomeShelfDestination
import app.purecipes.feature.navigation.PaywallDestination
import app.purecipes.shared.domain.model.CookbookSummary
import app.purecipes.shared.domain.model.HomeShelf
import app.purecipes.shared.ui.navigation.Navigator
import app.purecipes.shared.ui.navigation.PostLoginAction

internal class MainAppNavHost(
	private val viewModel: MainViewModel,
	override val sessionKey: String?,
	override val isSignedIn: Boolean,
	override val canManageFavorites: Boolean,
) : AppNavHost {

	override val navigator: Navigator
		get() = viewModel.navigator

	override val googleWebClientId: String?
		get() = viewModel.googleWebClientId

	override fun onRecipeSelected(recipeId: Int, transitionKey: String?) {
		viewModel.onRecipeSelected(recipeId, transitionKey)
	}

	override fun onStartCooking(recipeId: Int) {
		viewModel.onStartCooking(recipeId)
	}

	override fun onOpenSettings() {
		viewModel.onOpenSettings()
	}

	override fun onBack(): Boolean = viewModel.onBack()

	override fun onOpenShelf(shelf: HomeShelf) {
		viewModel.navigator.push(
			HomeShelfDestination(
				title = shelf.title,
				shelfId = shelf.id,
				collectionSlug = shelf.collectionSlug,
				habitCuisine = shelf.habitCuisine,
			),
		)
	}

	override fun onOpenFeatureRequests() {
		viewModel.navigator.push(FeatureRequestsDestination)
	}

	override fun onRequestLogIn(action: PostLoginAction) {
		viewModel.requestLoginForPostLoginAction(action)
	}

	override fun onOpenPaywall(feature: String, origin: String) {
		viewModel.navigator.push(
			PaywallDestination(
				feature = feature,
				origin = origin,
			),
		)
	}

	override fun onCookbookSelect(cookbook: CookbookSummary) {
		viewModel.libraryTabNavigator.openCookbook(cookbook)
	}

	override fun onCookbookImportSuccess(cookbookId: Int, name: String, recipeCount: Int) {
		viewModel.libraryTabNavigator.openCookbook(
			CookbookSummary(
				id = cookbookId,
				name = name,
				recipeCount = recipeCount,
				updatedAtEpochMillis = 0L,
			),
		)
	}

	override fun onCreateRecipe() {
		viewModel.createRecipeTabNavigator.openNewRecipe()
	}

	override fun onEditCreatedRecipe(recipeId: Int) {
		viewModel.createRecipeTabNavigator.openEditor(recipeId)
	}

	override fun onRecipeSaveSuccess(message: String) {
		viewModel.createRecipeTabNavigator.onRecipeSaveSuccess(message)
	}

	override fun onFindMoreRecipes() {
		viewModel.cookingFlowNavigator.findMoreRecipes()
	}

	override fun onOpenEmailRegistration() {
		viewModel.onOpenEmailRegistration()
	}

	override fun onOpenEmailSignIn() {
		viewModel.onOpenEmailSignIn()
	}

	override fun onRegistrationSuccess(email: String) {
		viewModel.onRegistrationSuccess(email)
	}

	override fun markHomeFeedStale() {
		viewModel.markHomeFeedStale()
	}
}
