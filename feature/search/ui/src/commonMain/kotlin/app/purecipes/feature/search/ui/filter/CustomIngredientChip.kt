package app.purecipes.feature.search.ui.filter

import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.InputChip
import androidx.compose.material3.InputChipDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import app.purecipes.shared.ui.icon.AppIcons
import app.purecipes.shared.ui.theme.PurecipesTheme
import com.mohamedrejeb.calf.ui.button.AdaptiveIconButton
import org.jetbrains.compose.resources.stringResource
import purecipes.shared.ui.generated.resources.Res
import purecipes.shared.ui.generated.resources.ingredient_state_excluded
import purecipes.shared.ui.generated.resources.ingredient_state_included
import purecipes.shared.ui.generated.resources.ingredient_state_neutral
import purecipes.shared.ui.generated.resources.remove_ingredient

internal const val CUSTOM_INGREDIENT_REMOVE_BUTTON_TAG_PREFIX = "customIngredientRemove"
internal const val CUSTOM_INGREDIENT_CHIP_TAG_PREFIX = "customIngredientChip"

internal fun customIngredientRemoveTag(item: String): String =
	"$CUSTOM_INGREDIENT_REMOVE_BUTTON_TAG_PREFIX:$item"

internal fun customIngredientChipTag(item: String): String =
	"$CUSTOM_INGREDIENT_CHIP_TAG_PREFIX:${item.filter(Char::isLetterOrDigit)}"

@Composable
internal fun CustomIngredientChip(
	item: String,
	state: IngredientChipState,
	onToggle: () -> Unit,
	onRemove: () -> Unit,
	modifier: Modifier = Modifier,
) {
	val isExcluded = state == IngredientChipState.EXCLUDED
	val chipStateDescription = when (state) {
		IngredientChipState.NEUTRAL -> stringResource(Res.string.ingredient_state_neutral)
		IngredientChipState.SELECTED -> stringResource(Res.string.ingredient_state_included)
		IngredientChipState.EXCLUDED -> stringResource(Res.string.ingredient_state_excluded)
	}
	val chipColors = if (isExcluded) {
		InputChipDefaults.inputChipColors(
			selectedContainerColor = PurecipesTheme.colorScheme.errorContainer,
			selectedLabelColor = PurecipesTheme.colorScheme.onErrorContainer,
			selectedTrailingIconColor = PurecipesTheme.colorScheme.onErrorContainer,
		)
	} else {
		InputChipDefaults.inputChipColors()
	}

	InputChip(
		selected = state != IngredientChipState.NEUTRAL,
		onClick = onToggle,
		modifier = modifier.semantics { stateDescription = chipStateDescription },
		label = { Text(item) },
		trailingIcon = {
			AdaptiveIconButton(
				onClick = onRemove,
				modifier = Modifier
					.size(InputChipDefaults.IconSize)
					.testTag(customIngredientRemoveTag(item)),
			) {
				Icon(
					imageVector = AppIcons.Close,
					contentDescription = stringResource(Res.string.remove_ingredient, item),
					modifier = Modifier.size(InputChipDefaults.IconSize),
				)
			}
		},
		colors = chipColors,
	)
}
