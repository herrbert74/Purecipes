package app.purecipes.backend.ai.recipe

import com.github.michaelbull.result.get
import com.github.michaelbull.result.getError
import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.ints.shouldBeLessThanOrEqual
import io.kotest.matchers.shouldBe
import java.awt.Color
import java.awt.image.BufferedImage
import java.io.ByteArrayOutputStream
import java.nio.file.Files
import java.nio.file.Path
import javax.imageio.ImageIO
import kotlin.test.Test

class CliWebpImageConverterTest {

	@Test
	fun `convertToWebp rejects empty bytes`() {
		val converter = CliWebpImageConverter()
		val result = converter.convertToWebp(ByteArray(0), "image/png")

		result.getError() shouldBe "Cannot convert empty image bytes to WebP"
	}

	@Test
	fun `convertToWebp passes through already small webp bytes`() {
		val converter = CliWebpImageConverter()
		val sample = "RIFF1234WEBP".encodeToByteArray()
		val result = converter.convertToWebp(sample, "image/webp")

		result.get()?.contentEquals(sample) shouldBe true
	}

	@Test
	fun `convertToWebp steps down quality until output fits target max bytes`() {
		val seenQualities = mutableListOf<Int>()
		val converter = CliWebpImageConverter(
			commandExecutor = { command ->
				val qualityIndex = command.indexOf("-q") + 1
				val quality = command[qualityIndex].toInt()
				val outputPath = Path.of(command[command.indexOf("-o") + 1])
				seenQualities += quality
				val simulatedSize = if (quality > 70) 100 * 1024 else 40 * 1024
				val bytes = ByteArray(simulatedSize)
				"RIFF0000WEBP".encodeToByteArray().copyInto(bytes)
				Files.write(outputPath, bytes)
				true
			},
		)

		val options = WebpConversionOptions(
			maxWidthPx = 512,
			targetMaxBytes = 80 * 1024,
			initialQuality = 82,
			minQuality = 40,
		)
		val webpBytes = requireNotNull(converter.convertToWebp(createSamplePngBytes(), "image/png", options).get())

		seenQualities shouldContainExactly listOf(82, 74, 66)
		webpBytes.copyOfRange(0, 4).decodeToString() shouldBe "RIFF"
		webpBytes.copyOfRange(8, 12).decodeToString() shouldBe "WEBP"
		webpBytes.size shouldBeLessThanOrEqual options.targetMaxBytes
	}

	@Test
	fun `convertToWebp falls back to Pillow when cwebp fails`() {
		val invokedBinaries = mutableListOf<String>()
		val converter = CliWebpImageConverter(
			commandExecutor = { command ->
				invokedBinaries += command.first()
				if (command.first() == "cwebp") {
					false
				} else {
					val outputPath = Path.of(command[4])
					Files.write(outputPath, "RIFF0000WEBP".encodeToByteArray())
					true
				}
			},
		)

		val webpBytes = requireNotNull(converter.convertToWebp(createSamplePngBytes(), "image/png").get())

		invokedBinaries shouldContainExactly listOf("cwebp", "python3")
		webpBytes.decodeToString() shouldBe "RIFF0000WEBP"
	}

	@Test
	fun `convertToWebp encodes png into valid compressed webp under target size`() {
		val converter = CliWebpImageConverter()
		if (!converter.isEncoderAvailable()) {
			return
		}
		val pngBytes = createSamplePngBytes()
		val options = WebpConversionOptions(maxWidthPx = 512, targetMaxBytes = 80 * 1024)

		val webpBytes = requireNotNull(converter.convertToWebp(pngBytes, "image/png", options).get())

		webpBytes.copyOfRange(0, 4).decodeToString() shouldBe "RIFF"
		webpBytes.copyOfRange(8, 12).decodeToString() shouldBe "WEBP"
		webpBytes.size shouldBeLessThanOrEqual options.targetMaxBytes
	}

	private fun createSamplePngBytes(): ByteArray {
		val image = BufferedImage(128, 96, BufferedImage.TYPE_INT_RGB)
		val graphics = image.createGraphics()
		graphics.color = Color(210, 95, 60)
		graphics.fillRect(0, 0, 128, 96)
		graphics.color = Color(245, 225, 195)
		graphics.fillOval(24, 16, 80, 64)
		graphics.dispose()
		val out = ByteArrayOutputStream()
		ImageIO.write(image, "png", out)
		return out.toByteArray()
	}
}
