package app.purecipes.adminportal

import app.purecipes.backend.ai.recipe.DraftIngredientGroup
import app.purecipes.backend.ai.recipe.RecipeImageBrief
import app.purecipes.backend.ai.recipe.RecipeImagePromptBuilder
import app.purecipes.backend.ai.recipe.RecipeTextSimilarity
import app.purecipes.backend.ai.recipe.RecipeValidationSeverity
import app.purecipes.backend.ai.recipe.RecipeValidationWarning
import app.purecipes.backend.ai.recipe.SimilarityLevel
import app.purecipes.backend.ai.recipe.StepSimilarityScore
import app.purecipes.backend.db.RecipeDraftStatus
import app.purecipes.backend.drafts.RecipeDraftDetail
import app.purecipes.shared.domain.model.Appliance
import app.purecipes.shared.domain.model.CookingMethod
import app.purecipes.shared.domain.model.Cuisine
import app.purecipes.shared.domain.model.DietaryPreference
import app.purecipes.shared.domain.model.DifficultyLevel
import app.purecipes.shared.domain.model.MealType
import app.purecipes.shared.domain.model.MeasurementSystem
import kotlinx.html.ButtonType
import kotlinx.html.FlowContent
import kotlinx.html.FormMethod
import kotlinx.html.InputType
import kotlinx.html.a
import kotlinx.html.article
import kotlinx.html.button
import kotlinx.html.details
import kotlinx.html.div
import kotlinx.html.fieldSet
import kotlinx.html.form
import kotlinx.html.h1
import kotlinx.html.h3
import kotlinx.html.id
import kotlinx.html.img
import kotlinx.html.input
import kotlinx.html.label
import kotlinx.html.legend
import kotlinx.html.li
import kotlinx.html.ol
import kotlinx.html.option
import kotlinx.html.p
import kotlinx.html.progress
import kotlinx.html.select
import kotlinx.html.small
import kotlinx.html.span
import kotlinx.html.strong
import kotlinx.html.summary
import kotlinx.html.table
import kotlinx.html.tbody
import kotlinx.html.td
import kotlinx.html.textArea
import kotlinx.html.th
import kotlinx.html.thead
import kotlinx.html.tr
import kotlinx.html.ul

private const val WORKSPACE_ID = "editor-workspace"
private const val WORKSPACE_LOADING_ID = "workspace-loading"
private const val IMAGE_PANEL_ID = "image-panel"
private const val IMAGE_LOADING_ID = "image-loading"
private const val HX_POST = "hx-post"
private const val HX_DELETE = "hx-delete"
private const val HX_TARGET = "hx-target"
private const val HX_SWAP = "hx-swap"
private const val HX_CONFIRM = "hx-confirm"
private const val HX_INDICATOR = "hx-indicator"
private const val HX_DISABLED_ELT = "hx-disabled-elt"
private const val INGREDIENT_ROWS = "10"
private const val STEPS_ROWS = "12"
private const val DESCRIPTION_ROWS = "3"
private const val PLATING_NOTES_ROWS = "5"
private const val HERO_INGREDIENTS_ROWS = "4"
private const val NOTES_ROWS = "3"

data class EditorNotice(
	val message: String,
	val isError: Boolean = false,
)

fun FlowContent.renderDraftEditorPage(
	detail: RecipeDraftDetail,
	notice: EditorNotice? = null,
	imageCacheBuster: Long? = null,
	imageProviderLabel: String = "Gemini",
	returnToUrl: String = "/drafts",
) {
	p {
		a(href = returnToUrl, classes = "secondary") { +"← Back to Review Queue" }
	}
	renderDraftWorkspace(
		detail = detail,
		notice = notice,
		imageCacheBuster = imageCacheBuster,
		imageProviderLabel = imageProviderLabel,
		returnToUrl = returnToUrl,
	)
}

