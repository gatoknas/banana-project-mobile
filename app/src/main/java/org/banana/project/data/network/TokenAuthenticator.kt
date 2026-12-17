package org.banana.project.data.network

import android.content.SharedPreferences
import okhttp3.Authenticator
import okhttp3.Request
import okhttp3.Response
import okhttp3.Route
import org.banana.project.data.auth.OidcRefreshOutcome
import org.banana.project.data.auth.OidcTokenRefresher
import org.banana.project.data.network.models.RefreshRequest
import org.banana.project.data.repository.AuthRepositoryImpl
import java.io.IOException
import javax.inject.Inject
import javax.inject.Provider

class TokenAuthenticator @Inject constructor(
    private val encryptedPrefs: SharedPreferences,
    private val apiProvider: Provider<BananaApi>,
    private val oidcTokenRefresher: OidcTokenRefresher
) : Authenticator {

    override fun authenticate(route: Route?, response: Response): Request? {
        // Avoid infinite retry loops on refresh endpoints or repeated 401 responses
        if (response.request.url.pathSegments.lastOrNull() == "refresh" || responseCount(response) >= 2) {
            return null
        }

        synchronized(this) {
            val currentToken = encryptedPrefs.getString(AuthRepositoryImpl.KEY_ACCESS_TOKEN, null)
            val requestToken = response.request.header("Authorization")?.removePrefix("Bearer ")

            // If another concurrent request already rotated the token, retry with the fresh token
            if (!currentToken.isNullOrBlank() && currentToken != requestToken) {
                return response.request.newBuilder()
                    .header("Authorization", "Bearer $currentToken")
                    .build()
            }

            val refreshToken = encryptedPrefs.getString(AuthRepositoryImpl.KEY_REFRESH_TOKEN, null)
                ?: return null

            val provider = encryptedPrefs.getString(
                AuthRepositoryImpl.KEY_AUTH_PROVIDER,
                AuthRepositoryImpl.PROVIDER_LEGACY
            ) ?: AuthRepositoryImpl.PROVIDER_LEGACY

            return if (provider == AuthRepositoryImpl.PROVIDER_OIDC) {
                refreshWithOidc(response, refreshToken)
            } else {
                refreshWithLegacy(response, refreshToken)
            }
        }
    }

    private fun refreshWithOidc(response: Response, refreshToken: String): Request? {
        return when (val outcome = oidcTokenRefresher.refreshAccessToken(refreshToken)) {
            is OidcRefreshOutcome.Success -> {
                val editor = encryptedPrefs.edit()
                    .putString(AuthRepositoryImpl.KEY_ACCESS_TOKEN, outcome.accessToken)
                if (!outcome.refreshToken.isNullOrBlank()) {
                    editor.putString(AuthRepositoryImpl.KEY_REFRESH_TOKEN, outcome.refreshToken)
                }
                editor.apply()

                response.request.newBuilder()
                    .header("Authorization", "Bearer ${outcome.accessToken}")
                    .build()
            }
            is OidcRefreshOutcome.Revoked -> {
                // Session explicitly revoked in Authentik: clear credentials so POS prompts re-login
                encryptedPrefs.edit().clear().apply()
                null
            }
            is OidcRefreshOutcome.TransientFailure -> {
                // Network offline / transient error: preserve cached offline POS shift & SQLDelight queue
                null
            }
        }
    }

    private fun refreshWithLegacy(response: Response, refreshToken: String): Request? {
        return try {
            val refreshResponse = apiProvider.get().refreshToken(RefreshRequest(refreshToken)).execute()
            if (refreshResponse.isSuccessful) {
                val newTokens = refreshResponse.body()
                if (newTokens != null) {
                    encryptedPrefs.edit()
                        .putString(AuthRepositoryImpl.KEY_ACCESS_TOKEN, newTokens.token)
                        .putString(AuthRepositoryImpl.KEY_REFRESH_TOKEN, newTokens.refreshToken)
                        .apply()

                    return response.request.newBuilder()
                        .header("Authorization", "Bearer ${newTokens.token}")
                        .build()
                }
            } else if (refreshResponse.code() == 401 || refreshResponse.code() == 403) {
                encryptedPrefs.edit().clear().apply()
            }
            null
        } catch (_: IOException) {
            // Preserve offline session when network is temporarily unreachable
            null
        }
    }

    private fun responseCount(response: Response): Int {
        var count = 1
        var prior = response.priorResponse
        while (prior != null) {
            count++
            prior = prior.priorResponse
        }
        return count
    }
}
