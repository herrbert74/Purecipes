package app.purecipes.adminportal

import app.purecipes.backend.ai.recipe.DraftGenerationOutcome
import app.purecipes.backend.drafts.RecipeDraftDetail
import com.github.michaelbull.result.fold
import io.ktor.http.ContentType
import io.ktor.http.HttpStatusCode
import io.ktor.server.application.ApplicationCall
import io.ktor.server.html.respondHtml
import io.ktor.server.request.receiveParameters
import io.ktor.server.response.header
import io.ktor.server.response.respondRedirect
import io.ktor.server.response.respondText
import io.ktor.server.routing.Route
import io.ktor.server.routing.delete
import io.ktor.server.routing.get
import io.ktor.server.routing.post
import kotlinx.html.div
import kotlinx.html.stream.createHTML

fun Route.draftEditorRoutes(services: AdminPortalServices) {
	get("/drafts/{id}") {
		val draftId = call.parameters["id"]?.toIntOrNull()
		val detail = draftId?.let(services.draftRepository::findById)
		val returnToUrl = sanitizeReturnTo(call.request.queryParameters["returnTo"])
		if (detail == null) {
			call.respondText("Draft not found", ContentType.Text.Plain, HttpStatusCode.NotFound)
		} else {
			call.respondHtml(HttpStatusCode.OK) {
				adminPortalPage(pageTitle = detail.displayTitle, activeNavId = "drafts") {
					renderDraftEditorPage(
						detail = detail,
						imageProviderLabel = services.imageProviderLabel,
						returnToUrl = returnToUrl,
					)
				}
			}
		}
	}

	post("/drafts/{id}/save") {
		handleSaveDraft(call, services)
	}

	post("/drafts/{id}/generate-steps") {
		handleGenerateSteps(call, services)
	}

	post("/drafts/{id}/generate-image") {
		handleGenerateImage(call, services)
	}

	post("/drafts/{id}/approve") {
		handleApproveDraft(call, services)
	}

	post("/drafts/{id}/publish") {
		handlePublishDraft(call, services)
	}

	post("/drafts/{id}/reject") {
		handleRejectDraft(call, services)
	}

	delete("/drafts/{id}") {
		handleDeleteDraft(call, services)
	}
}

private suspend fun handleSaveDraft(call: ApplicationCall, services: AdminPortalServices) {
	val draftId = call.parameters["id"]?.toIntOrNull()
	val existing = draftId?.let(services.draftRepository::findById)
	if (draftId == null || existing == null) {
		call.respondText("Draft not found", ContentType.Text.Plain, HttpStatusCode.NotFound)
		return
	}
	val params = call.receiveParameters()
	val update = parseDraftUpdate(params, existing)
	val saved = services.draftRepository.saveEdits(draftId, update)
	val refreshed = services.draftRepository.findById(draftId) ?: existing
	val notice = if (saved) {
		EditorNotice(message = "Saved draft #$draftId (${refreshed.record.status.name}).")
	} else {
		EditorNotice(message = "Failed to save draft #$draftId.", isError = true)
	}
	call.respondWorkspaceFragment(refreshed, notice, services.imageProviderLabel)
}

private suspend fun handleGenerateSteps(call: ApplicationCall, services: AdminPortalServices) {
	val draftId = call.parameters["id"]?.toIntOrNull()
	val existing = draftId?.let(services.draftRepository::findById)
	if (draftId == null || existing == null) {
		call.respondText("Draft not found", ContentType.Text.Plain, HttpStatusCode.NotFound)
		return
	}
	val result = services.generateSteps(draftId)
	val refreshed = services.draftRepository.findById(draftId) ?: existing
	val notice = when (result.outcome) {
		DraftGenerationOutcome.GENERATED -> EditorNotice(
			message = "Generated standardized steps (${result.warnings.size} warning(s)).",
		)
		DraftGenerationOutcome.SKIPPED -> EditorNotice(message = "Step generation skipped.")
		DraftGenerationOutcome.DRY_RUN -> EditorNotice(message = "Step generation dry run completed.")
		DraftGenerationOutcome.FAILED -> EditorNotice(
			message = result.errorMessage ?: "Step generation failed.",
			isError = true,
		)
	}
	call.respondWorkspaceFragment(refreshed, notice, services.imageProviderLabel)
}

