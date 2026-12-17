package app.purecipes.adminportal

import app.purecipes.backend.db.RecipeDraftStatus
import app.purecipes.backend.drafts.DraftImageFilter
import app.purecipes.backend.drafts.DraftWarningFilter
import app.purecipes.backend.drafts.RecipeDraftQuery
import app.purecipes.backend.drafts.RecipeDraftReviewRepository
import io.ktor.http.ContentType
import io.ktor.http.HttpStatusCode
import io.ktor.server.application.ApplicationCall
import io.ktor.server.html.respondHtml
import io.ktor.server.response.respondText
import io.ktor.server.routing.Route
import io.ktor.server.routing.get
import kotlinx.html.div
import kotlinx.html.stream.createHTML

fun Route.draftQueueRoutes(draftRepository: RecipeDraftReviewRepository) {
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
		call.respondText(innerHtml, ContentType.Text.Html, HttpStatusCode.OK)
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
		limit = limit,
		offset = offset,
	)
}
