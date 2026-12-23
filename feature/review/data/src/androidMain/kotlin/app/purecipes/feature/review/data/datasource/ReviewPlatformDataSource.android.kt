package app.purecipes.feature.review.data.datasource

import app.purecipes.feature.review.data.runtime.ReviewAndroidRuntime
import dev.zacsweers.metro.Inject

@Inject
actual class ReviewPlatformDataSource actual constructor() {

	actual fun requestReview() {
		ReviewAndroidRuntime.requestReview()
	}
}
