package app.purecipes.feature.cooking.ui

import io.kotest.matchers.shouldBe
import kotlin.test.Test

class VoiceCommandDebouncerTest {

	@Test
	fun `accepts the first command immediately`() {
		val debouncer = VoiceCommandDebouncer(cooldownMillis = 1_000L)

		debouncer.shouldAccept(nowMillis = 10L) shouldBe true
	}

	@Test
	fun `rejects commands inside the cooldown window`() {
		val debouncer = VoiceCommandDebouncer(cooldownMillis = 1_000L)

		debouncer.shouldAccept(nowMillis = 10L) shouldBe true
		debouncer.shouldAccept(nowMillis = 500L) shouldBe false
		debouncer.shouldAccept(nowMillis = 1_009L) shouldBe false
		debouncer.shouldAccept(nowMillis = 1_010L) shouldBe true
	}

	@Test
	fun `reset allows the next command immediately`() {
		val debouncer = VoiceCommandDebouncer(cooldownMillis = 1_000L)

		debouncer.shouldAccept(nowMillis = 10L) shouldBe true
		debouncer.reset()
		debouncer.shouldAccept(nowMillis = 20L) shouldBe true
	}
}
