package app.purecipes.feature.newrecipe.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.error
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import app.purecipes.shared.ui.component.atom.PurecipesButton
import app.purecipes.shared.ui.component.atom.PurecipesTextButton
import app.purecipes.shared.ui.icon.AppIcons
import app.purecipes.shared.ui.theme.PurecipesTheme
import com.mohamedrejeb.calf.ui.button.AdaptiveButton
import com.mohamedrejeb.calf.ui.button.AdaptiveIconButton
import com.mohamedrejeb.calf.ui.dialog.AdaptiveBasicAlertDialog
import com.mohamedrejeb.calf.ui.dialog.uikit.AlertDialogIosAction
import com.mohamedrejeb.calf.ui.dialog.uikit.AlertDialogIosActionStyle
import com.mohamedrejeb.calf.ui.dialog.uikit.AlertDialogIosTextField
import com.mohamedrejeb.calf.ui.dialog.uikit.rememberAlertDialogIosProperties

internal const val INGREDIENTS_ADD_BUTTON_TAG = "createRecipeAddIngredientButton"
internal const val INGREDIENTS_PASTE_BUTTON_TAG = "createRecipePasteIngredientsButton"
internal const val INGREDIENTS_PASTE_FIELD_TAG = "createRecipePasteIngredientsField"
internal const val INGREDIENT_AMOUNT_FIELD_TAG_PREFIX = "createRecipeIngredientAmountField"
internal const val INGREDIENT_NAME_FIELD_TAG_PREFIX = "createRecipeIngredientNameField"
internal const val INGREDIENT_OPTIONAL_TAG_PREFIX = "createRecipeIngredientOptional"
internal const val INGREDIENT_ROW_TAG_PREFIX = "createRecipeIngredientRow"
internal const val INGREDIENT_UNIT_FIELD_TAG_PREFIX = "createRecipeIngredientUnitField"

@Composable
internal fun CreateRecipeIngredientsSection(
	ingredientRows: IngredientRowsState,
	suggestedUnits: SuggestedIngredientUnits,
	fieldErrors: CreateRecipeFieldErrors,
	showPasteDialog: Boolean,
	pasteText: String,
	onRowChange: (Int, IngredientRowInput) -> Unit,
	onAddRowClick: () -> Unit,
	onRemoveRowClick: (Int) -> Unit,
	onAddAlternativeClick: (Int) -> Unit,
	onRemoveAlternativeClick: (Int, Int) -> Unit,
	onPasteLines: (String) -> Unit,
	onShowPasteDialog: () -> Unit,
	onPasteTextChange: (String) -> Unit,
	onDismissPasteDialog: () -> Unit,
) {
	val addButtonBringIntoViewRequester = remember { BringIntoViewRequester() }
	var previousRowCount by remember { mutableIntStateOf(ingredientRows.items.size) }
	val expandedRows = remember { mutableStateMapOf(0 to true) }

	LaunchedEffect(fieldErrors.unnamedIngredientIndexes) {
		fieldErrors.unnamedIngredientIndexes.forEach { index ->
			expandedRows[index] = true
		}
	}
	LaunchedEffect(ingredientRows.items.size) {
		if (ingredientRows.items.size > previousRowCount) {
			expandedRows[ingredientRows.items.lastIndex] = true
			addButtonBringIntoViewRequester.bringIntoView()
		}
		previousRowCount = ingredientRows.items.size
	}

	Column(verticalArrangement = Arrangement.spacedBy(PurecipesTheme.space.s)) {
		Row(
			modifier = Modifier.fillMaxWidth(),
			horizontalArrangement = Arrangement.SpaceBetween,
			verticalAlignment = Alignment.CenterVertically,
		) {
			Text(
				text = "Ingredients",
				style = PurecipesTheme.typography.titleMedium,
			)
			PurecipesTextButton(
				text = "Paste list",
				onClick = onShowPasteDialog,
				modifier = Modifier.testTag(INGREDIENTS_PASTE_BUTTON_TAG),
			)
		}

		Column(verticalArrangement = Arrangement.spacedBy(PurecipesTheme.space.m)) {
			ingredientRows.items.forEachIndexed { index, row ->
				val expanded = expandedRows[index] == true
				IngredientRowEditor(
					index = index,
					row = row,
					suggestedUnits = suggestedUnits,
					nameError = fieldErrors.ingredientNameError(index),
					expanded = expanded,
					canRemove = ingredientRows.items.size > 1,
					onExpandToggle = {
						expandedRows[index] = !expanded
					},
					onRowChange = { onRowChange(index, it) },
					onRemoveRowClick = { onRemoveRowClick(index) },
					onAddAlternativeClick = { onAddAlternativeClick(index) },
					onRemoveAlternativeClick = { altIndex ->
						onRemoveAlternativeClick(index, altIndex)
					},
				)
			}
		}

		AdaptiveButton(
			onClick = {
				val newIndex = ingredientRows.items.size
				expandedRows.keys.toList().forEach { index ->
					expandedRows[index] = false
				}
				expandedRows[newIndex] = true
				onAddRowClick()
			},
			modifier = Modifier
				.fillMaxWidth()
				.bringIntoViewRequester(addButtonBringIntoViewRequester)
				.testTag(INGREDIENTS_ADD_BUTTON_TAG),
			colors = ButtonDefaults.filledTonalButtonColors(),
			elevation = ButtonDefaults.filledTonalButtonElevation(),
		) {
			Text(text = "Add ingredient")
		}
	}

	if (showPasteDialog) {
		PasteIngredientsDialog(
			pasteText = pasteText,
			onPasteTextChange = onPasteTextChange,
			onDismiss = onDismissPasteDialog,
			onConfirm = { pasted ->
				onPasteLines(pasted)
				onDismissPasteDialog()
			},
		)
	}
}

