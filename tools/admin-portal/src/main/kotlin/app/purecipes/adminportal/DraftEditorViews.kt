package app.purecipes.adminportal

import app.purecipes.backend.ai.recipe.RecipeValidationSeverity
import app.purecipes.backend.ai.recipe.RecipeValidationWarning
import app.purecipes.backend.db.RecipeDraftStatus
import app.purecipes.backend.drafts.RecipeDraftDetail
import kotlinx.html.ButtonType
import kotlinx.html.FlowContent
import kotlinx.html.FormMethod
import kotlinx.html.InputType
import kotlinx.html.a
import kotlinx.html.article
import kotlinx.html.button
import kotlinx.html.details
import kotlinx.html.div
import kotlinx.html.form
import kotlinx.html.h1
import kotlinx.html.h3
import kotlinx.html.id
import kotlinx.html.img
import kotlinx.html.input
import kotlinx.html.label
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
import kotlinx.html.textArea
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
private const val NOTES_ROWS = "3"

data class EditorNotice(
	val message: String,
	val isError: Boolean = false,
)

fun FlowContent.renderDraftEditorPage(
	detail: RecipeDraftDetail,
	notice: EditorNotice? = null,
	imageCacheBuster: Long? = null,
) {
	p {
		a(href = "/drafts", classes = "secondary") { +"← Back to Review Queue" }
	}
	renderDraftWorkspace(detail = detail, notice = notice, imageCacheBuster = imageCacheBuster)
}

fun FlowContent.renderDraftWorkspace(
	detail: RecipeDraftDetail,
	notice: EditorNotice? = null,
	imageCacheBuster: Long? = null,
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
			renderActionBar(record.id)
		}
		notice?.let { renderNoticeBanner(it) }
		renderLoadingBanner(
			elementId = WORKSPACE_LOADING_ID,
			message = "Working… AI step generation can take 10–30 seconds.",
		)
		renderWarningsPanel(record.validationWarnings)
		div(classes = "editor-grid") {
			div {
				renderImagePanel(detail = detail, imageCacheBuster = imageCacheBuster)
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
) {
	val record = detail.record
	article {
		id = IMAGE_PANEL_ID
		h3 { +"Dish Photo" }
		notice?.let { renderNoticeBanner(it) }
		renderLoadingBanner(
			elementId = IMAGE_LOADING_ID,
			message = "Generating dish photo with Gemini… this can take 15–30 seconds.",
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

private fun FlowContent.renderActionBar(draftId: Int) {
	div(classes = "action-bar") {
		button(type = ButtonType.button, classes = "secondary") {
			attributes[HX_POST] = "/drafts/$draftId/generate-steps"
			attributes[HX_TARGET] = "#$WORKSPACE_ID"
			attributes[HX_SWAP] = "outerHTML"
			attributes[HX_INDICATOR] = "#$WORKSPACE_LOADING_ID"
			attributes[HX_DISABLED_ELT] = "this"
			+"Regenerate Steps"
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
			attributes[HX_DELETE] = "/drafts/$draftId"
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
				+"Ingredients (use '## Group Name' for sections, '[OPTIONAL]' for optional lines)"
				textArea(rows = INGREDIENT_ROWS) {
					name = "ingredientGroups"
					+formatIngredientGroupsForEditor(record.ingredientGroups)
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

private fun kotlinx.html.FORM.renderMetadataFields(detail: RecipeDraftDetail) {
	val record = detail.record
	div(classes = "meta-grid") {
		renderTextField("Cuisine", "cuisine", record.cuisine.orEmpty())
		renderTextField("Meal Type", "mealType", record.mealType.orEmpty())
		renderTextField("Difficulty", "difficulty", record.difficulty.orEmpty())
		renderTextField("Cooking Method", "cookingMethod", record.cookingMethod.orEmpty())
		renderTextField("Measurement System", "measurementSystem", record.measurementSystem.orEmpty())
		renderTextField("Yields", "yields", record.yields.orEmpty())
		renderNumberField("Prep (min)", "prepTime", record.prepTime)
		renderNumberField("Cook (min)", "cookTime", record.cookTime)
		renderNumberField("Total (min)", "totalTime", record.totalTime)
		renderTextField("Language", "language", record.language)
		label {
			+"Status"
			select {
				name = "status"
				RecipeDraftStatus.entries.forEach { status ->
					option {
						value = status.name
						selected = record.status == status
						+status.name
					}
				}
			}
		}
	}
	renderTextField(
		labelText = "Dietary Preferences (comma-separated)",
		fieldName = "dietaryPreferences",
		fieldValue = record.dietaryPreferences.joinToString(", "),
	)
	renderTextField("Appliances (comma-separated)", "appliances", record.appliances.joinToString(", "))
	renderTextField("Tags (comma-separated)", "tags", record.tags.joinToString(", "))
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
			record.ingredientGroups.forEach { group ->
				if (group.name.isNotBlank()) {
					p { strong { +group.name } }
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
