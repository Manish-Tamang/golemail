package app.golemail

import android.app.Activity
import android.app.Application
import android.app.PendingIntent
import android.content.Intent
import android.text.Html
import android.text.TextUtils
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import app.golemail.data.Addresses
import app.golemail.data.ConsentRequired
import app.golemail.data.Draft
import app.golemail.data.GmailApi
import app.golemail.data.GmailAuth
import app.golemail.data.HttpException
import app.golemail.data.Mail
import app.golemail.data.Mime
import app.golemail.data.SendApi
import app.golemail.data.SendRequest
import app.golemail.data.Settings
import app.golemail.data.ThreadSummary
import app.golemail.data.ServerException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.launch
import java.text.DateFormat
import java.util.Date

sealed interface Screen {
    data object Setup : Screen
    data object Inbox : Screen
    data class Thread(val id: String) : Screen
    data class Compose(val draft: Draft) : Screen
}

enum class Folder { Inbox, Domain, Sent }

class MailViewModel(app: Application) : AndroidViewModel(app) {
    val settings = Settings(app)
    private val auth = GmailAuth(app)
    private val gmail = GmailApi(auth)
    private val sender = SendApi(settings)

    private val stack = mutableStateListOf<Screen>(if (settings.isConfigured) Screen.Inbox else Screen.Setup)
    val screen: Screen get() = stack.last()
    val canGoBack: Boolean get() = stack.size > 1

    var folder by mutableStateOf(Folder.Inbox)
        private set
    var threads by mutableStateOf<List<ThreadSummary>>(emptyList())
        private set
    var refreshing by mutableStateOf(false)
        private set
    var loadingMore by mutableStateOf(false)
        private set
    var hasMore by mutableStateOf(false)
        private set
    var openMails by mutableStateOf<List<Mail>?>(null)
        private set
    var threadLoading by mutableStateOf(false)
        private set
    var sending by mutableStateOf(false)
        private set
    var setupBusy by mutableStateOf(false)
        private set

    private var nextPage: String? = null
    private var listJob: Job? = null
    private var retry: (() -> Unit)? = null

    private val consentChannel = Channel<PendingIntent>(Channel.BUFFERED)
    val consentRequests = consentChannel.receiveAsFlow()
    private val noticeChannel = Channel<String>(Channel.BUFFERED)
    val notices = noticeChannel.receiveAsFlow()

    init {
        if (settings.isConfigured) refresh()
    }

    fun navigate(target: Screen) {
        stack.add(target)
    }

    fun back(): Boolean {
        if (stack.size <= 1) return false
        stack.removeAt(stack.lastIndex)
        return true
    }

    private fun resetTo(target: Screen) {
        stack.clear()
        stack.add(target)
    }

    private fun notify(message: String) {
        noticeChannel.trySend(message)
    }

    private suspend fun guarded(block: suspend () -> Unit) {
        try {
            block()
        } catch (e: CancellationException) {
            throw e
        } catch (e: ConsentRequired) {
            retry = { viewModelScope.launch { guarded(block) } }
            consentChannel.send(e.intent)
        } catch (e: Exception) {
            notify(describe(e))
        }
    }

    private fun describe(e: Exception): String = when {
        e is ServerException && e.code == 401 -> "Access key was rejected"
        e is ServerException -> e.message ?: "Server error"
        e is HttpException && e.code == 401 -> "Google sign-in expired, try again"
        e is HttpException && e.code == 403 -> "Google refused the request. Is the Gmail API enabled for this project?"
        e is HttpException && e.code == 429 -> "Gmail rate limit hit, try again in a moment"
        e is java.io.IOException -> "No connection"
        else -> e.message ?: "Something went wrong"
    }

    fun onConsentResult(resultCode: Int, data: Intent?) {
        val pending = retry
        retry = null
        if (resultCode != Activity.RESULT_OK) {
            notify("Gmail access was not granted")
            return
        }
        runCatching { auth.acceptConsent(data) }
            .onSuccess { pending?.invoke() }
            .onFailure { notify(it.message ?: "Could not finish Google sign-in") }
    }

    fun connect(serverUrl: String, accessKey: String) {
        viewModelScope.launch {
            setupBusy = true
            guarded {
                val url = serverUrl.trim().trimEnd('/')
                val key = accessKey.trim()
                val config = sender.config(url, key)
                if (config.from.isEmpty()) error("The server has no FROM_ADDRESSES set")
                settings.serverUrl = url
                settings.accessKey = key
                settings.fromAddresses = config.from
                settings.displayName = config.name
                connectGmail()
            }
            setupBusy = false
        }
    }

    private suspend fun connectGmail() {
        settings.gmailAddress = gmail.profileAddress()
        resetTo(Screen.Inbox)
        refresh()
    }

    fun selectFolder(target: Folder) {
        if (folder == target) return
        folder = target
        threads = emptyList()
        refresh()
    }

    private fun folderQuery(): Pair<String?, String?> {
        val domain = settings.domain
        return when (folder) {
            Folder.Inbox -> "INBOX" to null
            Folder.Domain -> "INBOX" to "{to:$domain cc:$domain deliveredto:$domain}"
            Folder.Sent -> "SENT" to null
        }
    }

    fun refresh() {
        listJob?.cancel()
        listJob = viewModelScope.launch {
            refreshing = true
            try {
                guarded {
                    val (label, query) = folderQuery()
                    val (page, token) = gmail.listThreads(label, query, null)
                    threads = page
                    nextPage = token
                    hasMore = token != null
                }
            } finally {
                refreshing = false
            }
        }
    }