@Composable
private fun IngredientRowEditor(
	index: Int,
	row: IngredientRowInput,
	suggestedUnits: SuggestedIngredientUnits,
	nameError: String?,
	expanded: Boolean,
	canRemove: Boolean,
	onExpandToggle: () -> Unit,
	onRowChange: (IngredientRowInput) -> Unit,
	onRemoveRowClick: () -> Unit,
	onAddAlternativeClick: () -> Unit,
	onRemoveAlternativeClick: (Int) -> Unit,
) {
	val headline = IngredientRowComposer.collapsedHeadline(index = index, row = row)
	val editorVisibility = remember { MutableTransitionState(expanded) }
	if (editorVisibility.targetState != expanded) {
		editorVisibility.targetState = expanded
	}
	val chevronRotation by animateFloatAsState(
		targetValue = if (expanded) 180f else 0f,
		label = "ingredientChevron",
	)
	val expandLabel = if (expanded) {
		"Collapse ingredient ${index + 1}"
	} else {
		"Expand ingredient ${index + 1}"
	}

	Card(
		modifier = Modifier
			.fillMaxWidth()
			.animateContentSize(),
		colors = CardDefaults.cardColors(
			containerColor = PurecipesTheme.colorScheme.surfaceContainerLow,
		),
	) {
		Row(
			modifier = Modifier.fillMaxWidth(),
			verticalAlignment = Alignment.CenterVertically,
		) {
			Row(
				modifier = Modifier
					.weight(1f)
					.clickable(onClick = onExpandToggle)
					.semantics(mergeDescendants = true) {}
					.testTag("$INGREDIENT_ROW_TAG_PREFIX$index")
					.padding(
						start = PurecipesTheme.space.m,
						top = PurecipesTheme.space.s,
						bottom = PurecipesTheme.space.s,
						end = PurecipesTheme.space.s,
					),
				verticalAlignment = Alignment.CenterVertically,
			) {
				Text(
					text = headline,
					modifier = Modifier.weight(1f),
					maxLines = 1,
					overflow = TextOverflow.Ellipsis,
					style = PurecipesTheme.typography.bodyLarge,
				)
				Box(
					modifier = Modifier.size(PurecipesTheme.space.xxl),
					contentAlignment = Alignment.Center,
				) {
					Icon(
						imageVector = AppIcons.ExpandMore,
						contentDescription = expandLabel,
						modifier = Modifier.rotate(chevronRotation),
					)
				}
			}
			if (canRemove) {
				AdaptiveIconButton(onClick = onRemoveRowClick) {
					Icon(
						imageVector = AppIcons.Delete,
						contentDescription = "Remove ingredient ${index + 1}",
					)
				}
			}
		}
		AnimatedVisibility(
			visibleState = editorVisibility,
			enter = fadeIn() + expandVertically(),
			exit = fadeOut() + shrinkVertically(),
		) {
			Column {
				HorizontalDivider()
				IngredientExpandedEditor(
					index = index,
					row = row,
					suggestedUnits = suggestedUnits,
					nameError = nameError,
					onRowChange = onRowChange,
					onAddAlternativeClick = onAddAlternativeClick,
					onRemoveAlternativeClick = onRemoveAlternativeClick,
				)
			}
		}
	}
}

