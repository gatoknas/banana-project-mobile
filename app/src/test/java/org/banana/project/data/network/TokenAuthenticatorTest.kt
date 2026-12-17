package org.banana.project.data.network

import android.content.SharedPreferences
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import org.banana.project.data.auth.OidcRefreshOutcome
import org.banana.project.data.auth.OidcTokenRefresher
import org.banana.project.data.repository.AuthRepositoryImpl
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test
import javax.inject.Provider

class TokenAuthenticatorTest {

    private class FakeSharedPreferences(initial: Map<String, String> = emptyMap()) : SharedPreferences {
        val map = initial.toMutableMap()
        override fun getAll(): MutableMap<String, *> = map
        override fun getString(key: String, defValue: String?): String? = map[key] ?: defValue
        override fun getStringSet(key: String, defValues: MutableSet<String>?): MutableSet<String>? = null
        override fun getInt(key: String, defValue: Int): Int = 0
        override fun getLong(key: String, defValue: Long): Long = 0L
        override fun getFloat(key: String, defValue: Float): Float = 0f
        override fun getBoolean(key: String, defValue: Boolean): Boolean = false
        override fun contains(key: String): Boolean = map.containsKey(key)
        override fun registerOnSharedPreferenceChangeListener(listener: SharedPreferences.OnSharedPreferenceChangeListener?) {}
        override fun unregisterOnSharedPreferenceChangeListener(listener: SharedPreferences.OnSharedPreferenceChangeListener?) {}
        override fun edit(): SharedPreferences.Editor = object : SharedPreferences.Editor {
            override fun putString(key: String, value: String?): SharedPreferences.Editor {
                if (value != null) map[key] = value else map.remove(key)
                return this
            }
            override fun putStringSet(key: String, values: MutableSet<String>?): SharedPreferences.Editor = this
            override fun putInt(key: String, value: Int): SharedPreferences.Editor = this
            override fun putLong(key: String, value: Long): SharedPreferences.Editor = this
            override fun putFloat(key: String, value: Float): SharedPreferences.Editor = this
            override fun putBoolean(key: String, value: Boolean): SharedPreferences.Editor = this
            override fun remove(key: String): SharedPreferences.Editor { map.remove(key); return this }
            override fun clear(): SharedPreferences.Editor { map.clear(); return this }
            override fun commit(): Boolean = true
            override fun apply() {}
        }
    }

    private fun build401Response(bearerToken: String): Response {
        val req = Request.Builder()
            .url("https://api.ayurami.com/api/v1/sales")
            .header("Authorization", "Bearer $bearerToken")
            .build()
        return Response.Builder()
            .request(req)
            .protocol(Protocol.HTTP_1_1)
            .code(401)
            .message("Unauthorized")
            .build()
    }

    @Test
    fun `OIDC refresh outcomes preserve offline session on transient failure and clear on revoke`() {
        data class TestCase(
            val name: String,
            val storedAccess: String,
            val requestAccess: String,
            val outcome: OidcRefreshOutcome,
            val expectRetryHeader: String?,
            val expectPrefsPreserved: Boolean
        )

        val cases = listOf(
            TestCase(
                name = "OIDC refresh success retries with rotated access token",
                storedAccess = "old_access",
                requestAccess = "old_access",
                outcome = OidcRefreshOutcome.Success("new_access", "new_refresh"),
                expectRetryHeader = "Bearer new_access",
                expectPrefsPreserved = true
            ),
            TestCase(
                name = "OIDC refresh revoked clears credentials cleanly",
                storedAccess = "old_access",
                requestAccess = "old_access",
                outcome = OidcRefreshOutcome.Revoked("invalid_grant"),
                expectRetryHeader = null,
                expectPrefsPreserved = false
            ),
            TestCase(
                name = "OIDC transient network failure preserves offline session",
                storedAccess = "old_access",
                requestAccess = "old_access",
                outcome = OidcRefreshOutcome.TransientFailure("offline"),
                expectRetryHeader = null,
                expectPrefsPreserved = true
            ),
            TestCase(
                name = "Already-rotated token is reused without extra refresh call",
                storedAccess = "fresh_access",
                requestAccess = "stale_access",
                outcome = OidcRefreshOutcome.Revoked("should not be called"),
                expectRetryHeader = "Bearer fresh_access",
                expectPrefsPreserved = true
            )
        )

        val unusedApiProvider = Provider<BananaApi> { throw AssertionError("Legacy API should not be called in OIDC mode") }

        cases.forEach { tc ->
            val prefs = FakeSharedPreferences(
                mapOf(
                    AuthRepositoryImpl.KEY_ACCESS_TOKEN to tc.storedAccess,
                    AuthRepositoryImpl.KEY_REFRESH_TOKEN to "refresh_tok",
                    AuthRepositoryImpl.KEY_AUTH_PROVIDER to AuthRepositoryImpl.PROVIDER_OIDC,
                    AuthRepositoryImpl.KEY_CACHED_USER_ID to "7"
                )
            )
            val refresher = object : OidcTokenRefresher {
                override fun refreshAccessToken(refreshToken: String): OidcRefreshOutcome = tc.outcome
            }
            val authenticator = TokenAuthenticator(prefs, unusedApiProvider, refresher)

            val retried = authenticator.authenticate(null, build401Response(tc.requestAccess))

            if (tc.expectRetryHeader != null) {
                assertNotNull(tc.name, retried)
                assertEquals(tc.name, tc.expectRetryHeader, retried?.header("Authorization"))
            } else {
                assertNull(tc.name, retried)
            }
            assertEquals(tc.name, tc.expectPrefsPreserved, prefs.contains(AuthRepositoryImpl.KEY_CACHED_USER_ID))
        }
    }
}
