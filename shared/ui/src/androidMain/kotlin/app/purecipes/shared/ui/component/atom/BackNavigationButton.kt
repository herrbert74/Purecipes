package app.purecipes.shared.ui.component.atom

import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import app.purecipes.shared.ui.icon.AppIcons
import com.mohamedrejeb.calf.ui.button.AdaptiveIconButton
import org.jetbrains.compose.resources.stringResource
import purecipes.shared.ui.generated.resources.Res
import purecipes.shared.ui.generated.resources.navigate_up

@Composable
actual fun BackNavigationButton(onBack: () -> Unit, modifier: Modifier) {
	AdaptiveIconButton(onClick = onBack, modifier = modifier) {
		Icon(
			imageVector = AppIcons.ArrowBack,
			contentDescription = stringResource(Res.string.navigate_up),
		)
	}
}
