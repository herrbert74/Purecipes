package app.purecipes.feature.cooking.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import app.purecipes.shared.ui.icon.AppIcons
import app.purecipes.shared.ui.preview.PurecipesPreviewScaffold
import app.purecipes.shared.ui.theme.PurecipesTheme
import com.mohamedrejeb.calf.ui.button.AdaptiveIconButton
import org.jetbrains.compose.resources.stringResource
import purecipes.shared.ui.generated.resources.Res
import purecipes.shared.ui.generated.resources.dismiss_timer
import purecipes.shared.ui.generated.resources.timer_done_label

internal const val COOKING_FLOATING_TIMER_TAG = "cookingFloatingTimer"

@Composable
internal fun CookingFloatingTimerChip(
	timer: CookingTimerState,
	onDismiss: () -> Unit,
	modifier: Modifier = Modifier,
) {
	val containerColor by animateColorAsState(
		targetValue = if (timer.isComplete) {
			PurecipesTheme.colorScheme.tertiaryContainer
		} else {
			PurecipesTheme.colorScheme.primaryContainer
		},
		label = "timerContainer",
	)
	val contentColor by animateColorAsState(
		targetValue = if (timer.isComplete) {
			PurecipesTheme.colorScheme.onTertiaryContainer
		} else {
			PurecipesTheme.colorScheme.onPrimaryContainer
		},
		label = "timerContent",
	)
	Surface(
		modifier = modifier
			.testTag(COOKING_FLOATING_TIMER_TAG)
			.then(
				if (timer.isComplete) {
					Modifier.semantics { liveRegion = LiveRegionMode.Polite }
				} else {
					Modifier
				},
			),
		shape = RoundedCornerShape(PurecipesTheme.space.l),
		color = containerColor,
		shadowElevation = PurecipesTheme.space.xs,
	) {
		Row(
			modifier = Modifier.padding(
				start = PurecipesTheme.space.m,
				top = PurecipesTheme.space.s,
				end = PurecipesTheme.space.xs,
				bottom = PurecipesTheme.space.s,
			),
			verticalAlignment = Alignment.CenterVertically,
			horizontalArrangement = Arrangement.spacedBy(PurecipesTheme.space.s),
		) {
			AnimatedContent(
				targetState = timer.isComplete,
				transitionSpec = {
					(
						fadeIn() + scaleIn(
							initialScale = TIMER_ICON_SCALE_START,
							animationSpec = spring(
								dampingRatio = Spring.DampingRatioMediumBouncy,
								stiffness = Spring.StiffnessMedium,
							),
						)
						) togetherWith (fadeOut() + scaleOut(targetScale = TIMER_ICON_SCALE_START))
				},
				label = "timerIcon",
			) { complete ->
				Icon(
					imageVector = if (complete) AppIcons.Check else AppIcons.Timer,
					contentDescription = null,
					tint = contentColor,
					modifier = Modifier.size(TIMER_ICON_SIZE),
				)
			}
			Text(
				text = if (timer.isComplete) {
					stringResource(Res.string.timer_done_label, timer.label)
				} else {
					"${timer.displayTime} · ${timer.label}"
				},
				style = PurecipesTheme.typography.titleMedium,
				color = contentColor,
			)
			AdaptiveIconButton(onClick = onDismiss) {
				Icon(
					imageVector = AppIcons.Close,
					contentDescription = stringResource(Res.string.dismiss_timer),
					tint = contentColor,
				)
			}
		}
	}
}

private val TIMER_ICON_SIZE = 20.dp
private const val TIMER_ICON_SCALE_START = 0.6f

@Preview(showBackground = true)
@Composable
private fun CookingFloatingTimerChipPreview() {
	PurecipesPreviewScaffold {
		CookingFloatingTimerChip(
			timer = CookingTimerState(
				label = "25 minutes",
				totalSeconds = 25 * 60,
				remainingSeconds = 12 * 60 + 34,
			),
			onDismiss = {},
		)
	}
}

@Preview(showBackground = true)
@Composable
private fun CookingFloatingTimerChipCompletePreview() {
	PurecipesPreviewScaffold {
		CookingFloatingTimerChip(
			timer = CookingTimerState(
				label = "5 min",
				totalSeconds = 5 * 60,
				remainingSeconds = 0,
			),
			onDismiss = {},
		)
	}
}
