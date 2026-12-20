package app.purecipes.feature.newrecipe.ui

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Devices
import androidx.compose.ui.tooling.preview.Preview
import app.purecipes.shared.ui.component.atom.PurecipesButton
import app.purecipes.shared.ui.component.molecule.AdaptiveScreenTopBar
import app.purecipes.shared.ui.component.molecule.EmptyStateContent
import app.purecipes.shared.ui.icon.AppIcons
import app.purecipes.shared.ui.theme.PurecipesTheme
import com.mohamedrejeb.calf.ui.navigation.AdaptiveScaffold

@Composable
internal fun UploadSignedOutContent(
	onRequestLogIn: () -> Unit,
	modifier: Modifier = Modifier,
) {
	EmptyStateContent(
		icon = AppIcons.Add,
		iconContentDescription = "Create recipe",
		title = "Sign in to upload recipes",
		description = "Recipe upload is tied to your account so you can edit your uploaded recipes later.",
		modifier = modifier,
		action = {
			PurecipesButton(
				text = "Go to Account",
				onClick = onRequestLogIn,
			)
		},
	)
}

@Preview(
	name = "Create recipe signed out light",
	device = Devices.PIXEL_4,
	showBackground = true,
	backgroundColor = 0xFFF5F5F5,
)
@Composable
private fun UploadSignedOutContentLightPreview() {
	PurecipesTheme(darkTheme = false) {
		AdaptiveScaffold(
			modifier = Modifier.fillMaxSize(),
			topBar = {
				AdaptiveScreenTopBar(title = "Create recipe")
			},
		) { innerPadding ->
			UploadSignedOutContent(
				onRequestLogIn = {},
				modifier = Modifier.padding(innerPadding).padding(PurecipesTheme.space.m),
			)
		}
	}
}
