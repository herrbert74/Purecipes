package app.purecipes.feature.navigation

import androidx.navigation3.runtime.NavKey
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
@SerialName("app.purecipes.feature.newrecipe.ui.navigation.CreateEditorDestination")
data class CreateEditorDestination(
	val recipeId: Int,
) : NavKey
