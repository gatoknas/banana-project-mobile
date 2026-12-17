package org.banana.project.data.repository

import org.banana.project.model.User

interface AuthRepository {
    suspend fun login(username: String, password: String): Result<Unit>
    suspend fun completeOidcLogin(
        accessToken: String,
        refreshToken: String?,
        authStateJson: String? = null
    ): Result<User>
    fun logout()
    fun getAccessToken(): String?
    fun getRefreshToken(): String?
    fun getAuthProvider(): String
    fun hasOfflineSession(): Boolean
    fun getCurrentUser(): User?
}
