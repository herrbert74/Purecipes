package app.purecipes.feature.cooking.data.repository

import app.purecipes.feature.cooking.data.datasource.CookingVoiceControlUsageDataSource
import io.kotest.matchers.shouldBe
import kotlinx.coroutines.test.runTest
import kotlin.test.Test

class CookingVoiceControlUsageAccessorTest {

	@Test
	fun `marking cooking voice control used delegates to the local datasource`() = runTest {
		val accessor = CookingVoiceControlUsageAccessor(InMemoryCookingVoiceControlUsageLocalDataSource())

		accessor.isCookingVoiceControlUsed() shouldBe false

		accessor.markCookingVoiceControlUsed()

		accessor.isCookingVoiceControlUsed() shouldBe true
	}

	private class InMemoryCookingVoiceControlUsageLocalDataSource(
		private var used: Boolean = false,
	) : CookingVoiceControlUsageDataSource.Local {

		override fun isCookingVoiceControlUsed(): Boolean = used

		override fun setCookingVoiceControlUsed(used: Boolean) {
			this.used = used
		}
	}
}
