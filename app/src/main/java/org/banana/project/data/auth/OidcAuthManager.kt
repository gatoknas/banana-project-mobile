package org.banana.project.data.auth

import android.content.Context
import android.content.Intent
import android.net.Uri
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import net.openid.appauth.AuthState
import net.openid.appauth.AuthorizationException
import net.openid.appauth.AuthorizationRequest
import net.openid.appauth.AuthorizationResponse
import net.openid.appauth.AuthorizationService
import net.openid.appauth.AuthorizationServiceConfiguration
import net.openid.appauth.ResponseTypeValues
import okhttp3.FormBody
import okhttp3.OkHttpClient
import okhttp3.Request
import org.banana.project.BuildConfig
import java.io.IOException
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.coroutines.resume

data class OidcTokenPair(
    val accessToken: String,
    val refreshToken: String?,
    val authStateJson: String
)

sealed class OidcRefreshOutcome {
    data class Success(val accessToken: String, val refreshToken: String?) : OidcRefreshOutcome()
    data class Revoked(val reason: String) : OidcRefreshOutcome()
    data class TransientFailure(val reason: String) : OidcRefreshOutcome()
}

interface OidcTokenRefresher {
    fun refreshAccessToken(refreshToken: String): OidcRefreshOutcome
}

@Serializable
private data class OidcTokenEndpointResponse(
    @SerialName("access_token") val accessToken: String? = null,
    @SerialName("refresh_token") val refreshToken: String? = null,
    val error: String? = null,
    @SerialName("error_description") val errorDescription: String? = null
)

@Singleton
class OidcAuthManager @Inject constructor() : OidcTokenRefresher {

    private val json = Json { ignoreUnknownKeys = true }
    private val tokenHttpClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .build()

    private fun normalizedIssuerBase(): String {
        val raw = BuildConfig.OIDC_ISSUER_URI.trim().trimEnd('/')
        return raw
    }

    /**
     * Authentik OIDC standard endpoints sit under the shared /application/o/ prefix
     * (authorize/, token/, end-session/), while issuer is /application/o/<slug>/.
     */
    private fun authentikBaseOAuthUrl(): String {
        val issuer = normalizedIssuerBase()
        val marker = "/application/o/"
        val idx = issuer.indexOf(marker)
        return if (idx >= 0) {
            issuer.substring(0, idx + marker.length).trimEnd('/')
        } else {
            issuer
        }
    }

    private fun buildFallbackServiceConfig(): AuthorizationServiceConfiguration {
        val base = authentikBaseOAuthUrl()
        return AuthorizationServiceConfiguration(
            Uri.parse("$base/authorize/"),
            Uri.parse("$base/token/"),
            null,
            Uri.parse("${normalizedIssuerBase()}/end-session/")
        )
    }

    suspend fun createAuthorizationIntent(context: Context): Result<Intent> {
        val config = fetchServiceConfigOrFallback()
        return try {
            val authRequest = AuthorizationRequest.Builder(
                config,
                BuildConfig.OIDC_CLIENT_ID,
                ResponseTypeValues.CODE,
                Uri.parse(BuildConfig.OIDC_REDIRECT_URI)
            )
                .setScope(BuildConfig.OIDC_SCOPE)
                .build()

            val authService = AuthorizationService(context)
            try {
                val intent = authService.getAuthorizationRequestIntent(authRequest)
                Result.success(intent)
            } finally {
                authService.dispose()
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun exchangeAuthorizationResult(
        context: Context,
        resultIntent: Intent?
    ): Result<OidcTokenPair> {
        if (resultIntent == null) {
            return Result.failure(IllegalStateException("Inicio de sesión cancelado."))
        }

        val response = AuthorizationResponse.fromIntent(resultIntent)
        val exception = AuthorizationException.fromIntent(resultIntent)

        if (response == null) {
            val msg = exception?.errorDescription
                ?: exception?.message
                ?: "No se recibió respuesta de autorización de Authentik."
            return Result.failure(IllegalStateException(msg))
        }

        val authState = AuthState(response, exception)
        val tokenRequest = response.createTokenExchangeRequest()
        val authService = AuthorizationService(context)

        return suspendCancellableCoroutine { continuation ->
            continuation.invokeOnCancellation { authService.dispose() }
            authService.performTokenRequest(tokenRequest) { tokenResponse, tokenException ->
                authService.dispose()
                authState.update(tokenResponse, tokenException)
                if (tokenResponse != null && !tokenResponse.accessToken.isNullOrBlank()) {
                    continuation.resume(
                        Result.success(
                            OidcTokenPair(
                                accessToken = tokenResponse.accessToken!!,
                                refreshToken = tokenResponse.refreshToken,
                                authStateJson = authState.jsonSerializeString()
                            )
                        )
                    )
                } else {
                    val msg = tokenException?.errorDescription
                        ?: tokenException?.message
                        ?: "No se pudo intercambiar el código de autorización con Authentik."
                    continuation.resume(Result.failure(IllegalStateException(msg)))
                }
            }
        }
    }

    override fun refreshAccessToken(refreshToken: String): OidcRefreshOutcome {
        val tokenUrl = "${authentikBaseOAuthUrl()}/token/"
        val formBody = FormBody.Builder()
            .add("grant_type", "refresh_token")
            .add("client_id", BuildConfig.OIDC_CLIENT_ID)
            .add("refresh_token", refreshToken)
            .build()

        val request = Request.Builder()
            .url(tokenUrl)
            .post(formBody)
            .header("Accept", "application/json")
            .build()

        return try {
            tokenHttpClient.newCall(request).execute().use { resp ->
                val rawBody = resp.body?.string().orEmpty()
                if (resp.isSuccessful) {
                    val parsed = runCatching {
                        json.decodeFromString<OidcTokenEndpointResponse>(rawBody)
                    }.getOrNull()
                    val newAccess = parsed?.accessToken
                    if (!newAccess.isNullOrBlank()) {
                        OidcRefreshOutcome.Success(
                            accessToken = newAccess,
                            refreshToken = parsed.refreshToken ?: refreshToken
                        )
                    } else {
                        OidcRefreshOutcome.TransientFailure("Respuesta de token vacía")
                    }
                } else if (resp.code == 400 || resp.code == 401) {
                    val parsed = runCatching {
                        json.decodeFromString<OidcTokenEndpointResponse>(rawBody)
                    }.getOrNull()
                    if (parsed?.error == "invalid_grant" || resp.code == 401) {
                        OidcRefreshOutcome.Revoked(parsed?.errorDescription ?: "Sesión revocada en Authentik")
                    } else {
                        OidcRefreshOutcome.TransientFailure("HTTP ${resp.code}: ${parsed?.error ?: rawBody}")
                    }
                } else {
                    OidcRefreshOutcome.TransientFailure("HTTP ${resp.code}")
                }
            }
        } catch (e: IOException) {
            // Network offline or timeout: preserve cached offline POS session
            OidcRefreshOutcome.TransientFailure(e.message ?: "Sin conexión a red")
        } catch (e: Exception) {
            OidcRefreshOutcome.TransientFailure(e.message ?: "Error inesperado al renovar token")
        }
    }

    private suspend fun fetchServiceConfigOrFallback(): AuthorizationServiceConfiguration {
        val issuerUri = Uri.parse(normalizedIssuerBase())
        return suspendCancellableCoroutine { continuation ->
            AuthorizationServiceConfiguration.fetchFromIssuer(issuerUri) { config, _ ->
                if (continuation.isActive) {
                    continuation.resume(config ?: buildFallbackServiceConfig())
                }
            }
        }
    }
}
