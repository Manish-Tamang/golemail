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
import app.golemail.data.GLabel
import app.golemail.data.GmailApi
import app.golemail.data.GmailAuth
import app.golemail.data.HttpException
import app.golemail.data.Mail
import app.golemail.data.Mime
import app.golemail.data.SendApi
import app.golemail.data.SendRequest
import app.golemail.data.ServerException
import app.golemail.data.Settings
import app.golemail.data.ThreadSummary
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

enum class MailboxGroup { Inboxes, System, Labels, Search }

data class Mailbox(
    val key: String,
    val title: String,
    val group: MailboxGroup,
    val labelId: String? = null,
    val query: String? = null,
    val includeSpamTrash: Boolean = false,
    val countLabel: String? = null,
    val countTotal: Boolean = false,
) {
    val isInboxView: Boolean get() = labelId == "INBOX"
}

data class Notice(val message: String, val undo: (() -> Unit)? = null)

class MailViewModel(app: Application) : AndroidViewModel(app) {
    val settings = Settings(app)
    private val auth = GmailAuth(app)
    private val gmail = GmailApi(auth)
    private val sender = SendApi(settings)

    private val stack = mutableStateListOf<Screen>(if (settings.isConfigured) Screen.Inbox else Screen.Setup)
    val screen: Screen get() = stack.last()
    val canGoBack: Boolean get() = stack.size > 1

    var mailboxes by mutableStateOf(systemMailboxes())
        private set
    var mailbox by mutableStateOf(mailboxes.first())
        private set
    private var lastMailbox = mailbox
    var counts by mutableStateOf<Map<String, GLabel>>(emptyMap())
        private set
    var labelNames by mutableStateOf<Map<String, String>>(emptyMap())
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
    private val noticeChannel = Channel<Notice>(Channel.BUFFERED)
    val notices = noticeChannel.receiveAsFlow()

    init {
        if (settings.isConfigured) {
            refresh()
            loadLabels()
        }
    }

