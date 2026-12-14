package app.purecipes.backend.ai.recipe

import com.github.michaelbull.result.Err
import com.github.michaelbull.result.Ok
import com.github.michaelbull.result.Result
import com.github.michaelbull.result.get
import com.github.michaelbull.result.mapError
import com.github.michaelbull.result.runCatching
import java.io.OutputStream
import java.nio.file.Files
import java.nio.file.Path

private const val DEFAULT_MAX_WIDTH_PX = 1024
private const val DEFAULT_TARGET_MAX_BYTES = 80 * 1024
private const val DEFAULT_INITIAL_QUALITY = 82
private const val DEFAULT_MIN_QUALITY = 40
private const val QUALITY_STEP = 8

data class WebpConversionOptions(
	val maxWidthPx: Int = DEFAULT_MAX_WIDTH_PX,
	val targetMaxBytes: Int = DEFAULT_TARGET_MAX_BYTES,
	val initialQuality: Int = DEFAULT_INITIAL_QUALITY,
	val minQuality: Int = DEFAULT_MIN_QUALITY,
)

interface WebpImageConverter {

	fun convertToWebp(
		imageBytes: ByteArray,
		sourceMimeType: String = "image/png",
		options: WebpConversionOptions = WebpConversionOptions(),
	): Result<ByteArray, String>
}

class CliWebpImageConverter(
	private val cwebpBinary: String = "cwebp",
	private val pythonBinary: String = "python3",
	private val commandExecutor: (List<String>) -> Boolean = ::executeSystemCommand,
) : WebpImageConverter {

	fun isEncoderAvailable(): Boolean =
		commandExecutor(listOf(cwebpBinary, "-version")) ||
			commandExecutor(listOf(pythonBinary, "-c", "import PIL"))

	override fun convertToWebp(
		imageBytes: ByteArray,
		sourceMimeType: String,
		options: WebpConversionOptions,
	): Result<ByteArray, String> = when {
		imageBytes.isEmpty() -> Err("Cannot convert empty image bytes to WebP")
		sourceMimeType.equals("image/webp", ignoreCase = true) &&
			imageBytes.size <= options.targetMaxBytes -> Ok(imageBytes)
		else -> convertViaTempFiles(imageBytes, sourceMimeType, options)
	}

	private fun convertViaTempFiles(
		imageBytes: ByteArray,
		sourceMimeType: String,
		options: WebpConversionOptions,
	): Result<ByteArray, String> = runCatching {
		val tempDir = Files.createTempDirectory("purecipes-webp-")
		try {
			val inputExtension = extensionForMimeType(sourceMimeType)
			val inputFile = tempDir.resolve("input.$inputExtension")
			val outputFile = tempDir.resolve("output.webp")
			Files.write(inputFile, imageBytes)

			val cwebpResult = encodeAdaptive(inputFile, outputFile, options) { quality ->
				runCwebp(inputFile, outputFile, options.maxWidthPx, quality)
			}
			val cwebpBytes = cwebpResult.get()
			if (cwebpBytes != null) {
				cwebpBytes
			} else {
				val pillowResult = encodeAdaptive(inputFile, outputFile, options) { quality ->
					runPythonPillow(inputFile, outputFile, options.maxWidthPx, quality)
				}
				pillowResult.get() ?: error(
					"Both cwebp and Pillow WebP conversion failed",
				)
			}
		} finally {
			tempDir.toFile().deleteRecursively()
		}
	}.mapError { throwable ->
		throwable.message ?: "WebP conversion failed"
	}

	private fun encodeAdaptive(
		inputFile: Path,
		outputFile: Path,
		options: WebpConversionOptions,
		encoder: (Int) -> Boolean,
	): Result<ByteArray, String> {
		var quality = options.initialQuality
		var bestBytes: ByteArray? = null
		var failureMessage: String? = null

		while (quality >= options.minQuality && failureMessage == null) {
			Files.deleteIfExists(outputFile)
			if (!encoder(quality) || !Files.exists(outputFile)) {
				failureMessage = "WebP encoder failed for ${inputFile.fileName} at quality $quality"
			} else {
				val encoded = Files.readAllBytes(outputFile)
				bestBytes = encoded
				if (encoded.size <= options.targetMaxBytes) {
					break
				}
				quality -= QUALITY_STEP
			}
		}

		return when {
			failureMessage != null -> Err(failureMessage)
			bestBytes != null -> Ok(bestBytes)
			else -> Err("WebP encoder produced no output")
		}
	}

	private fun runCwebp(
		inputFile: Path,
		outputFile: Path,
		maxWidthPx: Int,
		quality: Int,
	): Boolean {
		val command = listOf(
			cwebpBinary,
			"-quiet",
			"-q",
			quality.toString(),
			"-resize",
			maxWidthPx.toString(),
			"0",
			inputFile.toAbsolutePath().toString(),
			"-o",
			outputFile.toAbsolutePath().toString(),
		)
		return commandExecutor(command)
	}

	private fun runPythonPillow(
		inputFile: Path,
		outputFile: Path,
		maxWidthPx: Int,
		quality: Int,
	): Boolean {
		val script = """
			import sys
			from PIL import Image
			src, dst, max_w, quality = sys.argv[1], sys.argv[2], int(sys.argv[3]), int(sys.argv[4])
			with Image.open(src) as img:
			    if img.mode not in ("RGB", "RGBA"):
			        img = img.convert("RGB")
			    if img.width > max_w:
			        ratio = max_w / float(img.width)
			        img = img.resize((max_w, max(1, int(img.height * ratio))), Image.Resampling.LANCZOS)
			    img.save(dst, format="WEBP", quality=quality, method=6)
		""".trimIndent()
		val command = listOf(
			pythonBinary,
			"-c",
			script,
			inputFile.toAbsolutePath().toString(),
			outputFile.toAbsolutePath().toString(),
			maxWidthPx.toString(),
			quality.toString(),
		)
		return commandExecutor(command)
	}

	private fun extensionForMimeType(mimeType: String): String =
		when (mimeType.substringBefore(';').trim().lowercase()) {
			"image/jpeg", "image/jpg" -> "jpg"
			"image/webp" -> "webp"
			"image/gif" -> "gif"
			else -> "png"
		}

	companion object {

		private fun executeSystemCommand(command: List<String>): Boolean =
			runCatching {
				val process = ProcessBuilder(command)
					.redirectErrorStream(true)
					.start()
				process.inputStream.use { stream ->
					stream.transferTo(OutputStream.nullOutputStream())
				}
				process.waitFor() == 0
			}.get() == true
	}
}
