package app.purecipes.adminportal

import app.purecipes.backend.db.RecipeDraftStatus
import app.purecipes.backend.drafts.DraftImageFilter
import app.purecipes.backend.drafts.DraftSortBy
import app.purecipes.backend.drafts.DraftSortDirection
import app.purecipes.backend.drafts.DraftWarningFilter
import app.purecipes.backend.drafts.RecipeDraftPage
import app.purecipes.backend.drafts.RecipeDraftQuery
import app.purecipes.backend.drafts.RecipeDraftSummary
import io.ktor.http.encodeURLParameter
import io.ktor.http.encodeURLQueryComponent
import kotlinx.html.ButtonType
import kotlinx.html.FlowContent
import kotlinx.html.FormMethod
import kotlinx.html.InputType
import kotlinx.html.a
import kotlinx.html.button
import kotlinx.html.div
import kotlinx.html.form
import kotlinx.html.h1
import kotlinx.html.id
import kotlinx.html.img
import kotlinx.html.input
import kotlinx.html.label
import kotlinx.html.option
import kotlinx.html.p
import kotlinx.html.progress
import kotlinx.html.select
import kotlinx.html.small
import kotlinx.html.span
import kotlinx.html.strong
import kotlinx.html.table
import kotlinx.html.tbody
import kotlinx.html.td
import kotlinx.html.th
import kotlinx.html.thead
import kotlinx.html.tr

private const val QUEUE_RESULTS_ID = "draft-queue-results"
private const val QUEUE_LOADING_ID = "queue-loading"
private const val HX_GET = "hx-get"
private const val HX_POST = "hx-post"
private const val HX_TARGET = "hx-target"
private const val HX_SWAP = "hx-swap"
private const val HX_PUSH_URL = "hx-push-url"
private const val HX_TRIGGER = "hx-trigger"
private const val HX_INDICATOR = "hx-indicator"
private const val HX_DISABLED_ELT = "hx-disabled-elt"
private const val HX_CONFIRM = "hx-confirm"

fun FlowContent.renderDraftQueuePage(
	query: RecipeDraftQuery,
	page: RecipeDraftPage,
) {
	val approvedCount = page.statusCounts[RecipeDraftStatus.APPROVED] ?: 0
	div(classes = "queue-header") {
		h1 { +"Recipe Review Queue" }
		if (approvedCount > 0) {
			button(type = ButtonType.button) {
				attributes[HX_POST] = "/drafts/publish-approved"
				attributes[HX_TARGET] = "#$QUEUE_RESULTS_ID"
				attributes[HX_SWAP] = "outerHTML"
				attributes[HX_INDICATOR] = "#$QUEUE_LOADING_ID"
				attributes[HX_DISABLED_ELT] = "this"
				attributes[HX_CONFIRM] = "Publish all $approvedCount approved draft(s) into local recipes?"
				+"Publish All Approved ($approvedCount)"
			}
		}
	}
	div(classes = "loading-banner htmx-indicator") {
		id = QUEUE_LOADING_ID
		span { +"Publishing approved drafts into local recipes…" }
		progress {}
	}
	renderStatusTabs(query, page)
	renderFilterForm(query, page.cuisines)
	renderDraftQueueResults(query, page)
}

fun FlowContent.renderDraftQueueResults(
	query: RecipeDraftQuery,
	page: RecipeDraftPage,
	notice: EditorNotice? = null,
) {
	div {
		id = QUEUE_RESULTS_ID
		notice?.let { banner ->
			val cssClass = if (banner.isError) "notice notice-err" else "notice notice-ok"
			div(classes = cssClass) { +banner.message }
		}
		p(classes = "muted-meta") {
			val start = if (page.totalCount == 0) 0 else page.offset + 1
			val end = (page.offset + page.items.size).coerceAtMost(page.totalCount)
			+"Showing $start–$end of ${page.totalCount} drafts"
		}
		if (page.items.isEmpty()) {
			p { +"No staged recipes match the current filters." }
		} else {
			renderPagination(query, page)
			renderDraftTable(query, page.items)
			renderPagination(query, page)
		}
	}
}

private fun FlowContent.renderStatusTabs(
	query: RecipeDraftQuery,
	page: RecipeDraftPage,
) {
	val totalAll = page.statusCounts.values.sum()
	div(classes = "status-tabs") {
		renderStatusTab(
			label = "ALL",
			count = totalAll,
			active = query.status == null,
			href = buildQueueUrl(basePath = "/drafts", query = query.copy(status = null, offset = 0)),
		)
		RecipeDraftStatus.entries.forEach { status ->
			renderStatusTab(
				label = status.name,
				count = page.statusCounts[status] ?: 0,
				active = query.status == status,
				href = buildQueueUrl(basePath = "/drafts", query = query.copy(status = status, offset = 0)),
			)
		}
	}
}

