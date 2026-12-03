package app.purecipes.feature.navigation

import androidx.navigation3.runtime.NavKey
import app.purecipes.shared.domain.model.HomeShelfId
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
@SerialName("app.purecipes.feature.home.ui.navigation.HomeShelfDestination")
data class HomeShelfDestination(
	val title: String,
	val shelfId: HomeShelfId,
	val collectionSlug: String? = null,
	val habitCuisine: String? = null,
) : NavKey
