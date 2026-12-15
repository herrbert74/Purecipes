package app.purecipes.editorial.portal

import app.purecipes.backend.db.RecipeDraftStatus
import app.purecipes.backend.editorial.EditorialDraftQuery
import app.purecipes.backend.editorial.EditorialDraftRepository
import app.purecipes.backend.editorial.EditorialImageFilter
import app.purecipes.backend.editorial.EditorialWarningFilter
import io.ktor.http.ContentType
import io.ktor.http.HttpStatusCode
import io.ktor.server.application.ApplicationCall
import io.ktor.server.html.respondHtml
import io.ktor.server.response.respondText
import io.ktor.server.routing.Route
import io.ktor.server.routing.get
import kotlinx.html.div
import kotlinx.html.stream.createHTML

fun Route.draftQueueRoutes(draftRepository: EditorialDraftRepository) {
	get("/drafts") {
		val query = extractQueueQuery(call)
		val page = draftRepository.listDrafts(query)
		call.respondHtml(HttpStatusCode.OK) {
			portalPage(pageTitle = "Review Queue", activeNavId = "drafts") {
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

internal fun extractQueueQuery(call: ApplicationCall): EditorialDraftQuery {
	val params = call.request.queryParameters
	val limit = params["limit"]?.toIntOrNull()
		?.coerceIn(1, EditorialDraftQuery.MAX_PAGE_SIZE)
		?: EditorialDraftQuery.DEFAULT_PAGE_SIZE
	val offset = params["offset"]?.toIntOrNull()?.coerceAtLeast(0) ?: 0
	return EditorialDraftQuery(
		status = RecipeDraftStatus.parseOrNull(params["status"]),
		searchQuery = params["q"]?.trim()?.takeIf(String::isNotBlank),
		cuisine = params["cuisine"]?.trim()?.takeIf(String::isNotBlank),
		imageFilter = EditorialImageFilter.parseOrDefault(params["image"]),
		warningFilter = EditorialWarningFilter.parseOrDefault(params["warnings"]),
		limit = limit,
		offset = offset,
	)
}
