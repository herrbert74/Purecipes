package app.purecipes.feature.search.ui

import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import app.purecipes.shared.ui.component.atom.PurecipesIconButton
import app.purecipes.shared.ui.icon.AppIcons
import app.purecipes.shared.ui.theme.PurecipesTheme
import org.jetbrains.compose.resources.stringResource
import purecipes.shared.ui.generated.resources.Res
import purecipes.shared.ui.generated.resources.open_filters

@Composable
internal actual fun RecipeSearchOpenFiltersButton(
	hasActiveFilters: Boolean,
	onClick: () -> Unit,
	modifier: Modifier,
) {
	PurecipesIconButton(
		onClick = onClick,
		modifier = modifier.testTag(RECIPE_SEARCH_OPEN_FILTERS_BUTTON_TAG),
	) {
		Icon(
			imageVector = AppIcons.FilterList,
			contentDescription = stringResource(Res.string.open_filters),
			tint = if (hasActiveFilters) {
				PurecipesTheme.colorScheme.primary
			} else {
				PurecipesTheme.colorScheme.onSurfaceVariant
			},
		)
	}
}
