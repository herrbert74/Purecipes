package app.purecipes.feature.settings.ui

import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import app.purecipes.shared.testfixtures.uitest.UiTestEssential
import app.purecipes.shared.testfixtures.uitest.UiTestSettings
import app.purecipes.shared.testfixtures.uitest.runRecompositionTrackingUiTest
import app.purecipes.shared.ui.theme.PurecipesTheme
import dejavu.setTrackedContent
import io.kotest.matchers.booleans.shouldBeTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
@UiTestSettings
class RateSettingsPanelTest {

	@Test
	@UiTestEssential
	fun rateSettingsPanelInvokesRateCallback() = runRecompositionTrackingUiTest {
		var ratedApp = false
		setTrackedContent {
			PurecipesTheme {
				RateSettingsPanel(onRateApp = { ratedApp = true })
			}
		}

		onNodeWithTag(SETTINGS_RATE_APP_ROW_TAG).performClick()

		ratedApp.shouldBeTrue()
	}
}
