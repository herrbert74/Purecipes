package app.purecipes.feature.newrecipe.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.error
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import app.purecipes.shared.ui.icon.AppIcons
import app.purecipes.shared.ui.theme.PurecipesTheme
import kotlinx.coroutines.delay
import org.jetbrains.compose.resources.stringResource
import purecipes.shared.ui.generated.resources.Res
import purecipes.shared.ui.generated.resources.collapse_step
import purecipes.shared.ui.generated.resources.expand_step
import purecipes.shared.ui.generated.resources.move_step_down
import purecipes.shared.ui.generated.resources.move_step_up
import purecipes.shared.ui.generated.resources.remove_step
import purecipes.shared.ui.generated.resources.reorder_step
import purecipes.shared.ui.generated.resources.step_description_label
import kotlin.time.Duration.Companion.milliseconds

internal const val STEP_FIELD_TAG_PREFIX = "createRecipeStepField"
internal const val STEP_REORDER_BUTTON_TAG_PREFIX = "createRecipeReorderStepButton"
internal const val STEP_MOVE_UP_BUTTON_TAG_PREFIX = "createRecipeMoveStepUpButton"
internal const val STEP_MOVE_DOWN_BUTTON_TAG_PREFIX = "createRecipeMoveStepDownButton"
internal const val STEP_REMOVE_BUTTON_TAG_PREFIX = "createRecipeRemoveStepButton"
internal const val STEP_ADD_BUTTON_TAG = "createRecipeAddStepButton"
internal const val STEP_NEXT_STEP_CHIP_TAG_PREFIX = "createRecipeNextStepChip"

