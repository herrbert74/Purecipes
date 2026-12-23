package app.purecipes.feature.settings.ui

import io.kotest.matchers.shouldBe
import kotlin.test.Test

class StoreListingUrlTest {

	@Test
	fun `play store listing uses the production package name`() {
		PLAY_STORE_LISTING_URL shouldBe "https://play.google.com/store/apps/details?id=app.purecipes"
	}

	@Test
	fun `app store listing opens the write review page`() {
		APP_STORE_WRITE_REVIEW_URL shouldBe "https://apps.apple.com/app/id6812496893?action=write-review"
	}
}
