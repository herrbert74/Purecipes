package app.purecipes.feature.review.domain.runtime

object IosReviewNativeBridge {

	private var requestReviewHandler: (() -> Unit)? = null

	fun registerHandler(requestReview: () -> Unit) {
		requestReviewHandler = requestReview
	}

	fun requestReview() {
		requestReviewHandler?.invoke()
	}
}
