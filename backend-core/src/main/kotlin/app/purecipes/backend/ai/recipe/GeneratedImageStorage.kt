package app.purecipes.backend.ai.recipe

import com.github.michaelbull.result.Result
import com.github.michaelbull.result.mapError
import com.github.michaelbull.result.runCatching
import java.nio.file.Files
import java.nio.file.Path

private const val MAX_SLUG_LENGTH = 48
private const val DEFAULT_PUBLIC_BASE_URL = "http://localhost:8080"

data class StoredGeneratedImage(
	val fileName: String,
	val publicUrl: String,
	val sizeBytes: Int,
)

interface GeneratedImageStorage {

	fun storeWebp(
		keyPrefix: String,
		slugSource: String,
		webpBytes: ByteArray,
	): Result<StoredGeneratedImage, String>
}

class LocalDirectoryImageStorage(
	private val uploadDirectory: Path = defaultUploadDirectory(),
	private val publicBaseUrl: String = defaultPublicBaseUrl(),
	private val publicUrlPathPrefix: String = "/uploads/recipes",
) : GeneratedImageStorage {

	override fun storeWebp(
		keyPrefix: String,
		slugSource: String,
		webpBytes: ByteArray,
	): Result<StoredGeneratedImage, String> = runCatching {
		Files.createDirectories(uploadDirectory)
		val slug = sanitizeSlug(slugSource)
		val fileName = "${sanitizeSlug(keyPrefix)}-$slug.webp"
		val targetPath = uploadDirectory.resolve(fileName)
		Files.write(targetPath, webpBytes)
		val normalizedBase = publicBaseUrl.trim().trimEnd('/')
		val normalizedPrefix = "/" + publicUrlPathPrefix.trim().trim('/')
		StoredGeneratedImage(
			fileName = fileName,
			publicUrl = "$normalizedBase$normalizedPrefix/$fileName",
			sizeBytes = webpBytes.size,
		)
	}.mapError { throwable ->
		"Failed to store WebP image: ${throwable.message}"
	}

	companion object {

		fun defaultUploadDirectory(
			env: Map<String, String> = System.getenv(),
			workingDirectory: Path = Path.of(System.getProperty("user.dir")),
		): Path {
			val configuredDirectory = env["PURECIPES_GENERATED_IMAGE_DIR"]
				?.trim()
				?.takeIf(String::isNotBlank)
				?: env["PURECIPES_UPLOAD_DIR"]?.trim()?.takeIf(String::isNotBlank)
			val fallbackBase = if (Files.isDirectory(workingDirectory.resolve("backend"))) {
				workingDirectory.resolve("backend")
			} else {
				workingDirectory
			}
			return configuredDirectory?.let(Path::of)
				?: fallbackBase.resolve("uploads").resolve("recipes")
		}

		fun defaultPublicBaseUrl(env: Map<String, String> = System.getenv()): String =
			env["PURECIPES_IMAGE_BASE_URL"]?.trim()?.trimEnd('/')?.takeIf(String::isNotBlank)
				?: env["PURECIPES_PUBLIC_BASE_URL"]?.trim()?.trimEnd('/')?.takeIf(String::isNotBlank)
				?: DEFAULT_PUBLIC_BASE_URL

		internal fun sanitizeSlug(raw: String): String =
			raw.lowercase()
				.replace(Regex("""[^a-z0-9]+"""), "-")
				.trim('-')
				.take(MAX_SLUG_LENGTH)
				.ifBlank { "dish" }
	}
}
