package com.example.data.local

import android.content.Context
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.GetCredentialException
import androidx.credentials.exceptions.NoCredentialException
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential.Companion.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Locale
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec

data class GoogleProfile(
    val email: String,
    val displayName: String
)

sealed class GoogleSignInOutcome {
    data class Success(val profile: GoogleProfile) : GoogleSignInOutcome()
    data object Cancelled : GoogleSignInOutcome()
    data class Unavailable(val message: String) : GoogleSignInOutcome()
}

object LocalAuthManager {
    private const val PBKDF2_ALGORITHM = "PBKDF2WithHmacSHA1"
    private const val ITERATIONS = 10_000
    private const val KEY_LENGTH_BITS = 256
    private const val SALT_BYTES = 16
    private val EMAIL_REGEX = Regex("^[A-Za-z0-9._%+\\-]+@[A-Za-z0-9.\\-]+\\.[A-Za-z]{2,}$")

    fun normalizeEmail(raw: String): String = raw.trim().lowercase(Locale.US)

    fun isValidEmail(raw: String): Boolean {
        val email = normalizeEmail(raw)
        return email.length in 5..120 && EMAIL_REGEX.matches(email)
    }

    fun generateSaltHex(): String {
        val bytes = ByteArray(SALT_BYTES)
        SecureRandom().nextBytes(bytes)
        return bytes.joinToString("") { "%02x".format(it) }
    }

    fun hashPassword(password: String, saltHex: String): String {
        val salt = hexToBytes(saltHex)
        val spec = PBEKeySpec(password.toCharArray(), salt, ITERATIONS, KEY_LENGTH_BITS)
        val bytes = SecretKeyFactory.getInstance(PBKDF2_ALGORITHM).generateSecret(spec).encoded
        spec.clearPassword()
        return bytes.joinToString("") { "%02x".format(it) }
    }

    fun verifyPassword(password: String, saltHex: String, expectedHashHex: String): Boolean {
        if (password.isEmpty() || saltHex.isBlank() || expectedHashHex.isBlank()) return false
        val actual = runCatching { hashPassword(password, saltHex) }.getOrNull() ?: return false
        return MessageDigest.isEqual(
            actual.toByteArray(Charsets.UTF_8),
            expectedHashHex.toByteArray(Charsets.UTF_8)
        )
    }

    fun getWebClientId(context: Context): String? {
        val resId = context.resources.getIdentifier("default_web_client_id", "string", context.packageName)
        if (resId == 0) return null
        val clientId = runCatching { context.getString(resId) }.getOrNull()?.trim().orEmpty()
        if (
            clientId.isEmpty() ||
            clientId.contains("placeholder", ignoreCase = true) ||
            !clientId.endsWith(".apps.googleusercontent.com")
        ) {
            return null
        }
        return clientId
    }

    fun isGoogleSignInConfigured(context: Context): Boolean = getWebClientId(context) != null

    suspend fun requestGoogleSignIn(context: Context): GoogleSignInOutcome {
        val webClientId = getWebClientId(context)
            ?: return GoogleSignInOutcome.Unavailable(
                "Google Sign-In is not configured in this build. Create an account or sign in with email below."
            )

        val credentialManager = CredentialManager.create(context)
        val option = GetSignInWithGoogleOption.Builder(webClientId).build()
        val request = GetCredentialRequest.Builder()
            .addCredentialOption(option)
            .build()

        return try {
            val result = credentialManager.getCredential(context = context, request = request)
            val credential = result.credential
            if (credential is CustomCredential && credential.type == TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
                val googleCred = GoogleIdTokenCredential.createFrom(credential.data)
                val email = normalizeEmail(googleCred.id)
                if (email.isBlank()) {
                    GoogleSignInOutcome.Unavailable(
                        "Could not read your Google email. Please use Sign Up with email below."
                    )
                } else {
                    val name = googleCred.displayName?.trim().orEmpty()
                        .ifBlank { email.substringBefore("@").replaceFirstChar { it.uppercase() } }
                    GoogleSignInOutcome.Success(GoogleProfile(email = email, displayName = name))
                }
            } else {
                GoogleSignInOutcome.Unavailable(
                    "Google Sign-In returned an unexpected response. Use Sign Up with email below."
                )
            }
        } catch (_: GetCredentialCancellationException) {
            GoogleSignInOutcome.Cancelled
        } catch (_: NoCredentialException) {
            GoogleSignInOutcome.Unavailable(
                "No Google account available on this device. Use Sign Up with email below."
            )
        } catch (e: GetCredentialException) {
            GoogleSignInOutcome.Unavailable(
                "Google Sign-In couldn't finish in this APK (${e.type}). Use Sign Up with email below."
            )
        } catch (_: Exception) {
            GoogleSignInOutcome.Unavailable(
                "Google Sign-In unavailable right now. Use Sign Up with email below."
            )
        }
    }

    private fun hexToBytes(hex: String): ByteArray {
        val clean = hex.trim()
        val len = clean.length
        if (len % 2 != 0) return ByteArray(0)
        return ByteArray(len / 2) { i ->
            clean.substring(i * 2, i * 2 + 2).toInt(16).toByte()
        }
    }
}