fun FlowContent.renderDraftWorkspace(
	detail: RecipeDraftDetail,
	notice: EditorNotice? = null,
	imageCacheBuster: Long? = null,
	imageProviderLabel: String = "Gemini",
	returnToUrl: String = "/drafts",
) {
	val record = detail.record
	div {
		id = WORKSPACE_ID
		div(classes = "editor-header") {
			div {
				h1 { +detail.displayTitle }
				div(classes = "muted-meta") {
					statusBadge(record.status)
					+" Draft #${record.id}"
					record.publishedRecipeId?.let { recipeId ->
						+" · Live recipe #$recipeId"
					}
					record.aiTextModel?.let { model ->
						+" · Text: $model"
					}
				}
			}
			renderActionBar(record.id, returnToUrl)
		}
		notice?.let { renderNoticeBanner(it) }
		renderLoadingBanner(
			elementId = WORKSPACE_LOADING_ID,
			message = "Working… AI step generation can take 10–30 seconds.",
		)
		renderWarningsPanel(record.validationWarnings)
		renderSideBySideComparisonPanel(detail)
		div(classes = "editor-grid") {
			div {
				renderImagePanel(
					detail = detail,
					imageCacheBuster = imageCacheBuster,
					imageProviderLabel = imageProviderLabel,
				)
				renderEditForm(detail = detail)
			}
			renderRawReferencePanel(detail = detail)
		}
	}
}

fun FlowContent.renderImagePanel(
	detail: RecipeDraftDetail,
	notice: EditorNotice? = null,
	imageCacheBuster: Long? = null,
	imageProviderLabel: String = "Gemini",
) {
	val record = detail.record
	article {
		id = IMAGE_PANEL_ID
		h3 { +"Dish Photo" }
		notice?.let { renderNoticeBanner(it) }
		renderLoadingBanner(
			elementId = IMAGE_LOADING_ID,
			message = "Generating dish photo with $imageProviderLabel… this can take 15–30 seconds.",
		)
		val resolvedUrl = resolvePortalImageUrl(record.generatedImageUrl)
		if (resolvedUrl != null) {
			val srcUrl = if (imageCacheBuster != null) "$resolvedUrl?v=$imageCacheBuster" else resolvedUrl
			img(src = srcUrl, alt = detail.displayTitle, classes = "preview-image")
			p(classes = "muted-meta") {
				+(record.generatedImageUrl.orEmpty())
				record.aiImageModel?.let { model -> +" · Model: $model" }
			}
		} else {
			p(classes = "muted-meta") { +"No generated Purecipes image yet." }
		}
		record.imageBrief?.takeIf(RecipeImageBrief::isNotBlank)?.let { brief ->
			renderImageBriefDetails(brief, detail)
		}
		button(type = ButtonType.button, classes = "secondary outline") {
			attributes[HX_POST] = "/drafts/${record.id}/generate-image"
			attributes[HX_TARGET] = "#$IMAGE_PANEL_ID"
			attributes[HX_SWAP] = "outerHTML"
			attributes[HX_INDICATOR] = "#$IMAGE_LOADING_ID"
			attributes[HX_DISABLED_ELT] = "this"
			+(if (resolvedUrl != null) "Regenerate Image" else "Generate Image")
		}
	}
}

private fun FlowContent.renderImageBriefDetails(brief: RecipeImageBrief, detail: RecipeDraftDetail) {
	val assembledPrompt = RecipeImagePromptBuilder.buildRequestForDraft(detail.record).prompt
	details {
		summary { small { +"AI Visual Plating Brief" } }
		if (brief.heroIngredients.isNotEmpty()) {
			p(classes = "muted-meta") {
				strong { +"Hero ingredients: " }
				+brief.heroIngredients.joinToString(", ")
			}
		}
		if (brief.platingNotes.isNotBlank()) {
			p(classes = "muted-meta") {
				strong { +"Plating: " }
				+brief.platingNotes
			}
		}
		if (brief.portionScale.isNotBlank()) {
			p(classes = "muted-meta") {
				strong { +"Scale: " }
				+brief.portionScale
			}
		}
		details {
			summary { small { +"Full image prompt sent to model" } }
			p(classes = "muted-meta") { +assembledPrompt }
		}
	}
}