    fun loadMore() {
        val token = nextPage ?: return
        if (loadingMore || listJob?.isActive == true) return
        listJob = viewModelScope.launch {
            loadingMore = true
            try {
                guarded {
                    val (label, query) = folderQuery()
                    val (page, next) = gmail.listThreads(label, query, token)
                    val known = threads.map { it.id }.toSet()
                    threads = threads + page.filter { it.id !in known }
                    nextPage = next
                    hasMore = next != null
                }
            } finally {
                loadingMore = false
            }
        }
    }

    fun openThread(id: String) {
        openMails = null
        navigate(Screen.Thread(id))
        loadThread(id)
    }

    private fun loadThread(id: String) {
        viewModelScope.launch {
            threadLoading = true
            guarded {
                val mails = gmail.thread(id)
                openMails = mails
                if (mails.any { it.unread }) {
                    threads = threads.map { if (it.id == id) it.copy(unread = false) else it }
                    runCatching { gmail.modifyThread(id, remove = listOf("UNREAD")) }
                }
            }
            threadLoading = false
        }
    }

    fun archive(id: String) {
        viewModelScope.launch {
            guarded {
                gmail.modifyThread(id, remove = listOf("INBOX"))
                threads = threads.filterNot { it.id == id }
                if (screen == Screen.Thread(id)) back()
                notify("Archived")
            }
        }
    }

    fun markUnread(id: String) {
        viewModelScope.launch {
            guarded {
                gmail.modifyThread(id, add = listOf("UNREAD"))
                threads = threads.map { if (it.id == id) it.copy(unread = true) else it }
                if (screen == Screen.Thread(id)) back()
            }
        }
    }

    fun compose() {
        navigate(Screen.Compose(Draft(from = settings.fromAddresses.firstOrNull().orEmpty())))
    }

    fun reply(mails: List<Mail>, all: Boolean) {
        val own = settings.ownAddresses
        val target = mails.lastOrNull { Addresses.email(it.from) !in own } ?: mails.lastOrNull() ?: return
        val fromMine = Addresses.email(target.from) in own

        val primary = if (fromMine) target.to else listOf(target.replyTo ?: target.from)
        val extra = if (all && !fromMine) target.to else emptyList()
        val to = (primary + extra)
            .filter { Addresses.email(it) !in own }
            .distinctBy(Addresses::email)
        val toEmails = to.map(Addresses::email).toSet()
        val cc = if (all) {
            target.cc.filter { Addresses.email(it) !in own && Addresses.email(it) !in toEmails }.distinctBy(Addresses::email)
        } else emptyList()

        val recipients = (target.to + target.cc).map(Addresses::email)
        val from = settings.fromAddresses.firstOrNull { it.lowercase() in recipients }
            ?: settings.fromAddresses.firstOrNull().orEmpty()

        val subject = target.subject.trim().let { if (it.startsWith("re:", ignoreCase = true)) it else "Re: $it" }
        val references = listOfNotNull(target.references, target.messageId)
            .joinToString(" ").trim().ifBlank { null }
        val quoteText = target.text
            ?: target.html?.let { Html.fromHtml(it, Html.FROM_HTML_MODE_LEGACY).toString() }
            ?: target.snippet
        val quoteHtml = target.html ?: htmlFromText(quoteText)
        val sentAt = DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT).format(Date(target.date))

        navigate(
            Screen.Compose(
                Draft(
                    from = from,
                    to = to.joinToString(", "),
                    cc = cc.joinToString(", "),
                    subject = subject,
                    threadId = target.threadId,
                    inReplyTo = target.messageId,
                    references = references,
                    quoteHeader = "On $sentAt, ${target.from} wrote:",
                    quoteText = quoteText,
                    quoteHtml = quoteHtml,
                ),
            ),
        )
    }

    fun send(draft: Draft, includeQuote: Boolean) {
        val to = Addresses.parseInput(draft.to)
        val cc = Addresses.parseInput(draft.cc)
        if (to.isEmpty()) {
            notify("Add at least one recipient")
            return
        }
        if (draft.body.isBlank()) {
            notify("Write something first")
            return
        }
        val quote = includeQuote && draft.quoteHeader != null
        val text = buildString {
            append(draft.body.trimEnd())
            if (quote) {
                append("\n\n").append(draft.quoteHeader).append('\n')
                draft.quoteText.orEmpty().trimEnd().lines().forEach { append("> ").append(it).append('\n') }
            }
        }
        val html = buildString {
            append("<div>").append(htmlFromText(draft.body.trimEnd())).append("</div>")
            if (quote) {
                append("<br><div>").append(TextUtils.htmlEncode(draft.quoteHeader.orEmpty())).append("</div>")
                append("<blockquote style=\"margin:0 0 0 .8ex;border-left:1px solid #ccc;padding-left:1ex\">")
                append(draft.quoteHtml.orEmpty())
                append("</blockquote>")
            }
        }
        val request = SendRequest(
            from = draft.from,
            to = to,
            cc = cc,
            subject = draft.subject.trim(),
            text = text,
            html = html,
            inReplyTo = draft.inReplyTo,
            references = draft.references,
        )
        viewModelScope.launch {
            sending = true
            try {
                sender.send(request)
                val fromHeader = settings.displayName.takeIf { it.isNotBlank() }?.let { "$it <${draft.from}>" } ?: draft.from
                val saved = runCatching { gmail.insertSent(Mime.build(fromHeader, request), draft.threadId) }.isSuccess
                notify(if (saved) "Sent" else "Sent, but the copy wasn't saved to Gmail")
                back()
                val threadId = draft.threadId
                if (threadId != null && screen == Screen.Thread(threadId)) loadThread(threadId)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                notify("Not sent: ${describe(e)}")
            } finally {
                sending = false
            }
        }
    }

    private fun htmlFromText(value: String): String =
        TextUtils.htmlEncode(value).replace("\n", "<br>")
}
