package app.purecipes.feature.cooking.ui

import androidx.compose.ui.text.font.FontWeight
import io.kotest.matchers.shouldBe
import kotlin.test.Test

class CookingVoiceCommandTextTest {

	@Test
	fun `bolds quoted voice commands and leaves surrounding words unchanged`() {
		val annotated = annotatedCookingVoiceCommandText(
			"Say “next” or “back” to go forward.",
		)

		annotated.text shouldBe "Say “next” or “back” to go forward."
		annotated.spanStyles.map { annotated.text.substring(it.start, it.end) } shouldBe listOf(
			"“next”",
			"“back”",
		)
		annotated.spanStyles.all { it.item.fontWeight == FontWeight.Bold } shouldBe true
	}
}
