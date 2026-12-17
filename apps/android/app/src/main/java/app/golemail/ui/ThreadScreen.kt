package app.golemail.ui

import android.content.Intent
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import app.golemail.MailViewModel
import app.golemail.data.Addresses
import app.golemail.data.Mail

private val Star = Color(0xFFF0AB00)

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun ThreadScreen(viewModel: MailViewModel, threadId: String, snackbar: @Composable () -> Unit) {
    val mails = viewModel.openMails?.takeIf { it.firstOrNull()?.threadId == threadId }
    val labels = mails?.flatMap { it.labelIds }?.toSet().orEmpty()
    val inTrash = "TRASH" in labels
    val inSpam = "SPAM" in labels
    val inInbox = "INBOX" in labels
    val starred = "STARRED" in labels
    var menu by remember { mutableStateOf(false) }

    Scaffold(
        containerColor = Color.White,
        topBar = {
            TopAppBar(
                title = {},
                colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.White),
                navigationIcon = {
                    IconButton(onClick = { viewModel.back() }) {
                        Icon(Symbols.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    if (mails != null) {
                        when {
                            inInbox -> ActionIcon(Symbols.Archive, "Archive") { viewModel.archive(threadId) }
                            !inTrash && !inSpam -> ActionIcon(Symbols.MoveToInbox, "Move to Inbox") { viewModel.moveToInbox(threadId) }
                        }
                        if (inTrash) {
                            ActionIcon(Symbols.MoveToInbox, "Restore") { viewModel.untrash(threadId) }
                        } else {
                            ActionIcon(Symbols.Delete, "Delete") { viewModel.trash(threadId) }
                        }
                        ActionIcon(Symbols.MarkUnread, "Mark unread") { viewModel.markUnread(threadId) }
                        Box {
                            ActionIcon(Symbols.MoreVert, "More") { menu = true }
                            DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                                DropdownMenuItem(
                                    text = { Text(if (starred) "Remove star" else "Add star") },
                                    leadingIcon = { Icon(if (starred) Symbols.StarFill else Symbols.Star, null) },
                                    onClick = { menu = false; viewModel.toggleStar(threadId) },
                                )
                                if (inSpam) {
                                    DropdownMenuItem(
                                        text = { Text("Not spam") },
                                        leadingIcon = { Icon(Symbols.MoveToInbox, null) },
                                        onClick = { menu = false; viewModel.notSpam(threadId) },
                                    )
                                } else if (!inTrash) {
                                    DropdownMenuItem(
                                        text = { Text("Report spam") },
                                        leadingIcon = { Icon(Symbols.Report, null) },
                                        onClick = { menu = false; viewModel.reportSpam(threadId) },
                                    )
                                }
                                mails.lastOrNull()?.let { last ->
                                    DropdownMenuItem(
                                        text = { Text("Forward") },
                                        leadingIcon = { Icon(Symbols.Forward, null) },
                                        onClick = { menu = false; viewModel.forward(last) },
                                    )
                                }
                            }
                        }
                    }
                },
            )
        },
        snackbarHost = snackbar,
    ) { padding ->
        if (mails == null) {
            Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) {
                if (viewModel.threadLoading) CircularProgressIndicator()
            }
            return@Scaffold
        }
        LazyColumn(Modifier.fillMaxSize().padding(padding)) {
            item {
                Row(
                    verticalAlignment = Alignment.Top,
                    modifier = Modifier.padding(start = 16.dp, end = 4.dp, top = 4.dp, bottom = 8.dp),
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(
                            mails.first().subject.ifBlank { "(no subject)" },
                            style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Normal),
                        )
                        val chips = buildList {
                            if (inInbox) add("Inbox")
                            if (inSpam) add("Spam")
                            if (inTrash) add("Bin")
                            labels.filter { it.startsWith("Label_") }.mapNotNullTo(this) { viewModel.labelNames[it] }
                        }
                        if (chips.isNotEmpty()) {
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                modifier = Modifier.padding(top = 8.dp),
                            ) {
                                chips.forEach { LabelChip(it) }
                            }
                        }
                    }
                    IconButton(onClick = { viewModel.toggleStar(threadId) }) {
                        Icon(
                            if (starred) Symbols.StarFill else Symbols.Star,
                            contentDescription = if (starred) "Unstar" else "Star",
                            tint = if (starred) Star else Muted,
                        )
                    }
                }
            }
            itemsIndexed(mails, key = { _, mail -> mail.id }) { index, mail ->
                MessageCard(
                    viewModel = viewModel,
                    mail = mail,
                    initiallyExpanded = index == mails.lastIndex || mail.unread,
                )
                HorizontalDivider(color = Hairline)
            }
            item {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 20.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    PillButton(Symbols.Reply, "Reply", Modifier.weight(1f)) { viewModel.reply(mails, all = false) }
                    PillButton(Symbols.ReplyAll, "Reply all", Modifier.weight(1f)) { viewModel.reply(mails, all = true) }
                    PillButton(Symbols.Forward, "Forward", Modifier.weight(1f)) { mails.lastOrNull()?.let(viewModel::forward) }
                }
                Spacer(Modifier.height(24.dp))
            }
        }
    }
}

@Composable
private fun ActionIcon(icon: ImageVector, label: String, onClick: () -> Unit) {
    IconButton(onClick = onClick) {
        Icon(icon, contentDescription = label)
    }
}

