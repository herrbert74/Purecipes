package app.purecipes.feature.settings.ui

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performScrollTo
import androidx.test.ext.junit.runners.AndroidJUnit4
import app.purecipes.feature.analytics.domain.usecase.TrackEventUseCase
import app.purecipes.feature.measurement.domain.usecase.ObserveMeasurementPreferencesUseCase
import app.purecipes.feature.measurement.domain.usecase.ResetMeasurementPreferencesUseCase
import app.purecipes.feature.measurement.domain.usecase.SaveMeasurementPreferencesUseCase
import app.purecipes.feature.measurement.domain.usecase.SyncMeasurementPreferencesUseCase
import app.purecipes.feature.search.domain.usecase.ObserveSearchPreferencesUseCase
import app.purecipes.feature.search.domain.usecase.SaveSearchPreferencesUseCase
import app.purecipes.feature.settings.domain.repository.NotificationPreferencesRepository
import app.purecipes.feature.settings.domain.usecase.ObserveNotificationPreferencesUseCase
import app.purecipes.feature.settings.domain.usecase.SaveNotificationPreferencesUseCase
import app.purecipes.feature.settings.domain.usecase.SendTestNotificationUseCase
import app.purecipes.feature.subscription.domain.usecase.ObserveMonetisationDebugOverridesUseCase
import app.purecipes.feature.subscription.domain.usecase.SetAdsDisplayOverrideUseCase
import app.purecipes.feature.subscription.domain.usecase.SetPremiumStatusOverrideUseCase
import app.purecipes.shared.data.config.PurecipesBuildType
import app.purecipes.shared.data.config.PurecipesConfig
import app.purecipes.shared.domain.model.NotificationPreferences
import app.purecipes.shared.domain.notification.NotificationData
import app.purecipes.shared.domain.notification.NotificationManager
import app.purecipes.shared.testfixtures.fake.FakeAnalyticsRepository
import app.purecipes.shared.testfixtures.fake.FakeMeasurementPreferencesRepository
import app.purecipes.shared.testfixtures.fake.FakeMonetisationDebugOverridesRepository
import app.purecipes.shared.testfixtures.fake.FakeSearchPreferencesRepository
import app.purecipes.shared.testfixtures.uitest.UiTestSettings
import app.purecipes.shared.testfixtures.uitest.runRecompositionTrackingUiTest
import app.purecipes.shared.ui.theme.PurecipesTheme
import dejavu.setTrackedContent
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
@UiTestSettings
class SettingsScreenTest {

	@Test
	fun settingsScreenScrollsToLegalLinks() = runRecompositionTrackingUiTest {
		setTrackedContent {
			PurecipesTheme {
				SettingsScreen(
					onBack = {},
					onOpenPaywall = {},
					onOpenAbout = {},
					viewModel = createSettingsViewModel(),
				)
			}
		}

		onNodeWithTag(SETTINGS_CONTENT_TAG).assertIsDisplayed()
		onNodeWithTag(SETTINGS_RATE_APP_ROW_TAG)
			.performScrollTo()
			.assertIsDisplayed()
		onNodeWithTag(SETTINGS_PRIVACY_POLICY_ROW_TAG)
			.performScrollTo()
			.assertIsDisplayed()
		onNodeWithTag(SETTINGS_TERMS_OF_SERVICE_ROW_TAG)
			.performScrollTo()
			.assertIsDisplayed()
	}
}

private fun createSettingsViewModel(): SettingsViewModel {
	val measurementRepository = FakeMeasurementPreferencesRepository()
	val notificationRepository = object : NotificationPreferencesRepository {
		private val preferences = MutableStateFlow(NotificationPreferences())

		override fun observeNotificationPreferences(): Flow<NotificationPreferences> = preferences

		override suspend fun saveNotificationPreferences(preferences: NotificationPreferences) {
			this.preferences.value = preferences
		}
	}
	val notificationManager = object : NotificationManager {
		override val token: Flow<String?> = MutableStateFlow(null)

		override suspend fun initialize() = Unit

		override suspend fun requestPermission(): Boolean = true

		override suspend fun subscribeToTopic(topic: String) = Unit

		override suspend fun unsubscribeFromTopic(topic: String) = Unit

		override fun sendLocalNotification(notification: NotificationData) = Unit
	}
	val searchPreferencesRepository = FakeSearchPreferencesRepository()
	val monetisationRepository = FakeMonetisationDebugOverridesRepository()
	return SettingsViewModel(
		observeMeasurementPreferences = ObserveMeasurementPreferencesUseCase(measurementRepository),
		resetMeasurementPreferences = ResetMeasurementPreferencesUseCase(measurementRepository),
		saveMeasurementPreferences = SaveMeasurementPreferencesUseCase(measurementRepository),
		syncMeasurementPreferences = SyncMeasurementPreferencesUseCase(measurementRepository),
		observeNotificationPreferences = ObserveNotificationPreferencesUseCase(notificationRepository),
		saveNotificationPreferences = SaveNotificationPreferencesUseCase(
			repository = notificationRepository,
			notificationManager = notificationManager,
		),
		sendTestNotification = SendTestNotificationUseCase(notificationManager),
		observeSearchPreferences = ObserveSearchPreferencesUseCase(searchPreferencesRepository),
		saveSearchPreferences = SaveSearchPreferencesUseCase(searchPreferencesRepository),
		observeMonetisationDebugOverrides = ObserveMonetisationDebugOverridesUseCase(monetisationRepository),
		setPremiumStatusOverride = SetPremiumStatusOverrideUseCase(monetisationRepository),
		setAdsDisplayOverride = SetAdsDisplayOverrideUseCase(monetisationRepository),
		trackEvent = TrackEventUseCase(FakeAnalyticsRepository()),
		purecipesConfig = object : PurecipesConfig {
			override fun buildType(): PurecipesBuildType = PurecipesBuildType.DEBUG

			override fun versionName(): String = "1.0.0"

			override fun versionCode(): Long = 1L

			override fun showMonetisationDebugOverrides(): Boolean = true
		},
	)
}
