package app.purecipes.adminportal

import app.purecipes.backend.ai.recipe.LocalDirectoryImageStorage
import app.purecipes.backend.db.Db
import app.purecipes.backend.drafts.RecipeDraftReviewRepository
import io.ktor.http.CacheControl
import io.ktor.http.ContentType
import io.ktor.http.HttpStatusCode
import io.ktor.server.application.Application
import io.ktor.server.application.install
import io.ktor.server.engine.embeddedServer
import io.ktor.server.http.content.staticFiles
import io.ktor.server.netty.Netty
import io.ktor.server.plugins.calllogging.CallLogging
import io.ktor.server.plugins.statuspages.StatusPages
import io.ktor.server.response.respondRedirect
import io.ktor.server.response.respondText
import io.ktor.server.routing.Route
import io.ktor.server.routing.get
import io.ktor.server.routing.routing
import java.nio.file.Files
import java.nio.file.Path

private const val DEFAULT_PORTAL_HOST = "127.0.0.1"
private const val DEFAULT_PORTAL_PORT = 8090

fun main() {
	val host = System.getenv("PURECIPES_PORTAL_HOST")?.trim()?.takeIf(String::isNotBlank) ?: DEFAULT_PORTAL_HOST
	val port = System.getenv("PURECIPES_PORTAL_PORT")?.toIntOrNull() ?: DEFAULT_PORTAL_PORT
	val db = Db.create()
	val uploadDirectory = LocalDirectoryImageStorage.defaultUploadDirectory()
	val services = AdminPortalServices.create(
		dataSource = db.dataSource,
		uploadDirectory = uploadDirectory,
	)
	println("Starting Purecipes admin portal on http://$host:$port (uploads: $uploadDirectory)")
	embeddedServer(Netty, host = host, port = port) {
		adminPortalModule(
			services = services,
			uploadDirectory = uploadDirectory,
		)
	}.start(wait = true)
}

fun Application.adminPortalModule(
	draftRepository: RecipeDraftReviewRepository,
	uploadDirectory: Path = LocalDirectoryImageStorage.defaultUploadDirectory(),
	extraRoutes: Route.() -> Unit = {},
) {
	Files.createDirectories(uploadDirectory)
	installCommonPlugins()
	routing {
		staticFiles("/uploads/recipes", uploadDirectory.toFile()) {
			cacheControl { listOf(CacheControl.NoCache(null)) }
		}
		get("/health") {
			call.respondText("ok", ContentType.Text.Plain, HttpStatusCode.OK)
		}
		get("/") {
			call.respondRedirect("/drafts")
		}
		draftQueueRoutes(draftRepository)
		extraRoutes()
	}
}

fun Application.adminPortalModule(
	services: AdminPortalServices,
	uploadDirectory: Path = LocalDirectoryImageStorage.defaultUploadDirectory(),
	extraRoutes: Route.() -> Unit = {},
) {
	Files.createDirectories(uploadDirectory)
	installCommonPlugins()
	routing {
		staticFiles("/uploads/recipes", uploadDirectory.toFile()) {
			cacheControl { listOf(CacheControl.NoCache(null)) }
		}
		get("/health") {
			call.respondText("ok", ContentType.Text.Plain, HttpStatusCode.OK)
		}
		get("/") {
			call.respondRedirect("/drafts")
		}
		draftQueueRoutes(services.draftRepository, services.publishService)
		draftEditorRoutes(services)
		extraRoutes()
	}
}

private fun Application.installCommonPlugins() {
	install(CallLogging)
	install(StatusPages) {
		exception<Throwable> { call, cause ->
			call.respondText(
				text = "Admin portal error: ${cause.message ?: "Unexpected failure"}",
				contentType = ContentType.Text.Plain,
				status = HttpStatusCode.InternalServerError,
			)
		}
	}
}
