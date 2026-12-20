package app.purecipes.shared.ui.component.atom

import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.material3.IconButtonColors
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import com.mohamedrejeb.calf.ui.button.AdaptiveIconButton

@Composable
fun PurecipesIconButton(
	onClick: () -> Unit,
	modifier: Modifier = Modifier,
	enabled: Boolean = true,
	colors: IconButtonColors = IconButtonDefaults.iconButtonColors(),
	content: @Composable () -> Unit,
) {
	AdaptiveIconButton(
		onClick = onClick,
		modifier = modifier,
		enabled = enabled,
		colors = colors,
		interactionSource = remember { MutableInteractionSource() },
		content = content,
	)
}
