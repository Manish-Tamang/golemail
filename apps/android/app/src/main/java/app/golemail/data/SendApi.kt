package app.golemail.data

import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString

class ServerException(val code: Int, message: String) : Exception(message)

class SendApi(private val settings: Settings) {

    suspend fun config(url: String = settings.serverUrl, key: String = settings.accessKey): ServerConfig {
        val response = try {
            httpRequest("${url.trimEnd('/')}/api/config", "GET", key)
        } catch (e: HttpException) {
            throw serverError(e)
        }
        return AppJson.decodeFromString(response)
    }

    suspend fun send(request: SendRequest): String {
        val body = AppJson.encodeToString(request)
        val response = try {
            httpRequest("${settings.serverUrl}/api/send", "POST", settings.accessKey, body)
        } catch (e: HttpException) {
            throw serverError(e)
        }
        return AppJson.decodeFromString<SendResponse>(response).id.orEmpty()
    }

    private fun serverError(e: HttpException): ServerException {
        val message = runCatching { AppJson.decodeFromString<SendResponse>(e.body).error }.getOrNull()
        return ServerException(e.code, message ?: "Server returned ${e.code}")
    }
}
