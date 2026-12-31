package app.purecipes.feature.cooking.data.datasource

interface CookingVoiceControlUsageDataSource {

	interface Local {

		fun isCookingVoiceControlUsed(): Boolean

		fun setCookingVoiceControlUsed(used: Boolean)
	}
}