@Composable
private fun IngredientExpandedEditor(
	index: Int,
	row: IngredientRowInput,
	suggestedUnits: SuggestedIngredientUnits,
	nameError: String?,
	onRowChange: (IngredientRowInput) -> Unit,
	onAddAlternativeClick: () -> Unit,
	onRemoveAlternativeClick: (Int) -> Unit,
) {
	Column(
		modifier = Modifier
			.fillMaxWidth()
			.padding(
				start = PurecipesTheme.space.m,
				top = PurecipesTheme.space.s,
				end = PurecipesTheme.space.m,
				bottom = PurecipesTheme.space.s,
			),
		verticalArrangement = Arrangement.spacedBy(PurecipesTheme.space.s),
	) {
		IngredientPartFields(
			part = row.primary,
			suggestedUnits = suggestedUnits,
			amountTestTag = "$INGREDIENT_AMOUNT_FIELD_TAG_PREFIX$index",
			nameTestTag = "$INGREDIENT_NAME_FIELD_TAG_PREFIX$index",
			unitTestTag = "$INGREDIENT_UNIT_FIELD_TAG_PREFIX$index",
			nameError = nameError,
			onPartChange = { primary -> onRowChange(row.copy(primary = primary)) },
		)
		row.alternatives.forEachIndexed { altIndex, alternative ->
			Text(
				text = "or",
				style = PurecipesTheme.typography.labelMedium,
				color = PurecipesTheme.colorScheme.onSurfaceVariant,
				modifier = Modifier.padding(start = PurecipesTheme.space.xs),
			)
			IngredientPartFields(
				part = alternative,
				suggestedUnits = suggestedUnits,
				amountTestTag = "${INGREDIENT_AMOUNT_FIELD_TAG_PREFIX}${index}Alt$altIndex",
				nameTestTag = "${INGREDIENT_NAME_FIELD_TAG_PREFIX}${index}Alt$altIndex",
				unitTestTag = "${INGREDIENT_UNIT_FIELD_TAG_PREFIX}${index}Alt$altIndex",
				onPartChange = { updated ->
					val alternatives = row.alternatives.toMutableList()
					alternatives[altIndex] = updated
					onRowChange(row.copy(alternatives = alternatives))
				},
				trailing = {
					AdaptiveIconButton(onClick = { onRemoveAlternativeClick(altIndex) }) {
						Icon(
							imageVector = AppIcons.Delete,
							contentDescription = "Remove alternative",
						)
					}
				},
			)
		}
		PurecipesTextButton(
			text = "Add alternative",
			onClick = onAddAlternativeClick,
			modifier = Modifier.defaultMinSize(minHeight = PurecipesTheme.space.xxl),
		)
		IngredientOptionalControl(
			checked = row.isOptional,
			onCheckedChange = { checked -> onRowChange(row.copy(isOptional = checked)) },
			modifier = Modifier.testTag("$INGREDIENT_OPTIONAL_TAG_PREFIX$index"),
		)
	}
}