private fun FlowContent.renderStatusTab(
	label: String,
	count: Int,
	active: Boolean,
	href: String,
) {
	val tabClass = if (active) "status-tab active" else "status-tab"
	a(href = href, classes = tabClass) {
		span { +label }
		small { +"($count)" }
	}
}

private fun FlowContent.renderFilterForm(
	query: RecipeDraftQuery,
	cuisines: List<String>,
) {
	form(action = "/drafts", method = FormMethod.get, classes = "filter-grid") {
		attributes[HX_GET] = "/drafts/list"
		attributes[HX_TARGET] = "#$QUEUE_RESULTS_ID"
		attributes[HX_SWAP] = "outerHTML"
		attributes[HX_TRIGGER] = "change, submit"
		query.status?.let { status ->
			input(type = InputType.hidden, name = "status") {
				value = status.name
			}
		}
		label {
			+"Search"
			input(type = InputType.search, name = "q") {
				placeholder = "Title or source URL"
				value = query.searchQuery.orEmpty()
			}
		}
		label {
			+"Cuisine"
			select {
				name = "cuisine"
				option {
					value = ""
					selected = query.cuisine.isNullOrBlank()
					+"All cuisines"
				}
				cuisines.forEach { cuisine ->
					option {
						value = cuisine
						selected = query.cuisine.equals(cuisine, ignoreCase = true)
						+cuisine
					}
				}
			}
		}
		label {
			+"Image"
			select {
				name = "image"
				renderImageFilterOptions(query.imageFilter)
			}
		}
		label {
			+"Warnings"
			select {
				name = "warnings"
				renderWarningFilterOptions(query.warningFilter)
			}
		}
		label {
			+"Sort"
			div(classes = "sort-controls") {
				select {
					name = "sort"
					DraftSortBy.entries.forEach { field ->
						option {
							value = field.name
							selected = query.sortBy == field
							+field.label
						}
					}
				}
				input(type = InputType.hidden, name = "dir") {
					id = "sort-dir-input"
					value = query.sortDirection.name
				}
				button(type = kotlinx.html.ButtonType.button, classes = "secondary outline sort-dir-btn") {
					attributes["title"] = "Toggle sort direction"
					attributes["onclick"] =
						"var i=document.getElementById('sort-dir-input');" +
						"var asc=i.value==='ASC';i.value=asc?'DESC':'ASC';" +
						"this.textContent=asc?'↓':'↑';" +
						"i.dispatchEvent(new Event('change',{bubbles:true}));"
					+query.sortDirection.arrow
				}
			}
		}
		button(type = kotlinx.html.ButtonType.submit) { +"Filter" }
	}
}

private fun kotlinx.html.SELECT.renderImageFilterOptions(selectedFilter: DraftImageFilter) {
	val labels = mapOf(
		DraftImageFilter.ANY to "Any image state",
		DraftImageFilter.HAS_IMAGE to "Has image",
		DraftImageFilter.MISSING_IMAGE to "Missing image",
	)
	DraftImageFilter.entries.forEach { filter ->
		option {
			value = filter.name
			selected = selectedFilter == filter
			+(labels[filter] ?: filter.name)
		}
	}
}

private fun kotlinx.html.SELECT.renderWarningFilterOptions(selectedFilter: DraftWarningFilter) {
	val labels = mapOf(
		DraftWarningFilter.ANY to "Any warnings",
		DraftWarningFilter.HAS_WARNINGS to "Has warnings",
		DraftWarningFilter.NO_WARNINGS to "No warnings",
	)
	DraftWarningFilter.entries.forEach { filter ->
		option {
			value = filter.name
			selected = selectedFilter == filter
			+(labels[filter] ?: filter.name)
		}
	}
}

private fun FlowContent.renderDraftTable(
	query: RecipeDraftQuery,
	items: List<RecipeDraftSummary>,
) {
	val returnTo = buildQueueUrl(basePath = "/drafts", query = query)
	table {
		thead {
			tr {
				th { +"Photo" }
				th { +"Recipe" }
				th { +"Status" }
				th { +"Cuisine / Meal" }
				th { +"AI Readiness" }
				th { +"Action" }
			}
		}
		tbody {
			items.forEach { item ->
				renderDraftRow(item, returnTo)
			}
		}
	}
}