@Composable
private fun LabelChip(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.bodyMedium,
        color = Color(0xFF334155),
        modifier = Modifier
            .clip(RoundedCornerShape(6.dp))
            .background(Color(0xFFEEF2F7))
            .padding(horizontal = 8.dp, vertical = 2.dp),
    )
}

@Composable
private fun PillButton(icon: ImageVector, label: String, modifier: Modifier, onClick: () -> Unit) {
    OutlinedButton(
        onClick = onClick,
        shape = RoundedCornerShape(50),
        modifier = modifier.height(44.dp),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 8.dp),
    ) {
        Icon(icon, contentDescription = null, modifier = Modifier.size(18.dp), tint = Ink)
        Spacer(Modifier.width(6.dp))
        Text(label, color = Ink, maxLines = 1)
    }
}

@Composable
private fun MessageCard(viewModel: MailViewModel, mail: Mail, initiallyExpanded: Boolean) {
    var expanded by rememberSaveable(mail.id) { mutableStateOf(initiallyExpanded) }
    var showImages by rememberSaveable(mail.id + ":images") { mutableStateOf(false) }
    var menu by remember { mutableStateOf(false) }
    val own = viewModel.settings.ownAddresses
    val senderName = Addresses.name(mail.from)
    val recipients = (mail.to + mail.cc).joinToString(", ") {
        if (Addresses.email(it) in own) "me" else Addresses.name(it)
    }
    Column(Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth().clickable { expanded = !expanded }.padding(start = 16.dp, top = 12.dp, bottom = 12.dp, end = 4.dp),
            verticalAlignment = Alignment.Top,
        ) {
            SenderAvatar(senderName)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        senderName,
                        style = MaterialTheme.typography.bodyLarge,
                        fontWeight = if (mail.unread) FontWeight.Bold else FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    Text(
                        "  " + shortDate(mail.date),
                        style = MaterialTheme.typography.bodyMedium,
                        color = Muted,
                    )
                }
                if (expanded) {
                    Text(
                        "to $recipients",
                        style = MaterialTheme.typography.bodyMedium,
                        color = Muted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                } else {
                    Text(
                        mail.snippet,
                        style = MaterialTheme.typography.bodyMedium,
                        color = Muted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            if (expanded) {
                IconButton(onClick = { viewModel.reply(mail, all = false) }) {
                    Icon(Symbols.Reply, contentDescription = "Reply")
                }
                Box {
                    IconButton(onClick = { menu = true }) {
                        Icon(Symbols.MoreVert, contentDescription = "More")
                    }
                    DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                        DropdownMenuItem(
                            text = { Text("Reply all") },
                            leadingIcon = { Icon(Symbols.ReplyAll, null) },
                            onClick = { menu = false; viewModel.reply(mail, all = true) },
                        )
                        DropdownMenuItem(
                            text = { Text("Forward") },
                            leadingIcon = { Icon(Symbols.Forward, null) },
                            onClick = { menu = false; viewModel.forward(mail) },
                        )
                    }
                }
            }
        }
        if (expanded) {
            Column(Modifier.padding(start = 16.dp, end = 16.dp, bottom = 16.dp)) {
                Text(
                    longDate(mail.date),
                    style = MaterialTheme.typography.bodyMedium,
                    color = Muted,
                    modifier = Modifier.padding(bottom = 8.dp),
                )
                when {
                    mail.html != null -> {
                        if (!showImages) {
                            TextButton(onClick = { showImages = true }, modifier = Modifier.padding(bottom = 4.dp)) {
                                Text("Show images")
                            }
                        }
                        HtmlBody(mail.html, showImages)
                    }
                    else -> SelectionContainer {
                        Text(mail.text ?: mail.snippet, style = MaterialTheme.typography.bodyLarge)
                    }
                }
                if (mail.attachments.isNotEmpty()) {
                    Column(Modifier.padding(top = 12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        mail.attachments.forEach { name ->
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(Wash)
                                    .padding(horizontal = 10.dp, vertical = 8.dp),
                            ) {
                                Icon(Symbols.Attachment, contentDescription = null, tint = Muted, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(8.dp))
                                Text(name, style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun HtmlBody(html: String, loadImages: Boolean) {
    val document = remember(html) {
        """
        <!DOCTYPE html><html><head>
        <meta name="viewport" content="width=device-width, initial-scale=1">
        <style>
        body{margin:0;font-family:sans-serif;font-size:15px;line-height:1.5;color:#0f172a;overflow-wrap:anywhere}
        img{max-width:100%;height:auto}
        table{max-width:100%!important}
        pre{white-space:pre-wrap}
        a{color:#1d4ed8}
        </style></head><body>$html</body></html>
        """.trimIndent()
    }
    AndroidView(
        modifier = Modifier.fillMaxWidth(),
        factory = { context ->
            WebView(context).apply {
                settings.javaScriptEnabled = false
                settings.allowFileAccess = false
                settings.allowContentAccess = false
                settings.loadWithOverviewMode = true
                settings.useWideViewPort = false
                isVerticalScrollBarEnabled = false
                webViewClient = object : WebViewClient() {
                    override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
                        val uri = request.url
                        if (uri.scheme in listOf("http", "https", "mailto", "tel")) {
                            runCatching { view.context.startActivity(Intent(Intent.ACTION_VIEW, uri)) }
                        }
                        return true
                    }
                }
            }
        },
        update = { view ->
            val key = "$loadImages:${document.hashCode()}"
            if (view.tag != key) {
                view.tag = key
                view.settings.blockNetworkLoads = !loadImages
                view.loadDataWithBaseURL(null, document, "text/html", "utf-8", null)
            }
        },
    )
}
