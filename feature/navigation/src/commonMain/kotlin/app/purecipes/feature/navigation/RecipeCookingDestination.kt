package app.purecipes.feature.navigation

import androidx.navigation3.runtime.NavKey
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
@SerialName("app.purecipes.feature.cooking.ui.navigation.RecipeCookingDestination")
data class RecipeCookingDestination(val recipeId: Int) : NavKey
