package app.purecipes.feature.navigation

import androidx.navigation3.runtime.NavKey
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
@SerialName("app.purecipes.feature.auth.ui.navigation.EmailSignInDestination")
data class EmailSignInDestination(
	val prefilledEmail: String = "",
	val showRegistrationSuccessMessage: Boolean = false,
) : NavKey