@Composable
private fun IngredientPartFields(
	part: IngredientPartInput,
	suggestedUnits: SuggestedIngredientUnits,
	amountTestTag: String,
	nameTestTag: String,
	unitTestTag: String,
	onPartChange: (IngredientPartInput) -> Unit,
	trailing: @Composable (() -> Unit)? = null,
	nameError: String? = null,
) {
	Column(
		modifier = Modifier.fillMaxWidth(),
		verticalArrangement = Arrangement.spacedBy(PurecipesTheme.space.s),
	) {
		Row(
			modifier = Modifier.fillMaxWidth(),
			horizontalArrangement = Arrangement.spacedBy(PurecipesTheme.space.s),
			verticalAlignment = Alignment.CenterVertically,
		) {
			DenseOutlinedTextField(
				value = part.amount,
				onValueChange = { nextAmount ->
					if (IngredientRowComposer.isAllowedAmountInput(nextAmount)) {
						onPartChange(part.copy(amount = nextAmount))
					}
				},
				modifier = Modifier
					.weight(1f)
					.testTag(amountTestTag),
				label = { Text(text = "Amount") },
				keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
			)
			IngredientUnitField(
				value = part.unit,
				suggestedUnits = suggestedUnits,
				onValueChange = { onPartChange(part.copy(unit = it)) },
				modifier = Modifier.weight(1f),
				testTag = unitTestTag,
			)
		}
		Row(
			modifier = Modifier.fillMaxWidth(),
			horizontalArrangement = Arrangement.spacedBy(PurecipesTheme.space.s),
			verticalAlignment = Alignment.CenterVertically,
		) {
			DenseOutlinedTextField(
				value = part.name,
				onValueChange = { onPartChange(part.copy(name = it)) },
				modifier = Modifier
					.weight(1f)
					.semantics {
						if (nameError != null) {
							error(nameError)
						}
					}
					.testTag(nameTestTag),
				label = { Text(text = "Ingredient") },
				isError = nameError != null,
				supportingText = nameError?.let { message ->
					{ Text(text = message) }
				},
			)
			trailing?.invoke()
		}
	}
}

@Composable
private fun PasteIngredientsDialog(
	pasteText: String,
	onPasteTextChange: (String) -> Unit,
	onDismiss: () -> Unit,
	onConfirm: (String) -> Unit,
) {
	AdaptiveBasicAlertDialog(
		onDismissRequest = onDismiss,
		iosProperties = rememberAlertDialogIosProperties(
			title = "Paste ingredient list",
			text = "Use optional: and or the same way as before.",
			actions = listOf(
				AlertDialogIosAction(
					title = "Paste",
					style = AlertDialogIosActionStyle.Default,
					onClick = { onConfirm(pasteText) },
					enabled = pasteText.isNotBlank(),
				),
				AlertDialogIosAction(
					title = "Cancel",
					style = AlertDialogIosActionStyle.Cancel,
					onClick = onDismiss,
				),
			),
			textFields = listOf(
				AlertDialogIosTextField(
					placeholder = "One ingredient per line",
					initialValue = pasteText,
					onValueChange = onPasteTextChange,
				),
			),
		),
		materialContent = {
			AlertDialog(
				onDismissRequest = onDismiss,
				confirmButton = {
					PurecipesButton(
						text = "Paste",
						onClick = { onConfirm(pasteText) },
						enabled = pasteText.isNotBlank(),
					)
				},
				dismissButton = {
					PurecipesTextButton(
						text = "Cancel",
						onClick = onDismiss,
					)
				},
				title = { Text(text = "Paste ingredient list") },
				text = {
					OutlinedTextField(
						value = pasteText,
						onValueChange = onPasteTextChange,
						modifier = Modifier
							.fillMaxWidth()
							.testTag(INGREDIENTS_PASTE_FIELD_TAG),
						label = { Text(text = "One ingredient per line") },
						supportingText = {
							Text(text = "Use optional: and or the same way as before.")
						},
						minLines = 5,
					)
				},
			)
		},
	)
}

@Preview(showBackground = true)
@Composable
private fun CreateRecipeIngredientsSectionPreview() {
	PurecipesTheme {
		CreateRecipeIngredientsSection(
			ingredientRows = IngredientRowsState(
				items = listOf(
					IngredientRowInput(
						primary = IngredientPartInput(
							amount = "400",
							unit = "g",
							name = "spaghetti",
						),
						isOptional = true,
					),
					IngredientRowInput(
						primary = IngredientPartInput(
							amount = "2",
							name = "tomatoes",
						),
					),
				),
			),
			suggestedUnits = SuggestedIngredientUnits(
				items = listOf("g", "kg", "ml", "l"),
			),
			fieldErrors = CreateRecipeFieldErrors(),
			showPasteDialog = false,
			pasteText = "",
			onRowChange = { _, _ -> },
			onAddRowClick = {},
			onRemoveRowClick = {},
			onAddAlternativeClick = {},
			onRemoveAlternativeClick = { _, _ -> },
			onPasteLines = {},
			onShowPasteDialog = {},
			onPasteTextChange = {},
			onDismissPasteDialog = {},
		)
	}
}