@Composable
internal fun CreateRecipeStepCard(
	index: Int,
	stepInput: String,
	expanded: Boolean,
	canMoveUp: Boolean,
	canMoveDown: Boolean,
	canRemove: Boolean,
	itemCount: Int,
	onExpandToggle: () -> Unit,
	onStepChange: (String) -> Unit,
	onMoveUpClick: () -> Unit,
	onMoveDownClick: () -> Unit,
	onRemoveClick: () -> Unit,
	onDragStart: () -> Unit,
	onDrag: (Float) -> Unit,
	onDragEnd: () -> Unit,
	focusRequester: FocusRequester,
	onStepActionClick: () -> Unit,
	modifier: Modifier = Modifier,
	isDragging: Boolean = false,
	errorMessage: String? = null,
	formActionChips: StepFormActionChips? = null,
	onLastStepFieldFocusChange: ((Boolean) -> Unit)? = null,
) {
	val stepNumber = index + 1
	val headline = stepInput.trim().lineSequence().firstOrNull().orEmpty().ifBlank { "Step $stepNumber" }
	var isStepFieldFocused by remember { mutableStateOf(false) }
	val stepEditorBringIntoViewRequester = remember { BringIntoViewRequester() }
	val isLastStep = index == itemCount - 1
	val imeBottom = WindowInsets.ime.getBottom(LocalDensity.current)
	val moveUpLabel = stringResource(Res.string.move_step_up, stepNumber)
	val moveDownLabel = stringResource(Res.string.move_step_down, stepNumber)
	val removeLabel = stringResource(Res.string.remove_step, stepNumber)
	val collapseLabel = stringResource(Res.string.collapse_step, stepNumber)
	val expandLabel = stringResource(Res.string.expand_step, stepNumber)
	val reorderLabel = stringResource(Res.string.reorder_step, stepNumber)
	val stepFieldLabel = stringResource(Res.string.step_description_label, stepNumber)
	val stepCustomActions = stepCardCustomActions(
		canMoveUp = canMoveUp,
		canMoveDown = canMoveDown,
		canRemove = canRemove,
		moveUpLabel = moveUpLabel,
		moveDownLabel = moveDownLabel,
		removeLabel = removeLabel,
		onMoveUpClick = onMoveUpClick,
		onMoveDownClick = onMoveDownClick,
		onRemoveClick = onRemoveClick,
	)

	val chevronRotation by animateFloatAsState(
		targetValue = if (expanded) 180f else 0f,
		label = "stepChevron",
	)
	val expandToggleLabel = if (expanded) collapseLabel else expandLabel

	LaunchedEffect(isStepFieldFocused, imeBottom) {
		if (isStepFieldFocused) {
			delay(STEP_FIELD_SCROLL_DELAY_MILLIS.milliseconds)
			stepEditorBringIntoViewRequester.bringIntoView()
		}
	}

	Card(
		modifier = modifier
			.fillMaxWidth()
			.animateContentSize(),
		colors = CardDefaults.cardColors(
			containerColor = PurecipesTheme.colorScheme.surfaceContainerLow,
		),
		elevation = if (isDragging) {
			CardDefaults.cardElevation(defaultElevation = PurecipesTheme.space.s)
		} else {
			CardDefaults.cardElevation()
		},
	) {
		Row(
			modifier = Modifier.fillMaxWidth(),
			verticalAlignment = Alignment.CenterVertically,
		) {
			Row(
				modifier = Modifier
					.weight(1f)
					.clickable(onClick = onExpandToggle)
					.semantics(mergeDescendants = true) {
						if (stepCustomActions.isNotEmpty()) {
							customActions = stepCustomActions
						}
					}
					.padding(
						start = PurecipesTheme.space.m,
						top = PurecipesTheme.space.s,
						bottom = PurecipesTheme.space.s,
						end = PurecipesTheme.space.s,
					),
				horizontalArrangement = Arrangement.spacedBy(PurecipesTheme.space.s),
				verticalAlignment = Alignment.CenterVertically,
			) {
				StepNumberBadge(stepNumber = stepNumber)
				Column(modifier = Modifier.weight(1f)) {
					Text(
						text = "Step $stepNumber",
						style = PurecipesTheme.typography.bodyLarge,
					)
					if (!expanded && headline != "Step $stepNumber") {
						Text(
							text = headline,
							maxLines = 2,
							overflow = TextOverflow.Ellipsis,
							style = PurecipesTheme.typography.bodyMedium,
							color = PurecipesTheme.colorScheme.onSurfaceVariant,
						)
					}
				}
				Icon(
					imageVector = AppIcons.ExpandMore,
					contentDescription = expandToggleLabel,
					modifier = Modifier.rotate(chevronRotation),
				)
			}
			StepDragHandle(
				index = index,
				contentDescription = reorderLabel,
				onDragStart = onDragStart,
				onDrag = onDrag,
				onDragEnd = onDragEnd,
			)
			if (canRemove) {
				IconButton(
					onClick = onRemoveClick,
					modifier = Modifier.testTag("$STEP_REMOVE_BUTTON_TAG_PREFIX$index"),
				) {
					Icon(
						imageVector = AppIcons.Delete,
						contentDescription = removeLabel,
					)
				}
			}
		}
		AnimatedVisibility(
			visible = expanded,
			enter = fadeIn() + expandVertically(),
			exit = fadeOut() + shrinkVertically(),
		) {
			Column {
				HorizontalDivider()
				Column(
					modifier = Modifier.padding(
						start = PurecipesTheme.space.m,
						top = PurecipesTheme.space.s,
						end = PurecipesTheme.space.m,
						bottom = PurecipesTheme.space.s,
					),
					verticalArrangement = Arrangement.spacedBy(PurecipesTheme.space.s),
				) {
					Row {
						IconButton(
							onClick = onMoveUpClick,
							enabled = canMoveUp,
							modifier = Modifier.testTag("$STEP_MOVE_UP_BUTTON_TAG_PREFIX$index"),
						) {
							Icon(
								imageVector = AppIcons.KeyboardArrowUp,
								contentDescription = moveUpLabel,
							)
						}
						IconButton(
							onClick = onMoveDownClick,
							enabled = canMoveDown,
							modifier = Modifier.testTag("$STEP_MOVE_DOWN_BUTTON_TAG_PREFIX$index"),
						) {
							Icon(
								imageVector = AppIcons.KeyboardArrowDown,
								contentDescription = moveDownLabel,
							)
						}
					}
					Column(
						modifier = Modifier.bringIntoViewRequester(stepEditorBringIntoViewRequester),
						verticalArrangement = Arrangement.spacedBy(PurecipesTheme.space.s),
					) {
						OutlinedTextField(
							value = stepInput,
							onValueChange = onStepChange,
							modifier = Modifier
								.fillMaxWidth()
								.focusRequester(focusRequester)
								.onFocusChanged { focusState ->
									isStepFieldFocused = focusState.isFocused
									if (isLastStep) {
										onLastStepFieldFocusChange?.invoke(focusState.isFocused)
									}
								}
								.semantics {
									if (errorMessage != null) {
										error(errorMessage)
									}
								}
								.testTag("$STEP_FIELD_TAG_PREFIX$index"),
							label = { Text(text = stepFieldLabel) },
							placeholder = { Text(text = "Describe this step") },
							isError = errorMessage != null,
							supportingText = errorMessage?.let { message ->
								{ Text(text = message) }
							},
							minLines = 2,
						)
						if (isStepFieldFocused) {
							StepFieldActionChips(
								isLastStep = isLastStep,
								stepIndex = index,
								onStepActionClick = onStepActionClick,
								formActionChips = formActionChips,
							)
						}
					}
				}
			}
		}
	}
}

