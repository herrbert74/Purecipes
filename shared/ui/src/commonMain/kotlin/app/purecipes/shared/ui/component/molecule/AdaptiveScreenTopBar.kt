package app.purecipes.shared.ui.component.molecule

import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarColors
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.TopAppBarScrollBehavior
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import app.purecipes.shared.ui.component.atom.BackNavigationButton
import app.purecipes.shared.ui.component.atom.CloseNavigationButton
import app.purecipes.shared.ui.component.atom.headingSemantics
import app.purecipes.shared.ui.component.atom.includeInParentAccessibilityContainer
import com.mohamedrejeb.calf.ui.navigation.AdaptiveTopBar
import com.mohamedrejeb.calf.ui.navigation.UIKitUIBarButtonItem
import com.mohamedrejeb.calf.ui.navigation.UIKitUIBarButtonSystemItem
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf
import org.jetbrains.compose.resources.stringResource
import purecipes.shared.ui.generated.resources.Res
import purecipes.shared.ui.generated.resources.navigate_up

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AdaptiveScreenTopBar(
	title: String,
	modifier: Modifier = Modifier,
	onBack: (() -> Unit)? = null,
	useCloseNavigation: Boolean = false,
	titleContent: @Composable () -> Unit = {
		Text(
			text = title,
			modifier = Modifier.headingSemantics(),
		)
	},
	navigationIcon: (@Composable () -> Unit)? = null,
	actions: @Composable RowScope.() -> Unit = {},
	iosTrailingItems: ImmutableList<UIKitUIBarButtonItem> = persistentListOf(),
	scrollBehavior: TopAppBarScrollBehavior? = null,
	colors: TopAppBarColors = TopAppBarDefaults.topAppBarColors(),
	windowInsets: WindowInsets = TopAppBarDefaults.windowInsets,
) {
	val backLabel = stringResource(Res.string.navigate_up)
	AdaptiveTopBar(
		modifier = modifier.includeInParentAccessibilityContainer(),
		title = titleContent,
		navigationIcon = {
			when {
				navigationIcon != null -> navigationIcon()
				onBack != null && useCloseNavigation -> CloseNavigationButton(onClose = onBack)
				onBack != null -> BackNavigationButton(onBack = onBack)
			}
		},
		actions = actions,
		scrollBehavior = scrollBehavior,
		colors = colors,
		windowInsets = windowInsets,
		iosTitle = title,
		iosLeadingItems = if (onBack == null) {
			emptyList()
		} else if (useCloseNavigation) {
			listOf(
				UIKitUIBarButtonItem.systemItem(
					systemItem = UIKitUIBarButtonSystemItem.Close,
					onClick = onBack,
				),
			)
		} else {
			listOf(
				UIKitUIBarButtonItem.back(
					label = backLabel,
					onClick = onBack,
				),
			)
		},
		iosTrailingItems = iosTrailingItems,
	)
}