private fun FlowContent.renderActionBar(draftId: Int, returnToUrl: String) {
	val deleteUrl = buildDraftEditorUrl(draftId = draftId, returnTo = returnToUrl)
	div(classes = "action-bar") {
		button(type = ButtonType.button, classes = "secondary") {
			attributes[HX_POST] = "/drafts/$draftId/generate-steps"
			attributes[HX_TARGET] = "#$WORKSPACE_ID"
			attributes[HX_SWAP] = "outerHTML"
			attributes[HX_INDICATOR] = "#$WORKSPACE_LOADING_ID"
			attributes[HX_DISABLED_ELT] = "this"
			+"Regenerate Steps"
		}
		button(type = ButtonType.button, classes = "secondary outline") {
			attributes[HX_POST] = "/drafts/$draftId/approve"
			attributes[HX_TARGET] = "#$WORKSPACE_ID"
			attributes[HX_SWAP] = "outerHTML"
			attributes[HX_INDICATOR] = "#$WORKSPACE_LOADING_ID"
			attributes[HX_DISABLED_ELT] = "this"
			+"Approve (Hold)"
		}
		button(type = ButtonType.button) {
			attributes[HX_POST] = "/drafts/$draftId/publish"
			attributes[HX_TARGET] = "#$WORKSPACE_ID"
			attributes[HX_SWAP] = "outerHTML"
			attributes[HX_INDICATOR] = "#$WORKSPACE_LOADING_ID"
			attributes[HX_DISABLED_ELT] = "this"
			+"Approve & Publish"
		}
		button(type = ButtonType.button, classes = "secondary outline") {
			attributes[HX_POST] = "/drafts/$draftId/reject"
			attributes[HX_TARGET] = "#$WORKSPACE_ID"
			attributes[HX_SWAP] = "outerHTML"
			attributes[HX_INDICATOR] = "#$WORKSPACE_LOADING_ID"
			attributes[HX_DISABLED_ELT] = "this"
			+"Reject"
		}
		button(type = ButtonType.button, classes = "contrast outline") {
			attributes[HX_DELETE] = deleteUrl
			attributes[HX_CONFIRM] = "Permanently delete draft #$draftId?"
			attributes[HX_DISABLED_ELT] = "this"
			+"Delete"
		}
	}
}

private fun FlowContent.renderLoadingBanner(elementId: String, message: String) {
	div(classes = "loading-banner htmx-indicator") {
		id = elementId
		span { +message }
		progress {}
	}
}

private fun FlowContent.renderNoticeBanner(notice: EditorNotice) {
	val cssClass = if (notice.isError) "notice notice-err" else "notice notice-ok"
	div(classes = cssClass) {
		+notice.message
	}
}

private fun FlowContent.renderWarningsPanel(warnings: List<RecipeValidationWarning>) {
	if (warnings.isEmpty()) {
		return
	}
	article(classes = "warnings-panel") {
		strong { +"AI Validation Warnings (${warnings.size})" }
		ul {
			warnings.forEach { warning ->
				li {
					val badgeClass = if (warning.severity == RecipeValidationSeverity.ERROR) {
						"badge badge-rejected"
					} else {
						"badge badge-warn"
					}
					span(classes = badgeClass) { +warning.category.name }
					+" ${warning.message}"
				}
			}
		}
	}
}

private fun FlowContent.renderSideBySideComparisonPanel(detail: RecipeDraftDetail) {
	val record = detail.record
	val rawIngredients = flattenIngredientLines(record.ingredientGroups)
	val generatedIngredients = flattenIngredientLines(record.generatedIngredientGroups)
	val rawSteps = if (record.rawInstructionSteps.isNotEmpty()) {
		record.rawInstructionSteps
	} else {
		record.rawInstructions?.lines()?.map(String::trim)?.filter(String::isNotBlank).orEmpty()
	}
	val generatedSteps = record.generatedInstructionSteps
	val similarity = RecipeTextSimilarity.compareSteps(
		rawInstructions = record.rawInstructions,
		rawSteps = record.rawInstructionSteps,
		generatedSteps = generatedSteps,
	)

	article(classes = "compare-panel") {
		div(classes = "compare-header") {
			strong { +"Side-by-Side Comparison" }
			div {
				similarity?.let { renderSimilarityBadges(it) }
			}
		}
		if (rawIngredients.isNotEmpty() || generatedIngredients.isNotEmpty()) {
			val rawCount = rawIngredients.count { !it.startsWith("## ") }
			val genCount = generatedIngredients.count { !it.startsWith("## ") }
			renderAlignedTable(
				title = "Ingredients",
				leftHeader = "Raw ($rawCount)",
				rightHeader = "Standardized ($genCount)",
				leftLines = rawIngredients,
				rightLines = generatedIngredients.ifEmpty { rawIngredients },
			)
		}
		if (rawSteps.isNotEmpty() || generatedSteps.isNotEmpty()) {
			renderAlignedTable(
				title = "Steps",
				leftHeader = "Raw (${rawSteps.size})",
				rightHeader = "Generated (${generatedSteps.size})",
				leftLines = rawSteps,
				rightLines = generatedSteps,
			)
		}
	}
}

