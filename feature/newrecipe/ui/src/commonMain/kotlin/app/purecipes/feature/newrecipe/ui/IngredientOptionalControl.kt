package app.purecipes.feature.newrecipe.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.tooling.preview.Preview
import app.purecipes.shared.ui.theme.PurecipesTheme

@Composable
internal fun IngredientOptionalControl(
	checked: Boolean,
	onCheckedChange: (Boolean) -> Unit,
	modifier: Modifier = Modifier,
) {
	Row(
		modifier = modifier
			.fillMaxWidth()
			.defaultMinSize(minHeight = PurecipesTheme.space.xxl)
			.toggleable(
				value = checked,
				role = Role.Checkbox,
				onValueChange = onCheckedChange,
			),
		verticalAlignment = Alignment.CenterVertically,
		horizontalArrangement = Arrangement.spacedBy(PurecipesTheme.space.s),
	) {
		Checkbox(
			checked = checked,
			onCheckedChange = null,
		)
		Text(
			text = "Optional",
			style = PurecipesTheme.typography.bodyLarge,
		)
	}
}

@Preview(showBackground = true)
@Composable
private fun IngredientOptionalControlPreview() {
	PurecipesTheme {
		IngredientOptionalControl(
			checked = true,
			onCheckedChange = {},
		)
	}
}
