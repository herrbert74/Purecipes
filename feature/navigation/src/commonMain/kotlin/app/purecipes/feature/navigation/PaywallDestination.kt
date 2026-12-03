package app.purecipes.feature.navigation

import androidx.navigation3.runtime.NavKey
import app.purecipes.feature.analytics.domain.model.AnalyticsOrigin
import app.purecipes.feature.analytics.domain.model.AnalyticsPremiumFeature
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
@SerialName("app.purecipes.feature.subscription.ui.navigation.PaywallDestination")
data class PaywallDestination(
	val feature: String = AnalyticsPremiumFeature.SETTINGS_PAYWALL,
	val origin: String = AnalyticsOrigin.SETTINGS.value,
) : NavKey
