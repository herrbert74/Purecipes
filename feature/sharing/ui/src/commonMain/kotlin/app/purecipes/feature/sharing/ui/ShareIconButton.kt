package app.purecipes.feature.sharing.ui

import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import app.purecipes.shared.ui.icon.AppIcons
import com.mohamedrejeb.calf.ui.button.AdaptiveIconButton

@Composable
fun ShareIconButton(
	onShare: () -> Unit,
	contentDescription: String,
	modifier: Modifier = Modifier,
) {
	AdaptiveIconButton(
		onClick = onShare,
		modifier = modifier,
	) {
		Icon(
			imageVector = AppIcons.Share,
			contentDescription = contentDescription,
		)
	}
}
