package app.golemail.data

import android.content.Context
import app.golemail.BuildConfig

class Settings(context: Context) {
    private val prefs = context.getSharedPreferences("golemail", Context.MODE_PRIVATE)

    var serverUrl: String
        get() = prefs.getString("server_url", null) ?: BuildConfig.DEFAULT_SERVER_URL
        set(value) = prefs.edit().putString("server_url", value.trim().trimEnd('/')).apply()

    var accessKey: String
        get() = prefs.getString("access_key", "") ?: ""
        set(value) = prefs.edit().putString("access_key", value.trim()).apply()

    var fromAddresses: List<String>
        get() = prefs.getString("from_addresses", "").orEmpty().split(",").filter { it.isNotBlank() }
        set(value) = prefs.edit().putString("from_addresses", value.joinToString(",")).apply()

    var displayName: String
        get() = prefs.getString("display_name", "") ?: ""
        set(value) = prefs.edit().putString("display_name", value).apply()

    var gmailAddress: String
        get() = prefs.getString("gmail_address", "") ?: ""
        set(value) = prefs.edit().putString("gmail_address", value).apply()

    val domain: String
        get() = fromAddresses.firstOrNull()?.substringAfter('@').orEmpty()

    val isConfigured: Boolean
        get() = serverUrl.isNotBlank() && accessKey.isNotBlank() && fromAddresses.isNotEmpty() && gmailAddress.isNotBlank()

    val ownAddresses: Set<String>
        get() = (fromAddresses + gmailAddress).map { it.lowercase() }.filter { it.isNotBlank() }.toSet()
}
