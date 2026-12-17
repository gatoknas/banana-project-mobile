package org.banana.project.data.repository

import android.content.SharedPreferences
import org.banana.project.data.network.BananaApi
import org.banana.project.data.network.models.LoginRequest
import org.banana.project.data.network.models.MeResponse
import org.banana.project.model.User
import org.banana.project.utils.AppLogger
import org.banana.project.utils.JwtDecoder
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class AuthRepositoryImpl @Inject constructor(
    private val api: BananaApi,
    private val encryptedPrefs: SharedPreferences
) : AuthRepository {

    companion object {
        const val KEY_ACCESS_TOKEN = "access_token"
        const val KEY_REFRESH_TOKEN = "refresh_token"
        const val KEY_AUTH_PROVIDER = "auth_provider"
        const val KEY_OIDC_AUTH_STATE = "oidc_auth_state"
        const val KEY_CACHED_USER_ID = "cached_user_id"
        const val KEY_CACHED_USERNAME = "cached_username"
        const val KEY_CACHED_FULL_NAME = "cached_full_name"
        const val KEY_CACHED_ROLE = "cached_role"

        const val PROVIDER_OIDC = "oidc"
        const val PROVIDER_LEGACY = "legacy"
    }

    override suspend fun login(username: String, password: String): Result<Unit> {
        return try {
            val response = api.login(LoginRequest(username, password))

            encryptedPrefs.edit()
                .putString(KEY_ACCESS_TOKEN, response.token)
                .putString(KEY_REFRESH_TOKEN, response.refreshToken)
                .putString(KEY_AUTH_PROVIDER, PROVIDER_LEGACY)
                .apply()

            // Hydrate cached offline profile when /api/v1/me is available, falling back to JWT claims
            val me = runCatching { api.getMe() }.getOrNull()
            if (me != null) {
                cacheUser(me.toDomainUser())
            } else {
                decodeLegacyUserFromToken(response.token)?.let { cacheUser(it) }
            }

            Result.success(Unit)
        } catch (e: Exception) {
            AppLogger.e("Login failed", e)
            Result.failure(e)
        }
    }

    override suspend fun completeOidcLogin(
        accessToken: String,
        refreshToken: String?,
        authStateJson: String?
    ): Result<User> {
        return try {
            val editor = encryptedPrefs.edit()
                .putString(KEY_ACCESS_TOKEN, accessToken)
                .putString(KEY_AUTH_PROVIDER, PROVIDER_OIDC)
            if (!refreshToken.isNullOrBlank()) {
                editor.putString(KEY_REFRESH_TOKEN, refreshToken)
            }
            if (!authStateJson.isNullOrBlank()) {
                editor.putString(KEY_OIDC_AUTH_STATE, authStateJson)
            }
            editor.apply()

            val me = api.getMe()
            val user = me.toDomainUser()
            cacheUser(user)
            Result.success(user)
        } catch (e: Exception) {
            AppLogger.e("OIDC login profile hydration failed", e)
            encryptedPrefs.edit().clear().apply()
            Result.failure(e)
        }
    }

    override fun logout() {
        encryptedPrefs.edit().clear().apply()
    }

    override fun getAccessToken(): String? {
        return encryptedPrefs.getString(KEY_ACCESS_TOKEN, null)
    }

    override fun getRefreshToken(): String? {
        return encryptedPrefs.getString(KEY_REFRESH_TOKEN, null)
    }

    override fun getAuthProvider(): String {
        return encryptedPrefs.getString(KEY_AUTH_PROVIDER, PROVIDER_LEGACY) ?: PROVIDER_LEGACY
    }

    override fun hasOfflineSession(): Boolean {
        val hasToken = !getAccessToken().isNullOrBlank() || !getRefreshToken().isNullOrBlank()
        return hasToken && getCurrentUser() != null
    }

    override fun getCurrentUser(): User? {
        val cachedId = encryptedPrefs.getString(KEY_CACHED_USER_ID, null)
        val cachedUsername = encryptedPrefs.getString(KEY_CACHED_USERNAME, null)
        val cachedFullName = encryptedPrefs.getString(KEY_CACHED_FULL_NAME, null)
        val cachedRole = encryptedPrefs.getString(KEY_CACHED_ROLE, null)

        if (!cachedId.isNullOrBlank() && !cachedUsername.isNullOrBlank() && !cachedRole.isNullOrBlank()) {
            return User(
                id = cachedId,
                username = cachedUsername,
                name = cachedFullName ?: cachedUsername,
                role = cachedRole
            )
        }

        val token = getAccessToken() ?: return null
        return decodeLegacyUserFromToken(token)
    }

    private fun cacheUser(user: User) {
        encryptedPrefs.edit()
            .putString(KEY_CACHED_USER_ID, user.id)
            .putString(KEY_CACHED_USERNAME, user.username)
            .putString(KEY_CACHED_FULL_NAME, user.name)
            .putString(KEY_CACHED_ROLE, user.role)
            .apply()
    }

    private fun MeResponse.toDomainUser(): User {
        return User(
            id = id.toString(),
            username = username,
            name = fullName.ifBlank { username },
            role = mapBackendRole(role)
        )
    }

    private fun decodeLegacyUserFromToken(token: String): User? {
        val claims = JwtDecoder.decodePayload(token)
        val username = claims["username"] ?: return null
        val displayRole = mapBackendRole(claims["role"] ?: "")
        val name = if (username == "admin") "Administrador Ayurami" else username
        val id = claims["id"] ?: username
        return User(
            id = id,
            username = username,
            name = name,
            role = displayRole
        )
    }

    private fun mapBackendRole(backendRole: String): String {
        return when (backendRole) {
            "ayurami-admin" -> "Administrador"
            "ayurami-salesperson" -> "Vendedor"
            else -> "Cliente"
        }
    }
}