@Composable
private fun StepFieldActionChips(
	isLastStep: Boolean,
	stepIndex: Int,
	onStepActionClick: () -> Unit,
	formActionChips: StepFormActionChips?,
) {
	val stepActionLabel = if (isLastStep) {
		"Add step"
	} else {
		"Next step"
	}
	val stepActionIcon = if (isLastStep) {
		AppIcons.Add
	} else {
		AppIcons.KeyboardArrowRight
	}
	val stepActionTestTag = if (isLastStep) {
		STEP_ADD_BUTTON_TAG
	} else {
		"$STEP_NEXT_STEP_CHIP_TAG_PREFIX$stepIndex"
	}

	Row(
		modifier = Modifier.horizontalScroll(rememberScrollState()),
		horizontalArrangement = Arrangement.spacedBy(PurecipesTheme.space.xs),
	) {
		AssistChip(
			onClick = onStepActionClick,
			label = { Text(text = stepActionLabel) },
			leadingIcon = {
				Icon(
					imageVector = stepActionIcon,
					contentDescription = null,
					modifier = Modifier.size(AssistChipDefaults.IconSize),
				)
			},
			modifier = Modifier.testTag(stepActionTestTag),
		)
		if (isLastStep && formActionChips != null) {
			AssistChip(
				onClick = formActionChips.onSaveClick,
				enabled = formActionChips.isSaveEnabled,
				label = { Text(text = formActionChips.saveLabel) },
				modifier = Modifier.testTag(SAVE_BUTTON_TAG),
			)
			AssistChip(
				onClick = formActionChips.onClearClick,
				enabled = formActionChips.isClearEnabled,
				label = { Text(text = formActionChips.clearLabel) },
				modifier = Modifier.testTag(CLEAR_BUTTON_TAG),
			)
		}
	}
}

private const val STEP_FIELD_SCROLL_DELAY_MILLIS = 150L

private fun stepCardCustomActions(
	canMoveUp: Boolean,
	canMoveDown: Boolean,
	canRemove: Boolean,
	moveUpLabel: String,
	moveDownLabel: String,
	removeLabel: String,
	onMoveUpClick: () -> Unit,
	onMoveDownClick: () -> Unit,
	onRemoveClick: () -> Unit,
): List<CustomAccessibilityAction> = buildList {
	if (canMoveUp) {
		add(
			CustomAccessibilityAction(label = moveUpLabel) {
				onMoveUpClick()
				true
			},
		)
	}
	if (canMoveDown) {
		add(
			CustomAccessibilityAction(label = moveDownLabel) {
				onMoveDownClick()
				true
			},
		)
	}
	if (canRemove) {
		add(
			CustomAccessibilityAction(label = removeLabel) {
				onRemoveClick()
				true
			},
		)
	}
}

@Composable
private fun StepNumberBadge(stepNumber: Int) {
	Surface(
		modifier = Modifier.size(PurecipesTheme.space.xl),
		shape = CircleShape,
		color = PurecipesTheme.colorScheme.primaryContainer,
	) {
		Box(contentAlignment = Alignment.Center) {
			Text(
				text = stepNumber.toString(),
				style = PurecipesTheme.typography.labelLarge,
				color = PurecipesTheme.colorScheme.onPrimaryContainer,
			)
		}
	}
}

@Composable
private fun StepDragHandle(
	index: Int,
	contentDescription: String,
	onDragStart: () -> Unit,
	onDrag: (Float) -> Unit,
	onDragEnd: () -> Unit,
) {
	Box(
		modifier = Modifier
			.size(PurecipesTheme.space.xxl)
			.testTag("$STEP_REORDER_BUTTON_TAG_PREFIX$index"),
		contentAlignment = Alignment.Center,
	) {
		Box(
			modifier = Modifier
				.matchParentSize()
				.pointerInput(index) {
					detectDragGesturesAfterLongPress(
						onDragStart = {
							onDragStart()
						},
						onDragEnd = onDragEnd,
						onDragCancel = onDragEnd,
						onDrag = { change, dragAmount ->
							change.consume()
							onDrag(dragAmount.y)
						},
					)
				},
		)
		Icon(
			imageVector = AppIcons.DragHandle,
			contentDescription = contentDescription,
			tint = PurecipesTheme.colorScheme.onSurfaceVariant,
		)
	}
}

@Preview(showBackground = true)
@Composable
private fun CreateRecipeStepCardPreview() {
	val focusRequester = remember { FocusRequester() }
	PurecipesTheme {
		CreateRecipeStepCard(
			index = 0,
			stepInput = "Bring a large pot of salted water to a boil.",
			expanded = true,
			canMoveUp = false,
			canMoveDown = true,
			canRemove = true,
			itemCount = 1,
			onExpandToggle = {},
			onStepChange = {},
			onMoveUpClick = {},
			onMoveDownClick = {},
			onRemoveClick = {},
			onDragStart = {},
			onDrag = {},
			onDragEnd = {},
			focusRequester = focusRequester,
			onStepActionClick = {},
		)
	}
}
