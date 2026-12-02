package app.purecipes.backend.auth

interface GoogleIdTokenVerifier {

	suspend fun verify(idToken: String): GoogleIdTokenVerificationResult
}
