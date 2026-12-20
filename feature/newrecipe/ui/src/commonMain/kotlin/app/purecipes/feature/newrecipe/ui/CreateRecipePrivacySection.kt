package app.purecipes.feature.newrecipe.ui

import androidx.compose.foundation.layout.Row
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.SegmentedListItem
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.tooling.preview.Devices
import androidx.compose.ui.tooling.preview.Preview
import app.purecipes.shared.ui.icon.AppIcons
import app.purecipes.shared.ui.theme.PurecipesTheme
import com.mohamedrejeb.calf.ui.toggle.AdaptiveSwitch
import org.jetbrains.compose.resources.stringResource
import purecipes.shared.ui.generated.resources.Res
import purecipes.shared.ui.generated.resources.private_recipe_premium
import purecipes.shared.ui.generated.resources.private_recipe_state_off
import purecipes.shared.ui.generated.resources.private_recipe_state_on

internal const val CREATE_RECIPE_PRIVACY_SWITCH_TAG = "createRecipePrivacySwitch"
internal const val METADATA_GROUP_ITEM_COUNT = 5
internal const val PRIVACY_METADATA_INDEX = 4

@Composable
internal fun CreateRecipePrivacySection(
	isPrivate: Boolean,
	canMakePrivate: Boolean,
	onIsPrivateChange: (Boolean) -> Unit,
	onLockedClick: () -> Unit,
	modifier: Modifier = Modifier,
) {
	val privacyStateDescription = if (isPrivate) {
		stringResource(Res.string.private_recipe_state_on)
	} else {
		stringResource(Res.string.private_recipe_state_off)
	}
	SegmentedListItem(
		onClick = {
			if (canMakePrivate) {
				onIsPrivateChange(!isPrivate)
			} else {
				onLockedClick()
			}
		},
		shapes = ListItemDefaults.segmentedShapes(
			index = PRIVACY_METADATA_INDEX,
			count = METADATA_GROUP_ITEM_COUNT,
		),
		modifier = modifier
			.testTag(CREATE_RECIPE_PRIVACY_SWITCH_TAG)
			.then(
				if (canMakePrivate) {
					Modifier.semantics {
						role = Role.Switch
						stateDescription = privacyStateDescription
					}
				} else {
					Modifier
				},
			),
		colors = createRecipeSegmentedListColors(),
		trailingContent = {
			Row(verticalAlignment = Alignment.CenterVertically) {
				if (!canMakePrivate) {
					Icon(
						imageVector = AppIcons.Lock,
						contentDescription = stringResource(Res.string.private_recipe_premium),
					)
				}
				AdaptiveSwitch(
					checked = isPrivate,
					onCheckedChange = null,
					enabled = canMakePrivate,
				)
			}
		},
		supportingContent = {
			Text(
				text = if (canMakePrivate) {
					"Only you can find and open this recipe."
				} else {
					"Premium members can keep recipes visible only to themselves."
				},
			)
		},
		content = { Text(text = "Private recipe") },
	)
}

@Preview(
	name = "Create recipe privacy premium",
	device = Devices.PIXEL_4,
	showBackground = true,
	backgroundColor = 0xFFF5F5F5,
)
@Composable
private fun CreateRecipePrivacySectionPremiumPreview() {
	PurecipesTheme(darkTheme = false) {
		CreateRecipePrivacySection(
			isPrivate = false,
			canMakePrivate = true,
			onIsPrivateChange = {},
			onLockedClick = {},
		)
	}
}

@Preview(
	name = "Create recipe privacy locked",
	device = Devices.PIXEL_4,
	showBackground = true,
	backgroundColor = 0xFFF5F5F5,
)
@Composable
private fun CreateRecipePrivacySectionLockedPreview() {
	PurecipesTheme(darkTheme = false) {
		CreateRecipePrivacySection(
			isPrivate = false,
			canMakePrivate = false,
			onIsPrivateChange = {},
			onLockedClick = {},
		)
	}
}
