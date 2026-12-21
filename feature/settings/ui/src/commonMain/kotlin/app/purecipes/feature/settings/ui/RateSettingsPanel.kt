package app.purecipes.feature.settings.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import app.purecipes.shared.ui.component.molecule.SectionHeader
import app.purecipes.shared.ui.icon.AppIcons
import app.purecipes.shared.ui.theme.PurecipesTheme

internal const val SETTINGS_RATE_APP_ROW_TAG = "settings_rate_app_row"

private val SETTINGS_ROW_MIN_HEIGHT = 48.dp

@Composable
internal fun RateSettingsPanel(
	onRateApp: () -> Unit,
	modifier: Modifier = Modifier,
) {
	Surface(
		modifier = modifier.fillMaxWidth(),
		shape = PurecipesTheme.shapes.large,
		tonalElevation = PurecipesTheme.space.quark,
	) {
		Column(
			modifier = Modifier.padding(PurecipesTheme.space.m),
			verticalArrangement = Arrangement.spacedBy(PurecipesTheme.space.s),
		) {
			SectionHeader(
				title = "Rate",
				subtitle = "Leave a review on the store.",
			)
			Row(
				modifier = Modifier
					.fillMaxWidth()
					.defaultMinSize(minHeight = SETTINGS_ROW_MIN_HEIGHT)
					.clickable(onClick = onRateApp)
					.padding(vertical = PurecipesTheme.space.xs)
					.testTag(SETTINGS_RATE_APP_ROW_TAG),
				verticalAlignment = Alignment.CenterVertically,
				horizontalArrangement = Arrangement.SpaceBetween,
			) {
				Text(
					text = "Rate Purecipes",
					style = PurecipesTheme.typography.bodyMedium,
					fontWeight = FontWeight.Medium,
					modifier = Modifier.weight(1f),
				)
				Icon(
					imageVector = AppIcons.KeyboardArrowRight,
					contentDescription = null,
					tint = PurecipesTheme.colorScheme.onSurfaceVariant,
				)
			}
		}
	}
}
