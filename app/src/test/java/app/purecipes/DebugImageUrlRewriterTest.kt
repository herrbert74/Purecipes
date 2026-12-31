package app.purecipes

import org.junit.Assert.assertEquals
import org.junit.Test

class DebugImageUrlRewriterTest {

	@Test
	fun rewritesLocalhostUploadUrlToDebugBaseUrl() {
		val result = rewriteLocalUploadUrl(
			rawUrl = "http://localhost:8080/uploads/recipes/ai-draft-11-lasagna.webp",
			debugBaseUrl = "http://10.0.2.2:9090/",
		)
		assertEquals("http://10.0.2.2:9090/uploads/recipes/ai-draft-11-lasagna.webp", result)
	}

	@Test
	fun rewritesLoopbackAndRelativeUploadUrls() {
		assertEquals(
			"http://192.168.1.25:9090/uploads/recipes/dish.webp",
			rewriteLocalUploadUrl(
				rawUrl = "http://127.0.0.1:9090/uploads/recipes/dish.webp",
				debugBaseUrl = "http://192.168.1.25:9090",
			),
		)
		assertEquals(
			"http://10.0.2.2:9090/uploads/recipes/dish.webp",
			rewriteLocalUploadUrl(
				rawUrl = "/uploads/recipes/dish.webp",
				debugBaseUrl = "http://10.0.2.2:9090/",
			),
		)
	}

	@Test
	fun leavesExternalAndReleaseUrlsUntouched() {
		val releaseUrl = "https://api.purecipes.app/uploads/recipes/dish.webp"
		assertEquals(releaseUrl, rewriteLocalUploadUrl(releaseUrl, "http://10.0.2.2:9090/"))
	}
}