private fun FlowContent.renderSimilarityBadges(score: StepSimilarityScore) {
	val overlapClass = when (score.level) {
		SimilarityLevel.LOW -> "badge badge-sim-low"
		SimilarityLevel.MODERATE -> "badge badge-sim-mod"
		SimilarityLevel.HIGH -> "badge badge-sim-high"
	}
	span(classes = overlapClass) { +"6-gram overlap: ${score.ngramOverlapPercent}%" }
	+" "
	span(classes = "badge badge-raw") { +"Word similarity: ${score.tokenOverlapPercent}%" }
	+" "
	span(classes = "badge badge-ai") { +"Steps: ${score.rawStepCount} → ${score.generatedStepCount}" }
}

private fun FlowContent.renderAlignedTable(
	title: String,
	leftHeader: String,
	rightHeader: String,
	leftLines: List<String>,
	rightLines: List<String>,
) {
	val rowCount = maxOf(leftLines.size, rightLines.size)
	details {
		open = true
		summary { strong { +title } }
		table(classes = "compare-table") {
			thead {
				tr {
					th(classes = "compare-idx") { +"#" }
					th { +leftHeader }
					th { +rightHeader }
				}
			}
			tbody {
				var itemNumber = 0
				for (index in 0 until rowCount) {
					val left = leftLines.getOrNull(index).orEmpty()
					val right = rightLines.getOrNull(index).orEmpty()
					val leftIsGroup = left.startsWith("## ")
					val rightIsGroup = right.startsWith("## ")
					val isBothGroup = leftIsGroup && rightIsGroup
					val displayNumber = if (isBothGroup) {
						""
					} else {
						itemNumber += 1
						itemNumber.toString()
					}
					val rowClass = when {
						isBothGroup -> "compare-group-row"
						left.trim() != right.trim() && right.isNotBlank() -> "compare-changed"
						else -> ""
					}
					tr(classes = rowClass) {
						td(classes = "compare-idx") { +displayNumber }
						renderCompareCell(left, leftIsGroup)
						renderCompareCell(right, rightIsGroup)
					}
				}
			}
		}
	}
}

private fun kotlinx.html.TR.renderCompareCell(text: String, isGroup: Boolean) {
	if (isGroup) {
		td(classes = "compare-group-cell") {
			strong { +text.removePrefix("## ") }
		}
	} else {
		td { +text }
	}
}

private fun flattenIngredientLines(groups: List<DraftIngredientGroup>): List<String> =
	groups.flatMapIndexed { index, group ->
		val trimmedName = group.name.trim()
		val header = when {
			trimmedName.isNotBlank() -> listOf("## $trimmedName")
			groups.size > 1 -> listOf("## (Group ${index + 1} — unnamed)")
			else -> emptyList()
		}
		val items = group.ingredients.mapNotNull { item ->
			val text = item.text.trim()
			if (text.isBlank()) {
				null
			} else if (item.requirement.equals("OPTIONAL", ignoreCase = true)) {
				"[OPTIONAL] $text"
			} else {
				text
			}
		}
		header + items
	}

private fun FlowContent.renderEditForm(detail: RecipeDraftDetail) {
	val record = detail.record
	article {
		h3 { +"Purecipes Draft Editor" }
		form(action = "/drafts/${record.id}/save", method = FormMethod.post) {
			attributes[HX_POST] = "/drafts/${record.id}/save"
			attributes[HX_TARGET] = "#$WORKSPACE_ID"
			attributes[HX_SWAP] = "outerHTML"
			attributes[HX_INDICATOR] = "#$WORKSPACE_LOADING_ID"
			attributes[HX_DISABLED_ELT] = "find button[type='submit']"
			label {
				+"Title"
				input(type = InputType.text, name = "generatedTitle") {
					value = record.generatedTitle.orEmpty()
					placeholder = record.rawTitle
				}
			}
			label {
				+"Description"
				textArea(rows = DESCRIPTION_ROWS) {
					name = "generatedDescription"
					+record.generatedDescription.orEmpty()
				}
			}
			label {
				+"Standardized Ingredients (use '## Group Name' for sections, '[OPTIONAL]' for optional lines)"
				textArea(rows = INGREDIENT_ROWS) {
					name = "ingredientGroups"
					+formatIngredientGroupsForEditor(record.effectiveIngredientGroups)
				}
			}
			label {
				+"Standardized Steps (one step per line)"
				textArea(rows = STEPS_ROWS) {
					name = "generatedSteps"
					+record.generatedInstructionSteps.joinToString("\n")
				}
			}
			label {
				+"Generated Image URL"
				input(type = InputType.text, name = "generatedImageUrl") {
					value = record.generatedImageUrl.orEmpty()
				}
			}
			renderImageBriefEditorFields(record.imageBrief)
			renderMetadataFields(detail)
			label {
				+"Editor Notes"
				textArea(rows = NOTES_ROWS) {
					name = "editorNotes"
					+detail.editorNotes.orEmpty()
				}
			}
			button(type = ButtonType.submit) { +"Save Draft" }
		}
	}
}

