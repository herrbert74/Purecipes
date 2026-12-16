package app.purecipes.backend.ai.recipe

import com.github.michaelbull.result.get
import io.kotest.matchers.shouldBe
import java.nio.file.Files
import kotlin.test.Test

class LocalDirectoryImageStorageTest {

	@Test
	fun `storeWebp writes file and returns public URL`() {
		val tempDir = Files.createTempDirectory("purecipes-img-storage-")
		try {
			val storage = LocalDirectoryImageStorage(
				uploadDirectory = tempDir,
				publicBaseUrl = "https://api.purecipes.app/",
			)
			val bytes = byteArrayOf(1, 2, 3, 4)

			val stored = requireNotNull(
				storage.storeWebp(
					keyPrefix = "ai-draft-42",
					slugSource = "Roasted Tomato & Basil Soup!",
					webpBytes = bytes,
				).get(),
			)

			stored.fileName shouldBe "ai-draft-42-roasted-tomato-basil-soup.webp"
			stored.publicUrl shouldBe
				"https://api.purecipes.app/uploads/recipes/ai-draft-42-roasted-tomato-basil-soup.webp"
			stored.sizeBytes shouldBe 4
			Files.readAllBytes(tempDir.resolve(stored.fileName)).contentEquals(bytes) shouldBe true
		} finally {
			tempDir.toFile().deleteRecursively()
		}
	}

	@Test
	fun `defaultUploadDirectory uses backend uploads from repo root and respects env override`() {
		val repoRoot = Files.createTempDirectory("purecipes-repo-root-")
		val standaloneDir = Files.createTempDirectory("purecipes-standalone-")
		try {
			Files.createDirectories(repoRoot.resolve("backend"))
			LocalDirectoryImageStorage.defaultUploadDirectory(
				env = emptyMap(),
				workingDirectory = repoRoot,
			) shouldBe repoRoot.resolve("backend").resolve("uploads").resolve("recipes")

			LocalDirectoryImageStorage.defaultUploadDirectory(
				env = emptyMap(),
				workingDirectory = standaloneDir,
			) shouldBe standaloneDir.resolve("uploads").resolve("recipes")

			LocalDirectoryImageStorage.defaultUploadDirectory(
				env = mapOf("PURECIPES_UPLOAD_DIR" to "/custom/uploads"),
				workingDirectory = repoRoot,
			) shouldBe java.nio.file.Path.of("/custom/uploads")
		} finally {
			repoRoot.toFile().deleteRecursively()
			standaloneDir.toFile().deleteRecursively()
		}
	}
}