    private fun systemMailboxes(): List<Mailbox> {
        val domain = settings.domain
        return buildList {
            add(Mailbox("primary", "Primary", MailboxGroup.Inboxes, "INBOX", "category:primary", countLabel = "CATEGORY_PERSONAL"))
            add(Mailbox("promotions", "Promotions", MailboxGroup.Inboxes, "INBOX", "category:promotions", countLabel = "CATEGORY_PROMOTIONS"))
            add(Mailbox("social", "Social", MailboxGroup.Inboxes, "INBOX", "category:social", countLabel = "CATEGORY_SOCIAL"))
            add(Mailbox("updates", "Updates", MailboxGroup.Inboxes, "INBOX", "category:updates", countLabel = "CATEGORY_UPDATES"))
            add(Mailbox("forums", "Forums", MailboxGroup.Inboxes, "INBOX", "category:forums", countLabel = "CATEGORY_FORUMS"))
            add(Mailbox("inbox", "All inbox", MailboxGroup.Inboxes, "INBOX", countLabel = "INBOX"))
            if (domain.isNotBlank()) {
                add(Mailbox("domain", "@$domain", MailboxGroup.Inboxes, "INBOX", "{to:$domain cc:$domain deliveredto:$domain}"))
            }
            add(Mailbox("starred", "Starred", MailboxGroup.System, "STARRED"))
            add(Mailbox("snoozed", "Snoozed", MailboxGroup.System, query = "in:snoozed"))
            add(Mailbox("important", "Important", MailboxGroup.System, "IMPORTANT"))
            add(Mailbox("sent", "Sent", MailboxGroup.System, "SENT"))
            add(Mailbox("scheduled", "Scheduled", MailboxGroup.System, query = "in:scheduled"))
            add(Mailbox("drafts", "Drafts", MailboxGroup.System, "DRAFT", countLabel = "DRAFT", countTotal = true))
            add(Mailbox("all", "All mail", MailboxGroup.System))
            add(Mailbox("spam", "Spam", MailboxGroup.System, "SPAM", includeSpamTrash = true, countLabel = "SPAM"))
            add(Mailbox("trash", "Bin", MailboxGroup.System, "TRASH", includeSpamTrash = true))
        }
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

    private fun notify(message: String, undo: (() -> Unit)? = null) {
        noticeChannel.trySend(Notice(message, undo))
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
        mailboxes = systemMailboxes()
        mailbox = mailboxes.first()
        resetTo(Screen.Inbox)
        refresh()
        loadLabels()
    }

    fun loadLabels() {
        viewModelScope.launch {
            runCatching {
                val labels = gmail.labels()
                val user = labels
                    .filter { it.type == "user" && it.labelListVisibility != "labelHide" }
                    .sortedBy { it.name.lowercase() }
                labelNames = labels.associate { it.id to it.name }
                val labelBoxes = user.map {
                    Mailbox("label:${it.id}", it.name, MailboxGroup.Labels, it.id, includeSpamTrash = false, countLabel = it.id)
                }
                mailboxes = systemMailboxes() + labelBoxes
                val ids = mailboxes.mapNotNull { it.countLabel }.distinct()
                counts = gmail.labelCounts(ids)
            }
        }
    }

    fun countFor(box: Mailbox): Int {
        val label = counts[box.countLabel ?: return 0] ?: return 0
        return if (box.countTotal) label.threadsTotal else label.threadsUnread
    }

    fun selectMailbox(target: Mailbox) {
        if (mailbox == target) return
        if (target.group != MailboxGroup.Search) lastMailbox = target
        mailbox = target
        threads = emptyList()
        hasMore = false
        refresh()
    }

    fun search(text: String) {
        val query = text.trim()
        if (query.isEmpty()) return
        selectMailbox(Mailbox("search:$query", query, MailboxGroup.Search, query = query))
    }

    fun clearSearch() {
        if (mailbox.group == MailboxGroup.Search) selectMailbox(lastMailbox)
    }

    fun refresh() {
        listJob?.cancel()
        val box = mailbox
        listJob = viewModelScope.launch {
            refreshing = true
            try {
                guarded {
                    val (page, token) = gmail.listThreads(box.labelId, box.query, null, box.includeSpamTrash)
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
        val box = mailbox
        listJob = viewModelScope.launch {
            loadingMore = true
            try {
                guarded {
                    val (page, next) = gmail.listThreads(box.labelId, box.query, token, box.includeSpamTrash)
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
                    patchThread(id, remove = setOf("UNREAD"))
                    runCatching { gmail.modifyThread(id, remove = listOf("UNREAD")) }
                }
            }
            threadLoading = false
        }
    }

    private fun patchThread(id: String, add: Set<String> = emptySet(), remove: Set<String> = emptySet()) {
        threads = threads.map {
            if (it.id != id) return@map it
            val labels = it.labelIds - remove + add
            it.copy(labelIds = labels, unread = "UNREAD" in labels, starred = "STARRED" in labels)
        }
        openMails = openMails?.map { mail ->
            if (mail.threadId != id) mail else {
                val labels = (mail.labelIds - remove + add).distinct()
                mail.copy(labelIds = labels, unread = "UNREAD" in labels)
            }
        }
    }

    private fun belongsHere(labels: Set<String>): Boolean {
        val box = mailbox
        if ("TRASH" in labels && box.key != "trash") return false
        if ("SPAM" in labels && box.key != "spam") return false
        val required = box.labelId ?: return true
        return required in labels
    }

    private fun applyLabels(
        id: String,
        add: Set<String>,
        remove: Set<String>,
        message: String? = null,
        leaveThread: Boolean = false,
        undoable: Boolean = true,
    ) {
        val before = threads
        val beforeIndex = before.indexOfFirst { it.id == id }
        patchThread(id, add, remove)
        val after = threads.firstOrNull { it.id == id }
        if (after != null && !belongsHere(after.labelIds)) threads = threads.filterNot { it.id == id }
        if (leaveThread && screen == Screen.Thread(id)) back()
        viewModelScope.launch {
            guarded {
                gmail.modifyThread(id, add.toList(), remove.toList())
                if (message != null) {
                    notify(message, if (undoable) ({ restore(id, before, beforeIndex, add, remove) }) else null)
                }
            }
        }
    }

    private fun restore(id: String, before: List<ThreadSummary>, index: Int, added: Set<String>, removed: Set<String>) {
        val original = before.getOrNull(index)
        if (original != null && threads.none { it.id == id }) {
            threads = threads.toMutableList().apply { add(index.coerceAtMost(size), original) }
        } else {
            patchThread(id, removed, added)
        }
        viewModelScope.launch {
            guarded { gmail.modifyThread(id, removed.toList(), added.toList()) }
        }
    }

    fun archive(id: String) =
        applyLabels(id, emptySet(), setOf("INBOX"), "Archived", leaveThread = true)

    fun moveToInbox(id: String) =
        applyLabels(id, setOf("INBOX"), setOf("SPAM", "TRASH"), "Moved to Inbox", leaveThread = true)

    fun reportSpam(id: String) =
        applyLabels(id, setOf("SPAM"), setOf("INBOX"), "Reported as spam", leaveThread = true)

    fun notSpam(id: String) =
        applyLabels(id, setOf("INBOX"), setOf("SPAM"), "Moved to Inbox", leaveThread = true)

    fun markUnread(id: String) =
        applyLabels(id, setOf("UNREAD"), emptySet(), leaveThread = true, undoable = false)

    fun markRead(id: String) =
        applyLabels(id, emptySet(), setOf("UNREAD"), undoable = false)

    fun toggleStar(id: String) {
        val starred = threads.firstOrNull { it.id == id }?.starred
            ?: openMails?.any { it.threadId == id && "STARRED" in it.labelIds }
            ?: false
        if (starred) applyLabels(id, emptySet(), setOf("STARRED"), undoable = false)
        else applyLabels(id, setOf("STARRED"), emptySet(), undoable = false)
    }

    fun trash(id: String) {
        val before = threads
        val index = before.indexOfFirst { it.id == id }
        patchThread(id, add = setOf("TRASH"))
        if (mailbox.key != "trash") threads = threads.filterNot { it.id == id }
        if (screen == Screen.Thread(id)) back()
        viewModelScope.launch {
            guarded {
                gmail.trashThread(id)
                notify("Moved to Bin") {
                    val original = before.getOrNull(index)
                    if (original != null && threads.none { it.id == id }) {
                        threads = threads.toMutableList().apply { add(index.coerceAtMost(size), original) }
                    }
                    viewModelScope.launch { guarded { gmail.untrashThread(id) } }
                }
            }
        }
    }

    fun untrash(id: String) {
        threads = threads.filterNot { it.id == id }
        if (screen == Screen.Thread(id)) back()
        viewModelScope.launch {
            guarded {
                gmail.untrashThread(id)
                notify("Restored")
            }
        }
    }

    fun swipe(id: String) {
        when {
            mailbox.isInboxView -> archive(id)
            mailbox.key == "trash" -> untrash(id)
            mailbox.key == "spam" -> notSpam(id)
            else -> trash(id)
        }
    }

    fun compose() {
        navigate(Screen.Compose(Draft(from = settings.fromAddresses.firstOrNull().orEmpty())))
    }

    private fun defaultTarget(mails: List<Mail>): Mail? {
        val own = settings.ownAddresses
        return mails.lastOrNull { Addresses.email(it.from) !in own } ?: mails.lastOrNull()
    }

    fun reply(mails: List<Mail>, all: Boolean) {
        defaultTarget(mails)?.let { reply(it, all) }
    }

    fun reply(target: Mail, all: Boolean) {
        val own = settings.ownAddresses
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

        val subject = target.subject.trim().let { if (it.startsWith("re:", ignoreCase = true)) it else "Re: $it" }
        val references = listOfNotNull(target.references, target.messageId)
            .joinToString(" ").trim().ifBlank { null }
        val sentAt = DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT).format(Date(target.date))

        navigate(
            Screen.Compose(
                Draft(
                    from = fromFor(target),
                    to = to.joinToString(", "),
                    cc = cc.joinToString(", "),
                    subject = subject,
                    threadId = target.threadId,
                    inReplyTo = target.messageId,
                    references = references,
                    quoteHeader = "On $sentAt, ${target.from} wrote:",
                    quoteText = plainText(target),
                    quoteHtml = target.html ?: htmlFromText(plainText(target)),
                ),
            ),
        )
    }

    fun forward(target: Mail) {
        val sentAt = DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT).format(Date(target.date))
        val subject = target.subject.trim().let { if (it.startsWith("fwd:", ignoreCase = true)) it else "Fwd: $it" }
        val header = buildString {
            append("---------- Forwarded message ---------\n")
            append("From: ${target.from}\n")
            append("Date: $sentAt\n")
            append("Subject: ${target.subject}\n")
            append("To: ${target.to.joinToString(", ")}")
            if (target.cc.isNotEmpty()) append("\nCc: ${target.cc.joinToString(", ")}")
        }
        navigate(
            Screen.Compose(
                Draft(
                    from = fromFor(target),
                    subject = subject,
                    quoteHeader = header,
                    quoteText = plainText(target),
                    quoteHtml = target.html ?: htmlFromText(plainText(target)),
                    forward = true,
                ),
            ),
        )
    }

    private fun fromFor(target: Mail): String {
        val recipients = (target.to + target.cc).map(Addresses::email)
        return settings.fromAddresses.firstOrNull { it.lowercase() in recipients }
            ?: settings.fromAddresses.firstOrNull().orEmpty()
    }

    private fun plainText(mail: Mail): String =
        mail.text ?: mail.html?.let { Html.fromHtml(it, Html.FROM_HTML_MODE_LEGACY).toString() } ?: mail.snippet

    fun send(draft: Draft, includeQuote: Boolean) {
        val to = Addresses.parseInput(draft.to)
        val cc = Addresses.parseInput(draft.cc)
        if (to.isEmpty()) {
            notify("Add at least one recipient")
            return
        }
        if (draft.body.isBlank() && !draft.forward) {
            notify("Write something first")
            return
        }
        val quote = (includeQuote || draft.forward) && draft.quoteHeader != null
        val text = buildString {
            append(draft.body.trimEnd())
            if (quote) {
                append("\n\n").append(draft.quoteHeader).append('\n')
                if (draft.forward) append('\n').append(draft.quoteText.orEmpty().trimEnd())
                else draft.quoteText.orEmpty().trimEnd().lines().forEach { append("> ").append(it).append('\n') }
            }
        }
        val html = buildString {
            append("<div>").append(htmlFromText(draft.body.trimEnd())).append("</div>")
            if (quote) {
                append("<br><div>").append(htmlFromText(draft.quoteHeader.orEmpty())).append("</div>")
                if (draft.forward) {
                    append("<br>").append(draft.quoteHtml.orEmpty())
                } else {
                    append("<blockquote style=\"margin:0 0 0 .8ex;border-left:1px solid #ccc;padding-left:1ex\">")
                    append(draft.quoteHtml.orEmpty())
                    append("</blockquote>")
                }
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
