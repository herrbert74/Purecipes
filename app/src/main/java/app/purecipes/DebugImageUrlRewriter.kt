package app.purecipes

import coil3.intercept.Interceptor
import coil3.request.ImageResult

private val LOCAL_UPLOAD_ORIGIN_REGEX = Regex("""^http://(?:localhost|127\.0\.0\.1)(?::\d+)?(/uploads/.*)$""")

internal fun rewriteLocalUploadUrl(rawUrl: String, debugBaseUrl: String): String {
	val normalizedBase = debugBaseUrl.trim().trimEnd('/')
	if (normalizedBase.isEmpty()) {
		return rawUrl
	}
	val match = LOCAL_UPLOAD_ORIGIN_REGEX.matchEntire(rawUrl)
	return when {
		match != null -> normalizedBase + match.groupValues[1]
		rawUrl.startsWith("/uploads/") -> normalizedBase + rawUrl
		else -> rawUrl
	}
}

internal class DebugImageUrlInterceptor(
	private val debugBaseUrl: String,
) : Interceptor {

	override suspend fun intercept(chain: Interceptor.Chain): ImageResult {
		val data = chain.request.data
		val rewritten = if (data is String) rewriteLocalUploadUrl(data, debugBaseUrl) else data
		return if (rewritten != data) {
			chain.withRequest(chain.request.newBuilder().data(rewritten).build()).proceed()
		} else {
			chain.proceed()
		}
	}
}
