package app.purecipes.shared.ui.component.atom

import androidx.compose.material3.ButtonColors
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import app.purecipes.shared.ui.component.usesNativeIosBars
import app.purecipes.shared.ui.theme.PurecipesTheme
import com.mohamedrejeb.calf.ui.button.CupertinoButton
import com.mohamedrejeb.calf.ui.button.CupertinoButtonDefaults

@Composable
fun PurecipesTextButton(
	text: String,
	onClick: () -> Unit,
	modifier: Modifier = Modifier,
	enabled: Boolean = true,
	isPlaceholder: Boolean = false,
	colors: ButtonColors = ButtonDefaults.textButtonColors(),
) {
	val isEnabled = enabled && !isPlaceholder
	if (usesNativeIosBars()) {
		CupertinoButton(
			onClick = onClick,
			enabled = isEnabled,
			modifier = modifier,
			colors = CupertinoButtonDefaults.plainButtonColors(
				contentColor = colors.contentColor,
				disabledContentColor = colors.disabledContentColor,
			),
			contentPadding = CupertinoButtonDefaults.PlainContentPadding,
		) {
			Text(
				text = text,
				modifier = Modifier.purecipesPlaceholder(visible = isPlaceholder),
				style = PurecipesTheme.typography.labelLarge,
			)
		}
	} else {
		TextButton(
			onClick = onClick,
			enabled = isEnabled,
			modifier = modifier,
			colors = colors,
		) {
			Text(
				text = text,
				modifier = Modifier.purecipesPlaceholder(visible = isPlaceholder),
				style = PurecipesTheme.typography.labelLarge,
			)
		}
	}
}

@Preview
@Composable
private fun PurecipesTextButtonLightPreview() {
	PurecipesTheme(darkTheme = false) {
		Surface {
			PurecipesTextButton(
				text = "Add to cookbook",
				onClick = {},
			)
		}
	}
}

@Preview
@Composable
private fun PurecipesTextButtonDarkPreview() {
	PurecipesTheme(darkTheme = true) {
		Surface {
			PurecipesTextButton(
				text = "Add to cookbook",
				onClick = {},
			)
		}
	}
}
