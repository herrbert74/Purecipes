package app.purecipes.backend.ai.gemini

import com.github.michaelbull.result.Result
import com.github.michaelbull.result.mapError
import com.github.michaelbull.result.runCatching
import java.net.URI
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import java.time.Duration

data class GeminiHttpRequest(
	val method: String,
	val url: String,
	val headers: Map<String, String>,
	val body: String? = null,
)

data class GeminiHttpResponse(
	val statusCode: Int,
	val body: String,
)

fun interface GeminiHttpTransport {

	fun execute(request: GeminiHttpRequest): Result<GeminiHttpResponse, GeminiApiError>
}

class JdkGeminiHttpTransport(
	private val timeoutSeconds: Long = DEFAULT_GEMINI_REQUEST_TIMEOUT_SECONDS,
	private val httpClient: HttpClient = HttpClient.newBuilder()
		.connectTimeout(Duration.ofSeconds(timeoutSeconds))
		.build(),
) : GeminiHttpTransport {

	override fun execute(request: GeminiHttpRequest): Result<GeminiHttpResponse, GeminiApiError> =
		runCatching {
			val builder = HttpRequest.newBuilder()
				.uri(URI.create(request.url))
				.timeout(Duration.ofSeconds(timeoutSeconds))

			request.headers.forEach { (key, value) ->
				builder.header(key, value)
			}

			when (request.method.uppercase()) {
				"GET" -> builder.GET()
				"POST" -> builder.POST(HttpRequest.BodyPublishers.ofString(request.body.orEmpty()))
				else -> error("Unsupported HTTP method: ${request.method}")
			}

			val response = httpClient.send(builder.build(), HttpResponse.BodyHandlers.ofString())
			GeminiHttpResponse(
				statusCode = response.statusCode(),
				body = response.body().orEmpty(),
			)
		}.mapError { throwable ->
			GeminiApiError.NetworkError(throwable.message ?: throwable::class.simpleName.orEmpty())
		}
}
