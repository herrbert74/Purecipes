package app.purecipes.backend.ai.recipe

import com.github.michaelbull.result.get
import com.github.michaelbull.result.getError
import io.kotest.matchers.ints.shouldBeLessThanOrEqual
import io.kotest.matchers.shouldBe
import java.awt.Color
import java.awt.image.BufferedImage
import java.io.ByteArrayOutputStream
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
	fun `convertToWebp encodes png into valid compressed webp under target size`() {
		val pngBytes = createSamplePngBytes()
		val converter = CliWebpImageConverter()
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
