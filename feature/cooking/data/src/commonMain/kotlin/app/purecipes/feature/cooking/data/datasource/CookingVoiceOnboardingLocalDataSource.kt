package app.purecipes.feature.cooking.data.datasource

import com.russhwolf.settings.Settings
import com.russhwolf.settings.set
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesBinding
import dev.zacsweers.metro.Inject

@Inject
@ContributesBinding(AppScope::class)
internal class CookingVoiceOnboardingLocalDataSource(
	private val settings: Settings = Settings(),
	private val preferencesKey: String = DEFAULT_PREFERENCES_KEY,
) : CookingVoiceOnboardingDataSource.Local {

	override fun isCookingVoiceOnboardingCompleted(): Boolean =
		settings.getBoolean(preferencesKey, defaultValue = false)

	override fun setCookingVoiceOnboardingCompleted(completed: Boolean) {
		settings[preferencesKey] = completed
	}

	private companion object {

		const val DEFAULT_PREFERENCES_KEY = "purecipes.cooking.voiceOnboarding.completed"
	}
}
