package app.purecipes.feature.onboarding.domain

data class OnboardingOutcome(
	val skipped: Boolean,
	val lastPageIndex: Int,
	val pageCount: Int,
)
