package app.purecipes.feature.cooking.ui

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import app.purecipes.shared.ui.preview.PurecipesPreviewScaffold
import app.purecipes.shared.ui.theme.PurecipesTheme
import org.jetbrains.compose.resources.stringResource
import purecipes.shared.ui.generated.resources.Res
import purecipes.shared.ui.generated.resources.cooking_voice_control_listening

private val LISTENING_INDICATOR_SIZE = 10.dp
private const val LISTENING_PULSE_DURATION_MS = 700

@Composable
internal fun CookingVoiceListeningIndicator(
	modifier: Modifier = Modifier,
) {
	val pulse = rememberInfiniteTransition(label = "voiceListeningPulse")
	val alpha by pulse.animateFloat(
		initialValue = 0.35f,
		targetValue = 1f,
		animationSpec = infiniteRepeatable(
			animation = tween(durationMillis = LISTENING_PULSE_DURATION_MS),
			repeatMode = RepeatMode.Reverse,
		),
		label = "voiceListeningAlpha",
	)
	Row(
		horizontalArrangement = Arrangement.spacedBy(PurecipesTheme.space.xs),
		verticalAlignment = Alignment.CenterVertically,
		modifier = modifier
			.testTag(COOKING_VOICE_CONTROL_LISTENING_TAG)
			.semantics {
				liveRegion = LiveRegionMode.Polite
			},
	) {
		Box(
			modifier = Modifier
				.size(LISTENING_INDICATOR_SIZE)
				.alpha(alpha)
				.background(
					color = PurecipesTheme.colorScheme.primary,
					shape = CircleShape,
				),
		)
		Text(
			text = stringResource(Res.string.cooking_voice_control_listening),
			style = PurecipesTheme.typography.labelLarge,
			color = PurecipesTheme.colorScheme.primary,
		)
	}
}

@Preview(showBackground = true)
@Composable
private fun CookingVoiceListeningIndicatorPreview() {
	PurecipesPreviewScaffold {
		CookingVoiceListeningIndicator()
	}
}
