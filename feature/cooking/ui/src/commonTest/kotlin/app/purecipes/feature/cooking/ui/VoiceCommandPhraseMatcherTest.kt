package app.purecipes.feature.cooking.ui

import io.kotest.matchers.nulls.shouldBeNull
import io.kotest.matchers.shouldBe
import kotlin.test.Test

class VoiceCommandPhraseMatcherTest {

	private val matcher = VoiceCommandPhraseMatcher()

	@Test
	fun `matches next phrases`() {
		matcher.match("next") shouldBe VoiceCommand.NEXT
		matcher.match("Next step") shouldBe VoiceCommand.NEXT
		matcher.match("FORWARD") shouldBe VoiceCommand.NEXT
		matcher.match("  next step. ") shouldBe VoiceCommand.NEXT
	}

	@Test
	fun `matches previous phrases`() {
		matcher.match("back") shouldBe VoiceCommand.PREVIOUS
		matcher.match("go back") shouldBe VoiceCommand.PREVIOUS
		matcher.match("Previous") shouldBe VoiceCommand.PREVIOUS
		matcher.match("previous step!") shouldBe VoiceCommand.PREVIOUS
	}

	@Test
	fun `ignores unrelated or partial transcripts`() {
		matcher.match("").shouldBeNull()
		matcher.match("next ingredient").shouldBeNull()
		matcher.match("go back now").shouldBeNull()
		matcher.match("the next step is boiling").shouldBeNull()
	}
}
