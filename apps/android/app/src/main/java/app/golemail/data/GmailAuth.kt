package app.golemail.data

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import com.google.android.gms.auth.GoogleAuthUtil
import com.google.android.gms.auth.api.identity.AuthorizationRequest
import com.google.android.gms.auth.api.identity.Identity
import com.google.android.gms.common.api.Scope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext

class ConsentRequired(val intent: PendingIntent) : Exception("Gmail access needs your consent")

class GmailAuth(private val context: Context) {
    private val client get() = Identity.getAuthorizationClient(context)

    private val request = AuthorizationRequest.builder()
        .setRequestedScopes(listOf(Scope(SCOPE)))
        .build()

    @Volatile private var token: String? = null
    @Volatile private var issuedAt = 0L

    suspend fun token(): String {
        val current = token
        if (current != null && System.currentTimeMillis() - issuedAt < TOKEN_LIFETIME_MS) return current
        val result = client.authorize(request).await()
        val pending = result.pendingIntent
        if (result.hasResolution() && pending != null) throw ConsentRequired(pending)
        return remember(result.accessToken)
    }

    fun acceptConsent(data: Intent?): String {
        val result = client.getAuthorizationResultFromIntent(data)
        return remember(result.accessToken)
    }

    suspend fun invalidate(stale: String) {
        token = null
        withContext(Dispatchers.IO) {
            runCatching { GoogleAuthUtil.clearToken(context, stale) }
        }
    }

    private fun remember(value: String?): String {
        val accessToken = value ?: error("Google did not return an access token")
        token = accessToken
        issuedAt = System.currentTimeMillis()
        return accessToken
    }

    companion object {
        const val SCOPE = "https://www.googleapis.com/auth/gmail.modify"
        private const val TOKEN_LIFETIME_MS = 45 * 60 * 1000L
    }
}
