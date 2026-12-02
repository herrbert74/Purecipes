package app.purecipes.feature.navigation

import androidx.navigation3.runtime.NavKey
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
@SerialName("app.purecipes.feature.library.ui.navigation.LibraryDestination")
data class LibraryDestination(
	val cookbookShareToken: String? = null,
	val openMyRecipes: Boolean = false,
	val recipeSaveMessage: String? = null,
) : NavKey
