package app.purecipes.feature.navigation

import androidx.navigation3.runtime.NavKey
import app.purecipes.feature.analytics.domain.model.AnalyticsOrigin
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
@SerialName("app.purecipes.feature.recipedetails.ui.navigation.RecipeDetailsDestination")
data class RecipeDetailsDestination(
	val recipeId: Int,
	val origin: String = AnalyticsOrigin.SEARCH.value,
	val transitionKey: String? = null,
) : NavKey
