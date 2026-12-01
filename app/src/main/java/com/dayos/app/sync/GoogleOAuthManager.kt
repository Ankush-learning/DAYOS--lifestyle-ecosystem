package com.dayos.app.sync

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.util.Base64
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import com.dayos.app.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okhttp3.FormBody
import okhttp3.OkHttpClient
import okhttp3.Request
import java.security.MessageDigest
import java.security.SecureRandom

@Serializable
private data class TokenResponseDto(
    val access_token: String,
    val expires_in: Long = 3600,
    val refresh_token: String? = null,
    val token_type: String = "Bearer"
)

/**
 * OAuth 2.0 PKCE authentication manager for Google Calendar API.
 * Uses EncryptedSharedPreferences for token persistence and never hardcodes secrets.
 */
class GoogleOAuthManager(
    context: Context,
    private val httpClient: OkHttpClient = OkHttpClient()
) {
    private val json = Json { ignoreUnknownKeys = true }

    private val masterKey = MasterKey.Builder(context)
        .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
        .build()

    private val prefs = EncryptedSharedPreferences.create(
        context,
        "dayos_oauth_secure_prefs",
        masterKey,
        EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
        EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
    )

    val redirectUri: String = "com.dayos.app://oauth2redirect"
    val clientId: String get() = prefs.getString(KEY_CUSTOM_CLIENT_ID, null)?.ifBlank { null }
        ?: BuildConfig.GOOGLE_OAUTH_CLIENT_ID

    fun isConfigured(): Boolean = clientId.isNotBlank()

    fun isSignedIn(): Boolean = !prefs.getString(KEY_ACCESS_TOKEN, null).isNullOrBlank()

    fun getAccountEmail(): String? = prefs.getString(KEY_ACCOUNT_EMAIL, null)

    fun saveCustomClientId(newClientId: String) {
        prefs.edit().putString(KEY_CUSTOM_CLIENT_ID, newClientId.trim()).apply()
    }

    /**
     * Builds an OAuth 2.0 Authorization Code + PKCE browser intent for Google Calendar.
     */
    fun buildAuthIntent(): Intent {
        val verifier = generateCodeVerifier()
        val challenge = generateCodeChallenge(verifier)
        prefs.edit().putString(KEY_PKCE_VERIFIER, verifier).apply()

        val uri = Uri.parse("https://accounts.google.com/o/oauth2/v2/auth").buildUpon()
            .appendQueryParameter("client_id", clientId)
            .appendQueryParameter("redirect_uri", redirectUri)
            .appendQueryParameter("response_type", "code")
            .appendQueryParameter("scope", "https://www.googleapis.com/auth/calendar email profile")
            .appendQueryParameter("access_type", "offline")
            .appendQueryParameter("prompt", "consent")
            .appendQueryParameter("code_challenge", challenge)
            .appendQueryParameter("code_challenge_method", "S256")
            .build()

        return Intent(Intent.ACTION_VIEW, uri)
    }

    /**
     * Exchanges the OAuth redirect code for access and refresh tokens.
     */
    suspend fun handleAuthRedirect(redirectData: Uri): Result<Unit> = withContext(Dispatchers.IO) {
        val code = redirectData.getQueryParameter("code")
            ?: return@withContext Result.failure(IllegalArgumentException("Missing authorization code"))
        val verifier = prefs.getString(KEY_PKCE_VERIFIER, null)
            ?: return@withContext Result.failure(IllegalStateException("Missing PKCE verifier"))

        val body = FormBody.Builder()
            .add("client_id", clientId)
            .add("code", code)
            .add("code_verifier", verifier)
            .add("grant_type", "authorization_code")
            .add("redirect_uri", redirectUri)
            .build()

        val request = Request.Builder()
            .url("https://oauth2.googleapis.com/token")
            .post(body)
            .build()

        runCatching {
            httpClient.newCall(request).execute().use { response ->
                val raw = response.body?.string().orEmpty()
                if (!response.isSuccessful) {
                    error("OAuth token exchange failed (${response.code}): $raw")
                }
                val dto = json.decodeFromString<TokenResponseDto>(raw)
                val expiry = System.currentTimeMillis() + (dto.expires_in - 60) * 1000L
                prefs.edit()
                    .putString(KEY_ACCESS_TOKEN, dto.access_token)
                    .putLong(KEY_EXPIRES_AT, expiry)
                    .apply {
                        dto.refresh_token?.let { putString(KEY_REFRESH_TOKEN, it) }
                    }
                    .apply()
            }
        }
    }

    /**
     * Returns a valid access token, refreshing automatically if expired.
     */
    suspend fun getValidAccessToken(): String? = withContext(Dispatchers.IO) {
        val current = prefs.getString(KEY_ACCESS_TOKEN, null) ?: return@withContext null
        val expiresAt = prefs.getLong(KEY_EXPIRES_AT, 0L)
        if (System.currentTimeMillis() < expiresAt) return@withContext current

        val refreshToken = prefs.getString(KEY_REFRESH_TOKEN, null) ?: return@withContext null
        val body = FormBody.Builder()
            .add("client_id", clientId)
            .add("refresh_token", refreshToken)
            .add("grant_type", "refresh_token")
            .build()

        val request = Request.Builder()
            .url("https://oauth2.googleapis.com/token")
            .post(body)
            .build()

        runCatching {
            httpClient.newCall(request).execute().use { response ->
                if (!response.isSuccessful) return@withContext null
                val dto = json.decodeFromString<TokenResponseDto>(response.body?.string().orEmpty())
                val expiry = System.currentTimeMillis() + (dto.expires_in - 60) * 1000L
                prefs.edit()
                    .putString(KEY_ACCESS_TOKEN, dto.access_token)
                    .putLong(KEY_EXPIRES_AT, expiry)
                    .apply()
                dto.access_token
            }
        }.getOrNull()
    }

    fun signOut() {
        prefs.edit()
            .remove(KEY_ACCESS_TOKEN)
            .remove(KEY_REFRESH_TOKEN)
            .remove(KEY_EXPIRES_AT)
            .remove(KEY_ACCOUNT_EMAIL)
            .apply()
    }

    private fun generateCodeVerifier(): String {
        val bytes = ByteArray(32)
        SecureRandom().nextBytes(bytes)
        return Base64.encodeToString(bytes, Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING)
    }

    private fun generateCodeChallenge(verifier: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(verifier.toByteArray(Charsets.US_ASCII))
        return Base64.encodeToString(digest, Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING)
    }

    companion object {
        private const val KEY_ACCESS_TOKEN = "access_token"
        private const val KEY_REFRESH_TOKEN = "refresh_token"
        private const val KEY_EXPIRES_AT = "expires_at"
        private const val KEY_ACCOUNT_EMAIL = "account_email"
        private const val KEY_PKCE_VERIFIER = "pkce_verifier"
        private const val KEY_CUSTOM_CLIENT_ID = "custom_client_id"
    }
}
