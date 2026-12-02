package app.purecipes.feature.navigation

import androidx.navigation3.runtime.NavKey
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
@SerialName("app.purecipes.feature.featurerequests.ui.navigation.FeatureRequestDetailDestination")
data class FeatureRequestDetailDestination(
	val requestId: Int,
) : NavKey
