package app.golemail.ui

import android.content.Intent
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.CircularProgressIndicator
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
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import app.golemail.MailViewModel
import app.golemail.data.Addresses
import app.golemail.data.Mail

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ThreadScreen(viewModel: MailViewModel, threadId: String, snackbar: @Composable () -> Unit) {
    val mails = viewModel.openMails?.takeIf { it.firstOrNull()?.threadId == threadId }
    Scaffold(
        topBar = {
            TopAppBar(
                title = {},
                navigationIcon = {
                    IconButton(onClick = { viewModel.back() }) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    TextButton(onClick = { viewModel.markUnread(threadId) }) { Text("Unread") }
                    TextButton(onClick = { viewModel.archive(threadId) }) { Text("Archive") }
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
                Text(
                    mails.first().subject.ifBlank { "(no subject)" },
                    style = MaterialTheme.typography.titleLarge,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                )
            }
            itemsIndexed(mails, key = { _, mail -> mail.id }) { index, mail ->
                MessageCard(mail, initiallyExpanded = index == mails.lastIndex || mail.unread)
                HorizontalDivider(color = Hairline)
            }
            item {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(16.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    OutlinedButton(onClick = { viewModel.reply(mails, all = false) }, modifier = Modifier.weight(1f)) {
                        Text("Reply")
                    }
                    OutlinedButton(onClick = { viewModel.reply(mails, all = true) }, modifier = Modifier.weight(1f)) {
                        Text("Reply all")
                    }
                }
                Spacer(Modifier.height(24.dp))
            }
        }
    }
}

@Composable
private fun MessageCard(mail: Mail, initiallyExpanded: Boolean) {
    var expanded by rememberSaveable(mail.id) { mutableStateOf(initiallyExpanded) }
    var showImages by rememberSaveable(mail.id + ":images") { mutableStateOf(false) }
    Column(Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth().clickable { expanded = !expanded }.padding(16.dp),
            verticalAlignment = Alignment.Top,
        ) {
            Avatar(Addresses.name(mail.from))
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Row {
                    Text(
                        Addresses.name(mail.from),
                        style = MaterialTheme.typography.bodyLarge,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    Text(shortDate(mail.date), style = MaterialTheme.typography.bodyMedium, color = Muted)
                }
                if (expanded) {
                    Text(
                        "to " + (mail.to + mail.cc).joinToString(", ") { Addresses.email(it) },
                        style = MaterialTheme.typography.bodyMedium,
                        color = Muted,
                    )
                    Text(longDate(mail.date), style = MaterialTheme.typography.bodyMedium, color = Muted)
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
        }
        if (expanded) {
            Column(Modifier.padding(start = 16.dp, end = 16.dp, bottom = 16.dp)) {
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
                    Text(
                        "Attachments: " + mail.attachments.joinToString(", "),
                        style = MaterialTheme.typography.bodyMedium,
                        color = Muted,
                        modifier = Modifier.padding(top = 12.dp),
                    )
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
