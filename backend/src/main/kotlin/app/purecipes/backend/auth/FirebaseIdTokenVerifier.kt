package app.purecipes.backend.auth

interface FirebaseIdTokenVerifier {

	suspend fun verify(idToken: String): GoogleIdTokenVerificationResult
}
