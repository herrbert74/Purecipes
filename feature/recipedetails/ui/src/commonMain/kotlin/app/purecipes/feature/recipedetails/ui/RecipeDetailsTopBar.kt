package app.purecipes.feature.recipedetails.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import app.purecipes.feature.sharing.ui.ShareIconButton
import app.purecipes.shared.ui.component.atom.BackNavigationButton
import app.purecipes.shared.ui.component.atom.CloseNavigationButton
import app.purecipes.shared.ui.component.atom.headingSemantics
import app.purecipes.shared.ui.component.atom.includeInParentAccessibilityContainer
import app.purecipes.shared.ui.icon.AppIcons
import app.purecipes.shared.ui.theme.PurecipesTheme
import com.mohamedrejeb.calf.ui.navigation.AdaptiveTopBar
import com.mohamedrejeb.calf.ui.navigation.UIKitUIBarButtonItem
import com.mohamedrejeb.calf.ui.navigation.UIKitUIBarButtonSystemItem
import com.mohamedrejeb.calf.ui.uikit.UIKitImage
import org.jetbrains.compose.resources.stringResource
import purecipes.shared.ui.generated.resources.Res
import purecipes.shared.ui.generated.resources.navigate_up
import purecipes.shared.ui.generated.resources.share_recipe

const val RECIPE_DETAILS_TOP_BAR_TAG = "recipeDetailsTopBar"
private val STATUS_BAR_SCRIM_HEIGHT = 100.dp
private const val STATUS_BAR_SCRIM_ALPHA = 0.45f
private const val BUTTON_BACKGROUND_ALPHA = 0.75f

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun RecipeDetailsTopBar(
	title: String,
	showBackNavigation: Boolean,
	isPrivate: Boolean,
	onBack: () -> Unit,
	onShare: () -> Unit,
	modifier: Modifier = Modifier,
	containerColor: Color = Color.Transparent,
	titleAlpha: Float = 1f,
) {
	Box(modifier = modifier.fillMaxWidth()) {
		if (containerColor.alpha < 1f) {
			Box(
				modifier = Modifier
					.fillMaxWidth()
					.height(STATUS_BAR_SCRIM_HEIGHT)
					.background(
						Brush.verticalGradient(
							colors = listOf(
								PurecipesTheme.colorScheme.surface.copy(
									alpha = STATUS_BAR_SCRIM_ALPHA * (1f - containerColor.alpha),
								),
								Color.Transparent,
							),
						),
					),
			)
		}
		val buttonAlpha = BUTTON_BACKGROUND_ALPHA * (1f - containerColor.alpha)
		val shareLabel = stringResource(Res.string.share_recipe)
		val backLabel = stringResource(Res.string.navigate_up)
		AdaptiveTopBar(
			title = {
				if (titleAlpha > 0f) {
					Text(
						text = title,
						modifier = Modifier.alpha(titleAlpha).headingSemantics(),
						maxLines = 1,
						overflow = TextOverflow.Ellipsis,
					)
				}
			},
			navigationIcon = {
				val buttonModifier = Modifier
					.clip(CircleShape)
					.background(PurecipesTheme.colorScheme.surface.copy(alpha = buttonAlpha))
				if (showBackNavigation) {
					BackNavigationButton(
						onBack = onBack,
						modifier = buttonModifier,
					)
				} else {
					CloseNavigationButton(
						onClose = onBack,
						modifier = buttonModifier,
					)
				}
			},
			actions = {
				if (!isPrivate) {
					ShareIconButton(
						onShare = onShare,
						contentDescription = shareLabel,
						modifier = Modifier
							.clip(CircleShape)
							.background(PurecipesTheme.colorScheme.surface.copy(alpha = buttonAlpha)),
					)
				}
			},
			colors = TopAppBarDefaults.topAppBarColors(
				containerColor = containerColor,
			),
			modifier = Modifier
				.testTag(RECIPE_DETAILS_TOP_BAR_TAG)
				.includeInParentAccessibilityContainer(),
			iosTitle = if (titleAlpha > 0f) title else "",
			iosLeadingItems = if (showBackNavigation) {
				listOf(
					UIKitUIBarButtonItem.back(
						label = backLabel,
						onClick = onBack,
					),
				)
			} else {
				listOf(
					UIKitUIBarButtonItem.systemItem(
						systemItem = UIKitUIBarButtonSystemItem.Close,
						onClick = onBack,
					),
				)
			},
			iosTrailingItems = if (isPrivate) {
				emptyList()
			} else {
				listOf(
					UIKitUIBarButtonItem.image(
						image = UIKitImage.Vector(AppIcons.Share),
						label = shareLabel,
						onClick = onShare,
					),
				)
			},
		)
	}
}

@Preview(showBackground = true)
@Composable
private fun RecipeDetailsTopBarPreview() {
	PurecipesTheme {
		RecipeDetailsTopBar(
			title = "Roasted Carrots",
			showBackNavigation = true,
			isPrivate = false,
			onBack = {},
			onShare = {},
			containerColor = Color.Transparent,
		)
	}
}
