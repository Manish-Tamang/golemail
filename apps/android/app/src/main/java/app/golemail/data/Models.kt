package app.golemail.data

import kotlinx.serialization.Serializable

@Serializable
data class GThreadList(val threads: List<GThreadRef> = emptyList(), val nextPageToken: String? = null)

@Serializable
data class GThreadRef(val id: String, val snippet: String = "")

@Serializable
data class GThread(val id: String, val messages: List<GMessage> = emptyList())

@Serializable
data class GMessage(
    val id: String,
    val threadId: String = "",
    val labelIds: List<String> = emptyList(),
    val snippet: String = "",
    val internalDate: String = "0",
    val payload: GPart? = null,
)

@Serializable
data class GPart(
    val partId: String = "",
    val mimeType: String = "",
    val filename: String = "",
    val headers: List<GHeader> = emptyList(),
    val body: GBody = GBody(),
    val parts: List<GPart> = emptyList(),
)

@Serializable
data class GHeader(val name: String, val value: String)

@Serializable
data class GBody(val size: Int = 0, val data: String? = null, val attachmentId: String? = null)

@Serializable
data class GProfile(val emailAddress: String)

@Serializable
data class GLabelList(val labels: List<GLabel> = emptyList())

@Serializable
data class GLabel(
    val id: String,
    val name: String = "",
    val type: String = "",
    val labelListVisibility: String? = null,
    val threadsTotal: Int = 0,
    val threadsUnread: Int = 0,
)

@Serializable
data class GInsert(val raw: String, val threadId: String? = null, val labelIds: List<String> = emptyList())

@Serializable
data class GModify(val addLabelIds: List<String> = emptyList(), val removeLabelIds: List<String> = emptyList())

@Serializable
data class ServerConfig(val from: List<String> = emptyList(), val name: String = "")

@Serializable
data class SendRequest(
    val from: String,
    val to: List<String>,
    val cc: List<String> = emptyList(),
    val subject: String,
    val text: String,
    val html: String? = null,
    val inReplyTo: String? = null,
    val references: String? = null,
)

@Serializable
data class SendResponse(val id: String? = null, val error: String? = null)

data class ThreadSummary(
    val id: String,
    val from: String,
    val subject: String,
    val snippet: String,
    val date: Long,
    val unread: Boolean,
    val count: Int,
    val starred: Boolean,
    val labelIds: Set<String>,
)

data class Mail(
    val id: String,
    val threadId: String,
    val from: String,
    val to: List<String>,
    val cc: List<String>,
    val replyTo: String?,
    val subject: String,
    val date: Long,
    val messageId: String?,
    val references: String?,
    val snippet: String,
    val html: String?,
    val text: String?,
    val attachments: List<String>,
    val unread: Boolean,
    val labelIds: List<String>,
)

data class Draft(
    val from: String,
    val to: String = "",
    val cc: String = "",
    val subject: String = "",
    val body: String = "",
    val threadId: String? = null,
    val inReplyTo: String? = null,
    val references: String? = null,
    val quoteHeader: String? = null,
    val quoteText: String? = null,
    val quoteHtml: String? = null,
    val forward: Boolean = false,
)
