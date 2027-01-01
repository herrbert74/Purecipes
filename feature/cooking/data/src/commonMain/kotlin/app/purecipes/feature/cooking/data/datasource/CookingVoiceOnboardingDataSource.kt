package app.purecipes.feature.cooking.data.datasource

interface CookingVoiceOnboardingDataSource {

	interface Local {

		fun isCookingVoiceOnboardingCompleted(): Boolean

		fun setCookingVoiceOnboardingCompleted(completed: Boolean)
	}
}