private suspend fun handleGenerateImage(call: ApplicationCall, services: AdminPortalServices) {
	val draftId = call.parameters["id"]?.toIntOrNull()
	val existing = draftId?.let(services.draftRepository::findById)
	if (draftId == null || existing == null) {
		call.respondText("Draft not found", ContentType.Text.Plain, HttpStatusCode.NotFound)
		return
	}
	val result = services.generateImage(draftId)
	val refreshed = services.draftRepository.findById(draftId) ?: existing
	val notice = when (result.outcome) {
		DraftGenerationOutcome.GENERATED -> EditorNotice(message = "Generated dish photo.")
		DraftGenerationOutcome.SKIPPED -> EditorNotice(message = "Image generation skipped.")
		DraftGenerationOutcome.DRY_RUN -> EditorNotice(message = "Image generation dry run completed.")
		DraftGenerationOutcome.FAILED -> EditorNotice(
			message = result.errorMessage ?: "Image generation failed.",
			isError = true,
		)
	}
	val html = createHTML(prettyPrint = false).div {
		renderImagePanel(
			detail = refreshed,
			notice = notice,
			imageCacheBuster = System.currentTimeMillis(),
			imageProviderLabel = services.imageProviderLabel,
		)
	}.removePrefix("<div>").removeSuffix("</div>")
	call.respondText(html, ContentType.Text.Html, HttpStatusCode.OK)
}

private suspend fun handleApproveDraft(call: ApplicationCall, services: AdminPortalServices) {
	val draftId = call.parameters["id"]?.toIntOrNull()
	val existing = draftId?.let(services.draftRepository::findById)
	if (draftId == null || existing == null) {
		call.respondText("Draft not found", ContentType.Text.Plain, HttpStatusCode.NotFound)
		return
	}
	services.draftRepository.approveDraft(draftId)
	val refreshed = services.draftRepository.findById(draftId) ?: existing
	call.respondWorkspaceFragment(
		refreshed,
		EditorNotice(message = "Draft #$draftId marked APPROVED (held until published)."),
		services.imageProviderLabel,
	)
}

private suspend fun handlePublishDraft(call: ApplicationCall, services: AdminPortalServices) {
	val draftId = call.parameters["id"]?.toIntOrNull()
	val existing = draftId?.let(services.draftRepository::findById)
	if (draftId == null || existing == null) {
		call.respondText("Draft not found", ContentType.Text.Plain, HttpStatusCode.NotFound)
		return
	}
	val outcome = services.publishService.publishDraft(draftId = draftId)
	val refreshed = services.draftRepository.findById(draftId) ?: existing
	val notice = outcome.fold(
		success = { published ->
			val mode = if (published.updatedInPlace) "updated in place" else "inserted"
			EditorNotice(message = "Published to local recipes (#${published.recipeId}, $mode).")
		},
		failure = { error ->
			EditorNotice(message = error, isError = true)
		},
	)
	call.respondWorkspaceFragment(refreshed, notice, services.imageProviderLabel)
}

private suspend fun handleRejectDraft(call: ApplicationCall, services: AdminPortalServices) {
	val draftId = call.parameters["id"]?.toIntOrNull()
	val existing = draftId?.let(services.draftRepository::findById)
	if (draftId == null || existing == null) {
		call.respondText("Draft not found", ContentType.Text.Plain, HttpStatusCode.NotFound)
		return
	}
	val params = call.receiveParameters()
	val notes = params["editorNotes"]
	services.draftRepository.rejectDraft(draftId, notes)
	val refreshed = services.draftRepository.findById(draftId) ?: existing
	call.respondWorkspaceFragment(
		refreshed,
		EditorNotice(message = "Draft #$draftId marked REJECTED."),
		services.imageProviderLabel,
	)
}

private suspend fun handleDeleteDraft(call: ApplicationCall, services: AdminPortalServices) {
	val draftId = call.parameters["id"]?.toIntOrNull()
	val returnToUrl = sanitizeReturnTo(call.request.queryParameters["returnTo"])
	val deleted = draftId?.let(services.draftRepository::deleteDraft) ?: false
	if (!deleted) {
		call.respondText("Draft not found", ContentType.Text.Plain, HttpStatusCode.NotFound)
		return
	}
	if (call.request.headers["HX-Request"] == "true") {
		call.response.header("HX-Redirect", returnToUrl)
		call.respondText("", ContentType.Text.Html, HttpStatusCode.OK)
	} else {
		call.respondRedirect(returnToUrl)
	}
}

private suspend fun ApplicationCall.respondWorkspaceFragment(
	detail: RecipeDraftDetail,
	notice: EditorNotice,
	imageProviderLabel: String = "Gemini",
) {
	val html = createHTML(prettyPrint = false).div {
		renderDraftWorkspace(
			detail = detail,
			notice = notice,
			imageProviderLabel = imageProviderLabel,
		)
	}.removePrefix("<div>").removeSuffix("</div>")
	respondText(html, ContentType.Text.Html, HttpStatusCode.OK)
}
