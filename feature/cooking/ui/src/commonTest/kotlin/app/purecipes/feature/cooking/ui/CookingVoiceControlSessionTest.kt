package app.purecipes.feature.cooking.ui

import io.kotest.matchers.nulls.shouldBeNull
import io.kotest.matchers.shouldBe
import kotlin.test.Test

class CookingVoiceControlSessionTest {

	@Test
	fun `starts idle with no failure`() {
		val session = CookingVoiceControlSession()

		session.isListening shouldBe false
		session.failure shouldBe null
	}

	@Test
	fun `consumes matched transcripts only while listening`() {
		val session = CookingVoiceControlSession(
			debouncer = VoiceCommandDebouncer(cooldownMillis = 1_000L),
		)

		session.consumeTranscript("next", nowMillis = 0L).shouldBeNull()

		session.markListening()
		session.consumeTranscript("next", nowMillis = 0L) shouldBe VoiceCommand.NEXT
		session.consumeTranscript("back", nowMillis = 200L).shouldBeNull()
		session.consumeTranscript("go back", nowMillis = 1_000L) shouldBe VoiceCommand.PREVIOUS
	}

	@Test
	fun `records start failures and stops listening`() {
		val session = CookingVoiceControlSession()
		session.markListening()

		session.onStartFailure(VoiceCommandStartFailure.PERMISSION_DENIED)

		session.isListening shouldBe false
		session.failure shouldBe VoiceCommandStartFailure.PERMISSION_DENIED
	}

	@Test
	fun `markStopped clears listening and debounce`() {
		val session = CookingVoiceControlSession(
			debouncer = VoiceCommandDebouncer(cooldownMillis = 1_000L),
		)
		session.markListening()
		session.consumeTranscript("next", nowMillis = 0L) shouldBe VoiceCommand.NEXT

		session.markStopped()
		session.markListening()

		session.isListening shouldBe true
		session.consumeTranscript("next", nowMillis = 10L) shouldBe VoiceCommand.NEXT
	}
}
