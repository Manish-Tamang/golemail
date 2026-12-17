package app.golemail.data

import android.util.Base64
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID

object Mime {
    private const val CRLF = "\r\n"

    fun build(fromHeader: String, request: SendRequest): ByteArray {
        val boundary = "golemail-${UUID.randomUUID()}"
        val domain = request.from.substringAfter('@')
        val date = SimpleDateFormat("EEE, dd MMM yyyy HH:mm:ss Z", Locale.US).format(Date())
        val headers = buildList {
            add("From: $fromHeader")
            add("To: ${request.to.joinToString(", ")}")
            if (request.cc.isNotEmpty()) add("Cc: ${request.cc.joinToString(", ")}")
            add("Subject: ${encodeHeader(request.subject)}")
            add("Date: $date")
            add("Message-ID: <${UUID.randomUUID()}@$domain>")
            request.inReplyTo?.let(::oneLine)?.takeIf { it.isNotEmpty() }?.let { add("In-Reply-To: $it") }
            request.references?.let(::oneLine)?.takeIf { it.isNotEmpty() }?.let { add("References: $it") }
            add("MIME-Version: 1.0")
        }
        val body = StringBuilder(headers.joinToString(CRLF)).append(CRLF)
        if (request.html == null) {
            body.append(part("text/plain", request.text))
        } else {
            body.append("Content-Type: multipart/alternative; boundary=\"$boundary\"").append(CRLF).append(CRLF)
            body.append("--$boundary").append(CRLF).append(part("text/plain", request.text))
            body.append("--$boundary").append(CRLF).append(part("text/html", request.html))
            body.append("--$boundary--").append(CRLF)
        }
        return body.toString().toByteArray(Charsets.UTF_8)
    }

    private fun part(type: String, content: String): String =
        "Content-Type: $type; charset=UTF-8$CRLF" +
            "Content-Transfer-Encoding: base64$CRLF$CRLF" +
            Base64.encodeToString(content.toByteArray(Charsets.UTF_8), Base64.CRLF) + CRLF

    private fun oneLine(value: String): String = value.replace(Regex("\\s+"), " ").trim()

    private fun encodeHeader(value: String): String {
        val clean = oneLine(value)
        if (clean.all { it.code in 32..126 }) return clean
        val encoded = Base64.encodeToString(clean.toByteArray(Charsets.UTF_8), Base64.NO_WRAP)
        return "=?UTF-8?B?$encoded?="
    }
}
