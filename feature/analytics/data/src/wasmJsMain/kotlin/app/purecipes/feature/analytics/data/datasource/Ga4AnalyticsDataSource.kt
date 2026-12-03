package app.purecipes.feature.analytics.data.datasource

import app.purecipes.feature.analytics.domain.model.AnalyticsValue
import app.purecipes.shared.data.config.PurecipesConfig
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesIntoSet
import dev.zacsweers.metro.Inject

private const val SCREEN_VIEW_EVENT_NAME = "screen_view"
private const val SCREEN_NAME_PROPERTY = "screen_name"

@Inject
@ContributesIntoSet(AppScope::class)
internal actual class Ga4AnalyticsDataSource actual constructor(
	purecipesConfig: PurecipesConfig,
) : AnalyticsDataSource {

	private val measurementId = purecipesConfig.gaMeasurementId().orEmpty()
	private var isTrackingEnabled = purecipesConfig.usercentricsSettingsId().isNullOrBlank()

	init {
		ga4EnsureInitialized(measurementId)
	}

	actual override fun trackEvent(eventName: String, properties: Map<String, AnalyticsValue>) {
		if (!isTrackingEnabled || measurementId.isBlank()) {
			return
		}
		ga4TrackEvent(eventName, properties.toAnalyticsJson())
	}

	actual override fun trackScreenView(screenName: String, properties: Map<String, AnalyticsValue>) {
		if (!isTrackingEnabled || measurementId.isBlank()) {
			return
		}
		val params = properties.toMutableMap()
		params[SCREEN_NAME_PROPERTY] = AnalyticsValue.TextValue(screenName)
		ga4TrackEvent(SCREEN_VIEW_EVENT_NAME, params.toAnalyticsJson())
	}

	actual override fun setGlobalProperties(properties: Map<String, AnalyticsValue>) {
		if (measurementId.isBlank()) {
			return
		}
		ga4SetGlobalProperties(properties.toAnalyticsJson())
	}

	actual override fun setTrackingEnabled(isEnabled: Boolean) {
		isTrackingEnabled = isEnabled
	}

	actual override fun setUserId(userId: String?) {
		if (measurementId.isBlank()) {
			return
		}
		ga4SetUserId(userId)
	}
}

@JsFun(
	"""
	(measurementId) => {
		if (!measurementId || !globalThis.document || globalThis.__purecipesGaInitialized) {
			return;
		}
		globalThis.dataLayer = globalThis.dataLayer || [];
		globalThis.gtag = function(){ globalThis.dataLayer.push(arguments); };
		const script = document.createElement('script');
		script.async = true;
		script.src = 'https://www.googletagmanager.com/gtag/js?id=' + encodeURIComponent(measurementId);
		document.head.appendChild(script);
		globalThis.gtag('js', new Date());
		globalThis.gtag('config', measurementId);
		globalThis.__purecipesGaInitialized = true;
	}
"""
)
private external fun ga4EnsureInitialized(measurementId: String)

@JsFun(
	"""
	(eventName, propertiesJson) => {
		if (!globalThis.gtag) {
			return;
		}
		globalThis.gtag('event', eventName, propertiesJson ? JSON.parse(propertiesJson) : {});
	}
"""
)
private external fun ga4TrackEvent(eventName: String, propertiesJson: String)

@JsFun(
	"""
	(propertiesJson) => {
		if (!globalThis.gtag) {
			return;
		}
		globalThis.gtag('set', propertiesJson ? JSON.parse(propertiesJson) : {});
	}
"""
)
private external fun ga4SetGlobalProperties(propertiesJson: String)

@JsFun(
	"""
	(userId) => {
		if (!globalThis.gtag) {
			return;
		}
		globalThis.gtag('set', 'user_properties', userId ? { user_id: userId } : {});
	}
"""
)
private external fun ga4SetUserId(userId: String?)
