package app.purecipes.feature.library.ui.cookbooks

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import app.purecipes.feature.library.domain.CookbookNameSuggestions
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
import kotlinx.collections.immutable.ImmutableList

internal const val CREATE_COOKBOOK_DIALOG_INPUT_TAG = "createCookbookDialogInput"

@Composable
internal fun CreateCookbookDialog(
	existingCookbookNames: ImmutableList<String>,
	name: String,
	isLoading: Boolean,
	errorMessage: String?,
	onNameChange: (String) -> Unit,
	onDismiss: () -> Unit,
	onConfirm: (String) -> Unit,
) {
	val existingCookbookNamesNormalized = remember(existingCookbookNames) {
		existingCookbookNames
			.map { it.trim().lowercase() }
			.toSet()
	}
	val suggestionNames = remember(existingCookbookNamesNormalized) {
		CookbookNameSuggestions.values.filter { suggestion ->
			suggestion.trim().lowercase() !in existingCookbookNamesNormalized
		}
	}
	AdaptiveBasicAlertDialog(
		onDismissRequest = onDismiss,
		iosProperties = rememberAlertDialogIosProperties(
			title = "New cookbook",
			text = errorMessage.orEmpty(),
			actions = listOf(
				AlertDialogIosAction(
					title = "Create",
					style = AlertDialogIosActionStyle.Default,
					onClick = { onConfirm(name) },
					enabled = !isLoading && name.trim().isNotEmpty(),
				),
				AlertDialogIosAction(
					title = "Cancel",
					style = AlertDialogIosActionStyle.Cancel,
					onClick = onDismiss,
				),
			),
			textFields = listOf(
				AlertDialogIosTextField(
					placeholder = "Name",
					initialValue = name,
					onValueChange = onNameChange,
				),
			),
		),
		materialContent = {
			AlertDialog(
				onDismissRequest = onDismiss,
				confirmButton = {
					PurecipesButton(
						text = "Create",
						onClick = { onConfirm(name) },
						enabled = !isLoading && name.trim().isNotEmpty(),
					)
				},
				dismissButton = {
					PurecipesTextButton(
						text = "Cancel",
						onClick = onDismiss,
					)
				},
				title = { Text(text = "New cookbook") },
				text = {
					Column(verticalArrangement = Arrangement.spacedBy(PurecipesTheme.space.s)) {
						LazyRow(
							horizontalArrangement = Arrangement.spacedBy(PurecipesTheme.space.s),
							modifier = Modifier.fillMaxWidth(),
						) {
							items(suggestionNames, key = { it }) { suggestion ->
								FilterChip(
									selected = false,
									onClick = { onNameChange(suggestion) },
									label = { Text(text = suggestion) },
								)
							}
						}
						OutlinedTextField(
							value = name,
							onValueChange = onNameChange,
							modifier = Modifier
								.fillMaxWidth()
								.testTag(CREATE_COOKBOOK_DIALOG_INPUT_TAG),
							label = { Text(text = "Name") },
							singleLine = true,
						)
						errorMessage?.let { ErrorText(text = it) }
						if (isLoading) {
							AdaptiveCircularProgressIndicator(modifier = Modifier.size(PurecipesTheme.space.l))
						}
					}
				},
			)
		},
	)
}