private fun kotlinx.html.FORM.renderImageBriefEditorFields(brief: RecipeImageBrief?) {
	details {
		open = brief?.isNotBlank() == true
		summary { strong { +"AI Visual Plating Brief (used when generating dish photo)" } }
		label {
			+"Hero Ingredients (comma-separated)"
			textArea(rows = HERO_INGREDIENTS_ROWS) {
				name = "imageBriefHeroIngredients"
				+(brief?.heroIngredients.orEmpty().joinToString(", "))
			}
		}
		label {
			+"Plating Notes"
			textArea(rows = PLATING_NOTES_ROWS) {
				name = "imageBriefPlatingNotes"
				+(brief?.platingNotes.orEmpty())
			}
		}
		renderTextField(
			labelText = "Portion Scale",
			fieldName = "imageBriefPortionScale",
			fieldValue = brief?.portionScale.orEmpty(),
		)
	}
}

private fun kotlinx.html.FORM.renderMetadataFields(detail: RecipeDraftDetail) {
	val record = detail.record
	val defaultStatus = if (record.status == RecipeDraftStatus.RAW || record.status == RecipeDraftStatus.AI_GENERATED) {
		RecipeDraftStatus.IN_REVIEW
	} else {
		record.status
	}
	p(classes = "metadata-note") {
		+"Metadata comes from scraping (or seeded legacy recipes). Leave any field unset to let "
		+":recipe-pipeline:enrich classify it later after publishing; values saved here are kept."
	}
	div(classes = "meta-grid") {
		renderEnumSelect(
			labelText = "Cuisine",
			fieldName = "cuisine",
			currentValue = record.cuisine,
			emptyLabel = "— Unset (enrich later) —",
			options = Cuisine.entries.map { it.name to it.displayName },
		)
		renderEnumSelect(
			labelText = "Meal Type",
			fieldName = "mealType",
			currentValue = record.mealType,
			emptyLabel = "— Unset (enrich later) —",
			options = MealType.entries.map { it.name to it.displayName },
		)
		renderEnumSelect(
			labelText = "Difficulty",
			fieldName = "difficulty",
			currentValue = record.difficulty,
			emptyLabel = "— Unset (enrich later) —",
			options = DifficultyLevel.entries.map { it.name to it.displayName },
		)
		renderEnumSelect(
			labelText = "Cooking Method",
			fieldName = "cookingMethod",
			currentValue = record.cookingMethod,
			emptyLabel = "— Unset (enrich later) —",
			options = CookingMethod.entries.map { it.name to it.displayName },
		)
		renderEnumSelect(
			labelText = "Measurement System",
			fieldName = "measurementSystem",
			currentValue = record.measurementSystem,
			emptyLabel = "— Unset —",
			options = MeasurementSystem.entries.map { system ->
				system.name to system.name.lowercase().replaceFirstChar(Char::uppercase)
			},
		)
		renderTextField("Yields", "yields", record.yields.orEmpty())
		renderNumberField("Prep (min)", "prepTime", record.prepTime)
		renderNumberField("Cook (min)", "cookTime", record.cookTime)
		renderNumberField("Total (min)", "totalTime", record.totalTime)
		renderTextField("Language", "language", record.language)
		label {
			+"Status (on Save)"
			select {
				name = "status"
				RecipeDraftStatus.entries.forEach { status ->
					option {
						value = status.name
						selected = defaultStatus == status
						+status.name
					}
				}
			}
		}
	}
	renderCheckboxGroup(
		legendText = "Dietary Preferences (leave unchecked to enrich later)",
		fieldName = "dietaryPreferences",
		selectedValues = record.dietaryPreferences,
		options = DietaryPreference.entries.map { it.name to it.displayName },
	)
	renderCheckboxGroup(
		legendText = "Appliances",
		fieldName = "appliances",
		selectedValues = record.appliances,
		options = Appliance.entries.map { it.name to it.displayName },
	)
	renderTextField("Tags (comma-separated)", "tags", record.tags.joinToString(", "))
}

