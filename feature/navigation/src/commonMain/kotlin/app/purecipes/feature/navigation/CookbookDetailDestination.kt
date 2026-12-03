package app.purecipes.feature.navigation

import androidx.navigation3.runtime.NavKey
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
@SerialName("app.purecipes.feature.library.ui.navigation.CookbookDetailDestination")
data class CookbookDetailDestination(
	val cookbookId: Int,
	val name: String,
) : NavKey
