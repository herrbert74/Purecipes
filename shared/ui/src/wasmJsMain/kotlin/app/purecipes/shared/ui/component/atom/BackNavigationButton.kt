package app.purecipes.shared.ui.component.atom

import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.mohamedrejeb.calf.ui.button.AdaptiveButton

@Composable
actual fun BackNavigationButton(onBack: () -> Unit, modifier: Modifier) {
	AdaptiveButton(
		onClick = onBack,
		modifier = modifier,
		colors = ButtonDefaults.textButtonColors(),
		elevation = null,
		contentPadding = ButtonDefaults.TextButtonContentPadding,
	) {
		Text(text = "Back")
	}
}
