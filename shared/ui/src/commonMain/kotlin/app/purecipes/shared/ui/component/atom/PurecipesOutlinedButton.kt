package app.purecipes.shared.ui.component.atom

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ButtonColors
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import app.purecipes.shared.ui.component.usesNativeIosBars
import app.purecipes.shared.ui.theme.PurecipesTheme
import com.mohamedrejeb.calf.ui.button.AdaptiveButton
import com.mohamedrejeb.calf.ui.button.CupertinoButton
import com.mohamedrejeb.calf.ui.button.CupertinoButtonDefaults

@Composable
fun PurecipesOutlinedButton(
	text: String,
	onClick: () -> Unit,
	modifier: Modifier = Modifier,
	enabled: Boolean = true,
	colors: ButtonColors = ButtonDefaults.outlinedButtonColors(),
) {
	if (usesNativeIosBars()) {
		CupertinoButton(
			modifier = modifier.fillMaxWidth(),
			onClick = onClick,
			enabled = enabled,
			colors = CupertinoButtonDefaults.borderedButtonColors(
				containerColor = colors.contentColor.copy(alpha = 0.15f),
				contentColor = colors.contentColor,
				disabledContainerColor = colors.disabledContentColor.copy(alpha = 0.1f),
				disabledContentColor = colors.disabledContentColor,
			),
		) {
			Text(
				text = text,
				style = PurecipesTheme.typography.labelLarge,
			)
		}
	} else {
		AdaptiveButton(
			modifier = modifier.fillMaxWidth(),
			onClick = onClick,
			enabled = enabled,
			colors = colors,
			elevation = null,
			border = ButtonDefaults.outlinedButtonBorder(enabled),
			shape = RoundedCornerShape(PurecipesButtonDefaults.pillCorner),
			contentPadding = PaddingValues(vertical = PurecipesTheme.space.s),
		) {
			Text(
				text = text,
				style = PurecipesTheme.typography.labelLarge,
			)
		}
	}
}

@Preview
@Composable
private fun PurecipesOutlinedButtonLightPreview() {
	PurecipesTheme(darkTheme = false) {
		Surface {
			PurecipesOutlinedButton(
				text = "Send Test Notification",
				onClick = {},
			)
		}
	}
}

@Preview
@Composable
private fun PurecipesOutlinedButtonDarkPreview() {
	PurecipesTheme(darkTheme = true) {
		Surface {
			PurecipesOutlinedButton(
				text = "Send Test Notification",
				onClick = {},
			)
		}
	}
}
