package app.purecipes.feature.library.ui.myrecipes

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import app.purecipes.shared.ui.component.atom.PurecipesButton
import app.purecipes.shared.ui.component.atom.PurecipesTextButton
import com.mohamedrejeb.calf.ui.dialog.AdaptiveAlertDialog
import com.mohamedrejeb.calf.ui.dialog.uikit.AlertDialogIosActionStyle

internal const val DELETE_CREATED_RECIPE_DIALOG_CONFIRM_TAG = "deleteCreatedRecipeDialogConfirm"

@Composable
internal fun DeleteCreatedRecipeDialog(
	recipeName: String,
	onDismiss: () -> Unit,
	onConfirm: () -> Unit,
) {
	AdaptiveAlertDialog(
		onConfirm = onConfirm,
		onDismiss = onDismiss,
		confirmText = "Delete",
		dismissText = "Cancel",
		title = "Delete recipe?",
		text = "Are you sure you want to delete $recipeName?",
		materialConfirmButton = {
			PurecipesButton(
				text = "Delete",
				onClick = onConfirm,
				modifier = Modifier.testTag(DELETE_CREATED_RECIPE_DIALOG_CONFIRM_TAG),
			)
		},
		materialDismissButton = {
			PurecipesTextButton(
				text = "Cancel",
				onClick = onDismiss,
			)
		},
		iosConfirmButtonStyle = AlertDialogIosActionStyle.Destructive,
	)
}
