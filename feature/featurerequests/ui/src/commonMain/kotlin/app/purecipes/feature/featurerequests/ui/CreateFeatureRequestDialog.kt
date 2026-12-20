package app.purecipes.feature.featurerequests.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import app.purecipes.shared.ui.component.atom.ErrorText
import app.purecipes.shared.ui.component.atom.PurecipesButton
import app.purecipes.shared.ui.component.atom.PurecipesTextButton
import app.purecipes.shared.ui.theme.PurecipesTheme
import com.mohamedrejeb.calf.ui.dialog.AdaptiveBasicAlertDialog
import com.mohamedrejeb.calf.ui.dialog.uikit.AlertDialogIosAction
import com.mohamedrejeb.calf.ui.dialog.uikit.AlertDialogIosActionStyle
import com.mohamedrejeb.calf.ui.dialog.uikit.AlertDialogIosTextField
import com.mohamedrejeb.calf.ui.dialog.uikit.rememberAlertDialogIosProperties
import com.mohamedrejeb.calf.ui.progress.AdaptiveCircularProgressIndicator

internal const val CREATE_FEATURE_REQUEST_TITLE_INPUT_TAG = "createFeatureRequestTitleInput"

internal const val CREATE_FEATURE_REQUEST_DESCRIPTION_INPUT_TAG = "createFeatureRequestDescriptionInput"

private const val CREATE_FEATURE_REQUEST_DESCRIPTION_LINES = 4

@Composable
internal fun CreateFeatureRequestDialog(
	isLoading: Boolean,
	errorMessage: String?,
	onDismiss: () -> Unit,
	onConfirm: (title: String, description: String) -> Unit,
) {
	var titleField by remember { mutableStateOf("") }
	var descriptionField by remember { mutableStateOf("") }
	AdaptiveBasicAlertDialog(
		onDismissRequest = onDismiss,
		iosProperties = rememberAlertDialogIosProperties(
			title = "Request a feature",
			text = errorMessage.orEmpty(),
			actions = listOf(
				AlertDialogIosAction(
					title = "Submit",
					style = AlertDialogIosActionStyle.Default,
					onClick = { onConfirm(titleField, descriptionField) },
					enabled = !isLoading && titleField.trim().isNotEmpty() && descriptionField.trim().isNotEmpty(),
				),
				AlertDialogIosAction(
					title = "Cancel",
					style = AlertDialogIosActionStyle.Cancel,
					onClick = onDismiss,
				),
			),
			textFields = listOf(
				AlertDialogIosTextField(
					placeholder = "Title",
					initialValue = titleField,
					onValueChange = { titleField = it },
				),
				AlertDialogIosTextField(
					placeholder = "Description",
					initialValue = descriptionField,
					onValueChange = { descriptionField = it },
				),
			),
		),
		materialContent = {
			AlertDialog(
				onDismissRequest = onDismiss,
				confirmButton = {
					PurecipesButton(
						text = "Submit",
						onClick = { onConfirm(titleField, descriptionField) },
						enabled = !isLoading && titleField.trim().isNotEmpty() && descriptionField.trim().isNotEmpty(),
					)
				},
				dismissButton = {
					PurecipesTextButton(
						text = "Cancel",
						onClick = onDismiss,
					)
				},
				title = { Text(text = "Request a feature") },
				text = {
					Column(verticalArrangement = Arrangement.spacedBy(PurecipesTheme.space.s)) {
						OutlinedTextField(
							value = titleField,
							onValueChange = { titleField = it },
							modifier = Modifier
								.fillMaxWidth()
								.testTag(CREATE_FEATURE_REQUEST_TITLE_INPUT_TAG),
							label = { Text(text = "Title") },
							singleLine = true,
						)
						OutlinedTextField(
							value = descriptionField,
							onValueChange = { descriptionField = it },
							modifier = Modifier
								.fillMaxWidth()
								.testTag(CREATE_FEATURE_REQUEST_DESCRIPTION_INPUT_TAG),
							label = { Text(text = "Description") },
							minLines = CREATE_FEATURE_REQUEST_DESCRIPTION_LINES,
						)
						errorMessage?.let { ErrorText(text = it) }
						if (isLoading) {
							AdaptiveCircularProgressIndicator(
								modifier = Modifier.size(PurecipesTheme.space.l),
							)
						}
					}
				},
			)
		},
	)
}
