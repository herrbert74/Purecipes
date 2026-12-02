package app.purecipes.backend.auth

import app.purecipes.shared.domain.model.VerifiedGoogleUser

sealed interface GoogleIdTokenVerificationResult {

	data class Success(val user: VerifiedGoogleUser) : GoogleIdTokenVerificationResult

	data class Invalid(val detail: String) : GoogleIdTokenVerificationResult

	data class ConfigurationError(val detail: String) : GoogleIdTokenVerificationResult
}
