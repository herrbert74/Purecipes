package app.purecipes.adminportal

import app.purecipes.backend.db.RecipeDraftStatus
import app.purecipes.backend.drafts.DraftImageFilter
import app.purecipes.backend.drafts.DraftSortBy
import app.purecipes.backend.drafts.DraftSortDirection
import app.purecipes.backend.drafts.DraftWarningFilter
import app.purecipes.backend.drafts.RecipeDraftPublishService
import app.purecipes.backend.drafts.RecipeDraftQuery
import app.purecipes.backend.drafts.RecipeDraftReviewRepository
import io.ktor.http.ContentType
import io.ktor.http.HttpStatusCode
import io.ktor.server.application.ApplicationCall
import io.ktor.server.html.respondHtml
import io.ktor.server.response.header
import io.ktor.server.response.respondText
import io.ktor.server.routing.Route
import io.ktor.server.routing.get
import io.ktor.server.routing.post
import kotlinx.html.div
import kotlinx.html.stream.createHTML

fun Route.draftQueueRoutes(
	draftRepository: RecipeDraftReviewRepository,
	publishService: RecipeDraftPublishService? = null,
) {
	get("/drafts") {
		val query = extractQueueQuery(call)
		val page = draftRepository.listDrafts(query)
		call.respondHtml(HttpStatusCode.OK) {
			adminPortalPage(pageTitle = "Review Queue", activeNavId = "drafts") {
				renderDraftQueuePage(query = query, page = page)
			}
		}
	}
	get("/drafts/list") {
		val query = extractQueueQuery(call)
		val page = draftRepository.listDrafts(query)
		val fragmentHtml = createHTML(prettyPrint = false).div {
			renderDraftQueueResults(query = query, page = page)
		}
		val innerHtml = fragmentHtml.removePrefix("<div>").removeSuffix("</div>")
		call.response.header("HX-Push-Url", buildQueueUrl(basePath = "/drafts", query = query))
		call.respondText(innerHtml, ContentType.Text.Html, HttpStatusCode.OK)
	}
	post("/drafts/publish-approved") {
		val notice = publishAllApprovedDrafts(draftRepository, publishService)
		val query = extractQueueQuery(call)
		val page = draftRepository.listDrafts(query)
		val fragmentHtml = createHTML(prettyPrint = false).div {
			renderDraftQueueResults(query = query, page = page, notice = notice)
		}
		val innerHtml = fragmentHtml.removePrefix("<div>").removeSuffix("</div>")
		call.respondText(innerHtml, ContentType.Text.Html, HttpStatusCode.OK)
	}
}

private fun publishAllApprovedDrafts(
	draftRepository: RecipeDraftReviewRepository,
	publishService: RecipeDraftPublishService?,
): EditorNotice {
	val approvedIds = if (publishService != null) {
		draftRepository.findDraftIdsByStatus(RecipeDraftStatus.APPROVED)
	} else {
		emptyList()
	}
	return when {
		publishService == null -> EditorNotice(message = "Publish service is not configured.", isError = true)
		approvedIds.isEmpty() -> EditorNotice(message = "No approved drafts waiting to publish.")
		else -> {
			var publishedCount = 0
			var failedCount = 0
			approvedIds.forEach { draftId ->
				if (publishService.publishDraft(draftId = draftId).isOk) {
					publishedCount += 1
				} else {
					failedCount += 1
				}
			}
			EditorNotice(
				message = "Published $publishedCount approved draft(s)" +
					if (failedCount > 0) " ($failedCount failed — check generated steps)." else ".",
				isError = failedCount > 0 && publishedCount == 0,
			)
		}
	}
}

internal fun extractQueueQuery(call: ApplicationCall): RecipeDraftQuery {
	val params = call.request.queryParameters
	val limit = params["limit"]?.toIntOrNull()
		?.coerceIn(1, RecipeDraftQuery.MAX_PAGE_SIZE)
		?: RecipeDraftQuery.DEFAULT_PAGE_SIZE
	val offset = params["offset"]?.toIntOrNull()?.coerceAtLeast(0) ?: 0
	return RecipeDraftQuery(
		status = RecipeDraftStatus.parseOrNull(params["status"]),
		searchQuery = params["q"]?.trim()?.takeIf(String::isNotBlank),
		cuisine = params["cuisine"]?.trim()?.takeIf(String::isNotBlank),
		imageFilter = DraftImageFilter.parseOrDefault(params["image"]),
		warningFilter = DraftWarningFilter.parseOrDefault(params["warnings"]),
		sortBy = DraftSortBy.parseOrDefault(params["sort"]),
		sortDirection = DraftSortDirection.parseOrDefault(params["dir"]),
		limit = limit,
		offset = offset,
	)
}
