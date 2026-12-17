package app.golemail.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.golemail.Folder
import app.golemail.MailViewModel
import app.golemail.R
import app.golemail.Screen
import app.golemail.data.ThreadSummary

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun InboxScreen(viewModel: MailViewModel, snackbar: @Composable () -> Unit) {
    Scaffold(
        topBar = {
            Column {
                TopAppBar(
                    title = {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Image(painterResource(R.drawable.ic_logo), contentDescription = null, modifier = Modifier.size(28.dp))
                            Spacer(Modifier.width(10.dp))
                            Text("Golemail")
                        }
                    },
                    actions = {
                        IconButton(onClick = { viewModel.navigate(Screen.Setup) }) {
                            Icon(Icons.Filled.Settings, contentDescription = "Settings")
                        }
                    },
                )
                Row(
                    modifier = Modifier.padding(horizontal = 16.dp).padding(bottom = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    FolderChip(viewModel, Folder.Inbox, "Inbox")
                    FolderChip(viewModel, Folder.Domain, "@${viewModel.settings.domain}")
                    FolderChip(viewModel, Folder.Sent, "Sent")
                }
                HorizontalDivider(color = Hairline)
            }
        },
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = viewModel::compose,
                containerColor = Brand,
                contentColor = Color.White,
                icon = { Icon(Icons.Filled.Edit, contentDescription = null) },
                text = { Text("Compose") },
            )
        },
        snackbarHost = snackbar,
    ) { padding ->
        PullToRefreshBox(
            isRefreshing = viewModel.refreshing,
            onRefresh = viewModel::refresh,
            modifier = Modifier.fillMaxSize().padding(padding),
        ) {
            if (viewModel.threads.isEmpty() && !viewModel.refreshing) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text("Nothing here", color = Muted)
                }
            }
            LazyColumn(Modifier.fillMaxSize()) {
                items(viewModel.threads, key = { it.id }) { thread ->
                    ThreadRow(thread) { viewModel.openThread(thread.id) }
                    HorizontalDivider(color = Hairline, modifier = Modifier.padding(start = 68.dp))
                }
                if (viewModel.hasMore) {
                    item {
                        LaunchedEffect(viewModel.threads.size) { viewModel.loadMore() }
                        Box(Modifier.fillMaxWidth().padding(20.dp), contentAlignment = Alignment.Center) {
                            CircularProgressIndicator(Modifier.size(22.dp), strokeWidth = 2.dp)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun FolderChip(viewModel: MailViewModel, folder: Folder, label: String) {
    FilterChip(
        selected = viewModel.folder == folder,
        onClick = { viewModel.selectFolder(folder) },
        label = { Text(label) },
    )
}

@Composable
private fun ThreadRow(thread: ThreadSummary, onClick: () -> Unit) {
    val weight = if (thread.unread) FontWeight.SemiBold else FontWeight.Normal
    Row(
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.Top,
    ) {
        Avatar(thread.from)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = thread.from.ifBlank { "(unknown)" },
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = weight,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
                if (thread.count > 1) {
                    Text("  ${thread.count}", style = MaterialTheme.typography.bodyMedium, color = Muted)
                }
                Spacer(Modifier.weight(1f))
                Text(
                    shortDate(thread.date),
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (thread.unread) Brand else Muted,
                    fontWeight = weight,
                )
            }
            Text(
                thread.subject,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = weight,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                thread.snippet,
                style = MaterialTheme.typography.bodyMedium,
                color = Muted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
fun Avatar(name: String) {
    val initial = name.trim().firstOrNull { it.isLetterOrDigit() }?.uppercaseChar()?.toString() ?: "?"
    Box(
        modifier = Modifier.size(40.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primaryContainer),
        contentAlignment = Alignment.Center,
    ) {
        Text(initial, color = MaterialTheme.colorScheme.onPrimaryContainer, fontWeight = FontWeight.SemiBold)
    }
}