private fun kotlinx.html.TBODY.renderDraftRow(item: RecipeDraftSummary, returnTo: String) {
	val editorHref = buildDraftEditorUrl(draftId = item.id, returnTo = returnTo)
	tr {
		td {
			val imageUrl = resolvePortalImageUrl(item.generatedImageUrl)
			if (imageUrl != null) {
				img(src = imageUrl, alt = item.displayTitle, classes = "draft-thumb")
			} else {
				span(classes = "draft-thumb-empty") { +"No photo" }
			}
		}
		td {
			strong {
				a(href = editorHref) { +item.displayTitle }
			}
			div(classes = "muted-meta") {
				+"Draft #${item.id}"
				item.publishedRecipeId?.let { recipeId ->
					+" · Linked recipe #$recipeId"
				}
			}
		}
		td {
			statusBadge(item.status)
		}
		td {
			+(item.cuisine ?: "—")
			item.mealType?.takeIf(String::isNotBlank)?.let { mealType ->
				div(classes = "muted-meta") { +mealType }
			}
		}
		td {
			div {
				+(if (item.hasGeneratedSteps) "Steps ready" else "No steps")
				+" · "
				+(if (item.hasGeneratedImage) "Image ready" else "No image")
			}
			if (item.warningCount > 0) {
				span(classes = "badge badge-warn") { +"${item.warningCount} warning(s)" }
			}
		}
		td {
			a(href = editorHref, classes = "secondary") { +"Review" }
		}
	}
}

private fun FlowContent.renderPagination(
	query: RecipeDraftQuery,
	page: RecipeDraftPage,
) {
	val hasPrevious = page.offset > 0
	val hasNext = page.offset + page.items.size < page.totalCount
	if (!hasPrevious && !hasNext) {
		return
	}
	div(classes = "pagination-bar") {
		if (hasPrevious) {
			val prevOffset = (page.offset - page.limit).coerceAtLeast(0)
			renderPaginationLink("Previous", query.copy(offset = prevOffset))
		} else {
			span {}
		}
		if (hasNext) {
			renderPaginationLink("Next", query.copy(offset = page.offset + page.limit))
		}
	}
}

private fun FlowContent.renderPaginationLink(label: String, targetQuery: RecipeDraftQuery) {
	val pageHref = buildQueueUrl(basePath = "/drafts", query = targetQuery)
	val partialHref = buildQueueUrl(basePath = "/drafts/list", query = targetQuery)
	a(href = pageHref, classes = "secondary") {
		attributes[HX_GET] = partialHref
		attributes[HX_TARGET] = "#$QUEUE_RESULTS_ID"
		attributes[HX_SWAP] = "outerHTML"
		attributes[HX_PUSH_URL] = pageHref
		+label
	}
}

fun buildQueueUrl(basePath: String, query: RecipeDraftQuery): String {
	val params = buildList {
		query.status?.let { add("status=${it.name}") }
		query.searchQuery?.trim()?.takeIf(String::isNotBlank)?.let {
			add("q=${it.encodeURLQueryComponent()}")
		}
		query.cuisine?.trim()?.takeIf(String::isNotBlank)?.let {
			add("cuisine=${it.encodeURLQueryComponent()}")
		}
		if (query.imageFilter != DraftImageFilter.ANY) {
			add("image=${query.imageFilter.name}")
		}
		if (query.warningFilter != DraftWarningFilter.ANY) {
			add("warnings=${query.warningFilter.name}")
		}
		if (query.sortBy != DraftSortBy.RECENTLY_UPDATED) {
			add("sort=${query.sortBy.name}")
		}
		if (query.sortDirection != DraftSortDirection.DESC) {
			add("dir=${query.sortDirection.name}")
		}
		if (query.limit != RecipeDraftQuery.DEFAULT_PAGE_SIZE) {
			add("limit=${query.limit}")
		}
		if (query.offset > 0) {
			add("offset=${query.offset}")
		}
	}
	return if (params.isEmpty()) basePath else "$basePath?${params.joinToString("&")}"
}

fun buildDraftEditorUrl(draftId: Int, returnTo: String): String =
	if (returnTo == "/drafts") {
		"/drafts/$draftId"
	} else {
		"/drafts/$draftId?returnTo=${returnTo.encodeURLParameter()}"
	}

fun sanitizeReturnTo(raw: String?): String {
	val trimmed = raw?.trim().orEmpty()
	return if (trimmed == "/drafts" || trimmed.startsWith("/drafts?")) trimmed else "/drafts"
}
