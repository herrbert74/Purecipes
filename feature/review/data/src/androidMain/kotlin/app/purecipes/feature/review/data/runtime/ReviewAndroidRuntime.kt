package app.purecipes.feature.review.data.runtime

import android.app.Activity
import com.google.android.play.core.review.ReviewManagerFactory
import java.lang.ref.WeakReference

object ReviewAndroidRuntime {

	private var activityReference = WeakReference<Activity>(null)

	fun onActivityStarted(activity: Activity) {
		activityReference = WeakReference(activity)
	}

	fun onActivityStopped(activity: Activity) {
		if (activityReference.get() === activity) {
			activityReference = WeakReference(null)
		}
	}

	fun requestReview() {
		val activity = activityReference.get() ?: return
		val reviewManager = ReviewManagerFactory.create(activity)
		reviewManager.requestReviewFlow().addOnCompleteListener { request ->
			if (!request.isSuccessful) {
				return@addOnCompleteListener
			}
			val currentActivity = activityReference.get() ?: return@addOnCompleteListener
			reviewManager.launchReviewFlow(currentActivity, request.result)
		}
	}
}
