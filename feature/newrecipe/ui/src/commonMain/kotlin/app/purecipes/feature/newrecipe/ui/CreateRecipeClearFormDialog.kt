package app.purecipes.feature.newrecipe.ui

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import app.purecipes.shared.ui.component.atom.PurecipesButton
import app.purecipes.shared.ui.component.atom.PurecipesTextButton
import com.mohamedrejeb.calf.ui.dialog.AdaptiveAlertDialog
import com.mohamedrejeb.calf.ui.dialog.uikit.AlertDialogIosActionStyle

internal const val CLEAR_FORM_DIALOG_CONFIRM_TAG = "createRecipeClearFormDialogConfirm"

@Composable
internal fun CreateRecipeClearFormDialog(
	isEditing: Boolean,
	onDismiss: () -> Unit,
	onConfirm: () -> Unit,
) {
	val title = if (isEditing) {
		"Start new recipe?"
	} else {
		"Clear form?"
	}
	val message = if (isEditing) {
		"Are you sure you want to start a new recipe? Unsaved changes will be lost."
	} else {
		"Are you sure you want to clear this recipe? All entered data will be lost."
	}
	val confirmLabel = if (isEditing) {
		"Start new"
	} else {
		"Clear form"
	}

	AdaptiveAlertDialog(
		onConfirm = onConfirm,
		onDismiss = onDismiss,
		confirmText = confirmLabel,
		dismissText = "Cancel",
		title = title,
		text = message,
		materialConfirmButton = {
			PurecipesButton(
				text = confirmLabel,
				onClick = onConfirm,
				modifier = Modifier.testTag(CLEAR_FORM_DIALOG_CONFIRM_TAG),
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
