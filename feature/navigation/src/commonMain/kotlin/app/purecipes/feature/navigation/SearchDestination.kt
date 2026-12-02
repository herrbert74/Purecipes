package app.purecipes.feature.navigation

import androidx.navigation3.runtime.NavKey
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
@SerialName("app.purecipes.feature.search.ui.navigation.SearchDestination")
data class SearchDestination(
	val openFiltersOnStart: Boolean = false,
	val launchId: Long = 0,
) : NavKey
