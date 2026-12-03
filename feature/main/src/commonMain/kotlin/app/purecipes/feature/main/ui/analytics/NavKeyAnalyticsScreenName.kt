package app.purecipes.feature.main.ui.analytics

import androidx.navigation3.runtime.NavKey
import app.purecipes.feature.analytics.domain.model.AnalyticsScreenName
import app.purecipes.feature.navigation.AboutDestination
import app.purecipes.feature.navigation.AccountDestination
import app.purecipes.feature.navigation.AccountSettingsDestination
import app.purecipes.feature.navigation.CookbookDetailDestination
import app.purecipes.feature.navigation.CreateDestination
import app.purecipes.feature.navigation.CreateEditorDestination
import app.purecipes.feature.navigation.EmailRegistrationDestination
import app.purecipes.feature.navigation.EmailSignInDestination
import app.purecipes.feature.navigation.HomeDestination
import app.purecipes.feature.navigation.HomeShelfDestination
import app.purecipes.feature.navigation.LibraryDestination
import app.purecipes.feature.navigation.LicensesDestination
import app.purecipes.feature.navigation.RecipeCookingDestination
import app.purecipes.feature.navigation.RecipeDetailsDestination
import app.purecipes.feature.navigation.SearchDestination

internal fun NavKey.toAnalyticsScreenName(): String? = when (this) {
	HomeDestination -> AnalyticsScreenName.HOME
	is HomeShelfDestination -> AnalyticsScreenName.HOME
	is SearchDestination -> AnalyticsScreenName.SEARCH
	is RecipeDetailsDestination -> AnalyticsScreenName.RECIPE_DETAILS
	is RecipeCookingDestination -> AnalyticsScreenName.COOKING
	is LibraryDestination -> AnalyticsScreenName.FAVORITES
	is CookbookDetailDestination -> AnalyticsScreenName.FAVORITES
	CreateDestination -> AnalyticsScreenName.CREATE_RECIPE
	is CreateEditorDestination -> AnalyticsScreenName.CREATE_RECIPE
	AccountDestination -> AnalyticsScreenName.ACCOUNT
	is EmailSignInDestination -> AnalyticsScreenName.EMAIL_SIGN_IN
	EmailRegistrationDestination -> AnalyticsScreenName.EMAIL_REGISTRATION
	AccountSettingsDestination -> AnalyticsScreenName.ACCOUNT_SETTINGS
	AboutDestination -> AnalyticsScreenName.ABOUT
	LicensesDestination -> AnalyticsScreenName.LICENSES
	else -> null
}

internal fun NavKey.toAnalyticsRecipeId(): Int? = when (this) {
	is RecipeDetailsDestination -> recipeId
	is RecipeCookingDestination -> recipeId
	else -> null
}