private fun FlowContent.renderEnumSelect(
	labelText: String,
	fieldName: String,
	currentValue: String?,
	emptyLabel: String,
	options: List<Pair<String, String>>,
) {
	val normalizedCurrent = currentValue?.trim()?.takeIf(String::isNotBlank)
	val matchedOption = normalizedCurrent?.let { raw ->
		options.firstOrNull { (enumName, displayName) ->
			enumName.equals(raw, ignoreCase = true) ||
				displayName.equals(raw, ignoreCase = true)
		}?.first
	}
	label {
		+labelText
		select {
			name = fieldName
			option {
				value = ""
				selected = normalizedCurrent == null
				+emptyLabel
			}
			if (normalizedCurrent != null && matchedOption == null) {
				option {
					value = normalizedCurrent
					selected = true
					+"Current: $normalizedCurrent"
				}
			}
			options.forEach { (enumName, displayName) ->
				option {
					value = enumName
					selected = matchedOption == enumName
					+displayName
				}
			}
		}
	}
}

private fun FlowContent.renderCheckboxGroup(
	legendText: String,
	fieldName: String,
	selectedValues: List<String>,
	options: List<Pair<String, String>>,
) {
	val normalizedSelected = selectedValues.map { it.trim().lowercase() }.toSet()
	fieldSet(classes = "checkbox-fieldset") {
		legend { +legendText }
		div(classes = "checkbox-grid") {
			options.forEach { (enumName, displayName) ->
				val isChecked = enumName.lowercase() in normalizedSelected ||
					displayName.lowercase() in normalizedSelected
				label {
					input(type = InputType.checkBox, name = fieldName) {
						value = enumName
						checked = isChecked
					}
					span { +displayName }
				}
			}
		}
	}
}

private fun FlowContent.renderTextField(labelText: String, fieldName: String, fieldValue: String) {
	label {
		+labelText
		input(type = InputType.text, name = fieldName) {
			value = fieldValue
		}
	}
}

private fun FlowContent.renderNumberField(labelText: String, fieldName: String, fieldValue: Int?) {
	label {
		+labelText
		input(type = InputType.number, name = fieldName) {
			value = fieldValue?.toString().orEmpty()
		}
	}
}

private fun FlowContent.renderRawReferencePanel(detail: RecipeDraftDetail) {
	val record = detail.record
	article(classes = "raw-panel") {
		h3 { +"Raw Scraped Reference" }
		p {
			strong { +"Raw Title: " }
			+record.rawTitle
		}
		record.sourceUrl?.takeIf(String::isNotBlank)?.let { url ->
			p(classes = "muted-meta") {
				strong { +"Source: " }
				a(href = url, target = "_blank") { +url }
			}
		}
		record.rawDescription?.takeIf(String::isNotBlank)?.let { description ->
			p {
				strong { +"Raw Description: " }
				+description
			}
		}
		details {
			open = true
			summary { strong { +"Raw Ingredients" } }
			record.ingredientGroups.forEachIndexed { index, group ->
				if (group.name.isNotBlank()) {
					p { strong { +group.name } }
				} else if (record.ingredientGroups.size > 1) {
					p(classes = "muted-meta") { strong { +"(Group ${index + 1} — unnamed)" } }
				}
				ul {
					group.ingredients.forEach { item ->
						li { +item.text }
					}
				}
			}
		}
		details {
			open = true
			summary { strong { +"Raw Instructions" } }
			if (record.rawInstructionSteps.isNotEmpty()) {
				ol {
					record.rawInstructionSteps.forEach { step ->
						li { +step }
					}
				}
			} else {
				p { +(record.rawInstructions ?: "No raw instructions recorded.") }
			}
		}
		record.rawImageUrl?.takeIf(String::isNotBlank)?.let { rawImage ->
			p(classes = "muted-meta") {
				small { +"Raw third-party image URL (never published): $rawImage" }
			}
		}
	}
}
