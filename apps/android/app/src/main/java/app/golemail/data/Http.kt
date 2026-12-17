package app.golemail.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import java.net.HttpURLConnection
import java.net.URL

class HttpException(val code: Int, val body: String) : Exception("HTTP $code: ${body.take(300)}")

val AppJson = Json {
    ignoreUnknownKeys = true
    explicitNulls = false
}

suspend fun httpRequest(
    url: String,
    method: String,
    bearer: String,
    body: String? = null,
): String = withContext(Dispatchers.IO) {
    val connection = (URL(url).openConnection() as HttpURLConnection).apply {
        requestMethod = method
        connectTimeout = 15_000
        readTimeout = 30_000
        setRequestProperty("Authorization", "Bearer $bearer")
        setRequestProperty("Accept", "application/json")
    }
    try {
        if (body != null) {
            connection.doOutput = true
            connection.setRequestProperty("Content-Type", "application/json; charset=utf-8")
            connection.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
        }
        val code = connection.responseCode
        val stream = if (code in 200..299) connection.inputStream else connection.errorStream
        val text = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
        if (code !in 200..299) throw HttpException(code, text)
        text
    } finally {
        connection.disconnect()
    }
}
