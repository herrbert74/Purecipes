package app.purecipes.shared.ui.component.atom

import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.mohamedrejeb.calf.ui.button.CupertinoButton
import com.mohamedrejeb.calf.ui.button.CupertinoButtonDefaults

@Composable
actual fun BackNavigationButton(onBack: () -> Unit, modifier: Modifier) {
	val colors = ButtonDefaults.textButtonColors()
	CupertinoButton(
		onClick = onBack,
		modifier = modifier,
		colors = CupertinoButtonDefaults.plainButtonColors(
			contentColor = colors.contentColor,
			disabledContentColor = colors.disabledContentColor,
		),
		contentPadding = CupertinoButtonDefaults.PlainContentPadding,
	) {
		Text(text = "Back")
	}
}
