package app.purecipes.feature.review.data.datasource

import app.purecipes.feature.review.domain.runtime.IosReviewNativeBridge
import dev.zacsweers.metro.Inject

@Inject
actual class ReviewPlatformDataSource actual constructor() {

	actual fun requestReview() {
		IosReviewNativeBridge.requestReview()
	}
}
