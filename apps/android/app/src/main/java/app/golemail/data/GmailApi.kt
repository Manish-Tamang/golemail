package app.golemail.data

import android.text.Html
import android.util.Base64
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import java.net.URLEncoder
import java.nio.charset.Charset

class GmailApi(private val auth: GmailAuth) {

    private suspend fun call(method: String, path: String, body: String? = null): String {
        val token = auth.token()
        return try {
            httpRequest("$BASE$path", method, token, body)
        } catch (e: HttpException) {
            if (e.code != 401) throw e
            auth.invalidate(token)
            httpRequest("$BASE$path", method, auth.token(), body)
        }
    }

    suspend fun profileAddress(): String =
        AppJson.decodeFromString<GProfile>(call("GET", "/profile")).emailAddress

    suspend fun listThreads(
        labelId: String?,
        query: String?,
        pageToken: String?,
        includeSpamTrash: Boolean = false,
    ): Pair<List<ThreadSummary>, String?> {
        val params = buildList {
            add("maxResults=25")
            if (includeSpamTrash) add("includeSpamTrash=true")
            labelId?.let { add("labelIds=${enc(it)}") }
            query?.let { add("q=${enc(it)}") }
            pageToken?.let { add("pageToken=${enc(it)}") }
        }.joinToString("&")
        val list = AppJson.decodeFromString<GThreadList>(call("GET", "/threads?$params"))
        val limit = Semaphore(6)
        val summaries = coroutineScope {
            list.threads.map { ref -> async { limit.withPermit { summary(ref.id) } } }.awaitAll()
        }
        return summaries to list.nextPageToken
    }

    private suspend fun summary(id: String): ThreadSummary {
        val headers = listOf("From", "Subject", "Date").joinToString("") { "&metadataHeaders=$it" }
        val thread = AppJson.decodeFromString<GThread>(call("GET", "/threads/$id?format=metadata$headers"))
        val first = thread.messages.firstOrNull()
        val last = thread.messages.lastOrNull()
        return ThreadSummary(
            id = thread.id,
            from = last?.header("From")?.let(Addresses::name).orEmpty(),
            subject = first?.header("Subject").orEmpty().ifBlank { "(no subject)" },
            snippet = decodeEntities(last?.snippet.orEmpty()),
            date = last?.internalDate?.toLongOrNull() ?: 0L,
            unread = thread.messages.any { "UNREAD" in it.labelIds },
            count = thread.messages.size,
            starred = thread.messages.any { "STARRED" in it.labelIds },
            labelIds = thread.messages.flatMap { it.labelIds }.toSet(),
        )
    }

    suspend fun thread(id: String): List<Mail> {
        val thread = AppJson.decodeFromString<GThread>(call("GET", "/threads/$id?format=full"))
        return thread.messages.map(::toMail)
    }

    suspend fun modifyThread(id: String, add: List<String> = emptyList(), remove: List<String> = emptyList()) {
        call("POST", "/threads/$id/modify", AppJson.encodeToString(GModify(add, remove)))
    }

    suspend fun trashThread(id: String) {
        call("POST", "/threads/$id/trash", "")
    }

    suspend fun untrashThread(id: String) {
        call("POST", "/threads/$id/untrash", "")
    }

    suspend fun labels(): List<GLabel> =
        AppJson.decodeFromString<GLabelList>(call("GET", "/labels")).labels

    suspend fun labelCounts(ids: List<String>): Map<String, GLabel> {
        val limit = Semaphore(6)
        return coroutineScope {
            ids.map { id ->
                async { limit.withPermit { runCatching { AppJson.decodeFromString<GLabel>(call("GET", "/labels/${enc(id)}")) }.getOrNull() } }
            }.awaitAll().filterNotNull().associateBy { it.id }
        }
    }

    suspend fun insertSent(raw: ByteArray, threadId: String?) {
        val encoded = Base64.encodeToString(raw, Base64.URL_SAFE or Base64.NO_WRAP)
        val body = AppJson.encodeToString(GInsert(encoded, threadId, listOf("SENT")))
        call("POST", "/messages?internalDateSource=dateHeader", body)
    }

    private fun toMail(message: GMessage): Mail {
        val payload = message.payload
        val parts = flatten(payload)
        val html = parts.firstOrNull { it.mimeType.equals("text/html", true) && it.filename.isEmpty() && it.body.data != null }
        val text = parts.firstOrNull { it.mimeType.equals("text/plain", true) && it.filename.isEmpty() && it.body.data != null }
        return Mail(
            id = message.id,
            threadId = message.threadId,
            from = message.header("From").orEmpty(),
            to = Addresses.split(message.header("To")),
            cc = Addresses.split(message.header("Cc")),
            replyTo = message.header("Reply-To")?.takeIf { it.isNotBlank() },
            subject = message.header("Subject").orEmpty(),
            date = message.internalDate.toLongOrNull() ?: 0L,
            messageId = message.header("Message-ID") ?: message.header("Message-Id"),
            references = message.header("References"),
            snippet = decodeEntities(message.snippet),
            html = html?.let(::decodeBody),
            text = text?.let(::decodeBody),
            attachments = parts.filter { it.filename.isNotEmpty() }.map { it.filename },
            unread = "UNREAD" in message.labelIds,
            labelIds = message.labelIds,
        )
    }

    private fun flatten(part: GPart?): List<GPart> =
        if (part == null) emptyList() else listOf(part) + part.parts.flatMap(::flatten)

    private fun decodeBody(part: GPart): String {
        val bytes = Base64.decode(part.body.data, Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING)
        val contentType = part.headers.firstOrNull { it.name.equals("Content-Type", true) }?.value.orEmpty()
        val charsetName = Regex("charset=\"?([^\";\\s]+)", RegexOption.IGNORE_CASE).find(contentType)?.groupValues?.get(1)
        val charset = charsetName?.let { runCatching { Charset.forName(it) }.getOrNull() } ?: Charsets.UTF_8
        return String(bytes, charset)
    }

    private fun GMessage.header(name: String): String? =
        payload?.headers?.firstOrNull { it.name.equals(name, ignoreCase = true) }?.value

    private fun enc(value: String) = URLEncoder.encode(value, "UTF-8")

    companion object {
        private const val BASE = "https://gmail.googleapis.com/gmail/v1/users/me"

        fun decodeEntities(value: String): String =
            Html.fromHtml(value, Html.FROM_HTML_MODE_LEGACY).toString()
    }
}
