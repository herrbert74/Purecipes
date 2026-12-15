package app.purecipes.editorial.portal

import app.purecipes.backend.db.RecipeDraftStatus
import app.purecipes.backend.editorial.EditorialDraftPage
import app.purecipes.backend.editorial.EditorialDraftQuery
import app.purecipes.backend.editorial.EditorialDraftSummary
import app.purecipes.backend.editorial.EditorialImageFilter
import app.purecipes.backend.editorial.EditorialWarningFilter
import io.ktor.http.encodeURLQueryComponent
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
private const val HX_GET = "hx-get"
private const val HX_TARGET = "hx-target"
private const val HX_SWAP = "hx-swap"
private const val HX_PUSH_URL = "hx-push-url"
private const val HX_TRIGGER = "hx-trigger"

fun FlowContent.renderDraftQueuePage(
	query: EditorialDraftQuery,
	page: EditorialDraftPage,
) {
	h1 { +"Recipe Review Queue" }
	renderStatusTabs(query, page)
	renderFilterForm(query, page.cuisines)
	renderDraftQueueResults(query, page)
}

fun FlowContent.renderDraftQueueResults(
	query: EditorialDraftQuery,
	page: EditorialDraftPage,
) {
	div {
		id = QUEUE_RESULTS_ID
		p(classes = "muted-meta") {
			val start = if (page.totalCount == 0) 0 else page.offset + 1
			val end = (page.offset + page.items.size).coerceAtMost(page.totalCount)
			+"Showing $start–$end of ${page.totalCount} drafts"
		}
		if (page.items.isEmpty()) {
			p { +"No staged recipes match the current filters." }
		} else {
			renderDraftTable(page.items)
			renderPagination(query, page)
		}
	}
}

private fun FlowContent.renderStatusTabs(
	query: EditorialDraftQuery,
	page: EditorialDraftPage,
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
	query: EditorialDraftQuery,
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
		button(type = kotlinx.html.ButtonType.submit) { +"Filter" }
	}
}

private fun kotlinx.html.SELECT.renderImageFilterOptions(selectedFilter: EditorialImageFilter) {
	val labels = mapOf(
		EditorialImageFilter.ANY to "Any image state",
		EditorialImageFilter.HAS_IMAGE to "Has image",
		EditorialImageFilter.MISSING_IMAGE to "Missing image",
	)
	EditorialImageFilter.entries.forEach { filter ->
		option {
			value = filter.name
			selected = selectedFilter == filter
			+(labels[filter] ?: filter.name)
		}
	}
}

private fun kotlinx.html.SELECT.renderWarningFilterOptions(selectedFilter: EditorialWarningFilter) {
	val labels = mapOf(
		EditorialWarningFilter.ANY to "Any warnings",
		EditorialWarningFilter.HAS_WARNINGS to "Has warnings",
		EditorialWarningFilter.NO_WARNINGS to "No warnings",
	)
	EditorialWarningFilter.entries.forEach { filter ->
		option {
			value = filter.name
			selected = selectedFilter == filter
			+(labels[filter] ?: filter.name)
		}
	}
}

private fun FlowContent.renderDraftTable(items: List<EditorialDraftSummary>) {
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
				renderDraftRow(item)
			}
		}
	}
}

private fun kotlinx.html.TBODY.renderDraftRow(item: EditorialDraftSummary) {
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
				a(href = "/drafts/${item.id}") { +item.displayTitle }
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
			a(href = "/drafts/${item.id}", classes = "secondary") { +"Review" }
		}
	}
}

private fun FlowContent.renderPagination(
	query: EditorialDraftQuery,
	page: EditorialDraftPage,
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

private fun FlowContent.renderPaginationLink(label: String, targetQuery: EditorialDraftQuery) {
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

fun buildQueueUrl(basePath: String, query: EditorialDraftQuery): String {
	val params = buildList {
		query.status?.let { add("status=${it.name}") }
		query.searchQuery?.trim()?.takeIf(String::isNotBlank)?.let {
			add("q=${it.encodeURLQueryComponent()}")
		}
		query.cuisine?.trim()?.takeIf(String::isNotBlank)?.let {
			add("cuisine=${it.encodeURLQueryComponent()}")
		}
		if (query.imageFilter != EditorialImageFilter.ANY) {
			add("image=${query.imageFilter.name}")
		}
		if (query.warningFilter != EditorialWarningFilter.ANY) {
			add("warnings=${query.warningFilter.name}")
		}
		if (query.limit != EditorialDraftQuery.DEFAULT_PAGE_SIZE) {
			add("limit=${query.limit}")
		}
		if (query.offset > 0) {
			add("offset=${query.offset}")
		}
	}
	return if (params.isEmpty()) basePath else "$basePath?${params.joinToString("&")}"
}
