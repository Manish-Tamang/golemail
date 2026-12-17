package app.golemail.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.rememberDrawerState
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.golemail.MailViewModel
import app.golemail.MailboxGroup
import app.golemail.Screen
import app.golemail.data.ThreadSummary
import kotlinx.coroutines.launch

private val SearchPill = Color(0xFFEEF2F7)
private val ArchiveGreen = Color(0xFF22A35D)
private val DeleteRed = Color(0xFFE83A4B)
private val RestoreBlue = Color(0xFF3A63E6)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun InboxScreen(viewModel: MailViewModel, snackbar: @Composable () -> Unit) {
    val drawerState = rememberDrawerState(DrawerValue.Closed)
    val scope = rememberCoroutineScope()
    val listState = rememberLazyListState()
    var searching by rememberSaveable { mutableStateOf(false) }
    var query by rememberSaveable { mutableStateOf("") }
    val inSearch = viewModel.mailbox.group == MailboxGroup.Search

    LaunchedEffect(drawerState.isOpen) {
        if (drawerState.isOpen) viewModel.loadLabels()
    }
    LaunchedEffect(viewModel.mailbox.key) {
        listState.scrollToItem(0)
    }
    BackHandler(enabled = drawerState.isOpen) { scope.launch { drawerState.close() } }
    BackHandler(enabled = !drawerState.isOpen && (searching || inSearch)) {
        searching = false
        query = ""
        viewModel.clearSearch()
    }

    val fabExpanded by remember { derivedStateOf { listState.firstVisibleItemIndex == 0 } }

    ModalNavigationDrawer(
        drawerState = drawerState,
        drawerContent = {
            MailDrawer(
                viewModel = viewModel,
                onSelect = { box ->
                    searching = false
                    query = ""
                    viewModel.selectMailbox(box)
                    scope.launch { drawerState.close() }
                },
                onSettings = {
                    scope.launch { drawerState.close() }
                    viewModel.navigate(Screen.Setup)
                },
            )
        },
    ) {
        Scaffold(
            containerColor = Color.White,
            topBar = {
                SearchBar(
                    viewModel = viewModel,
                    searching = searching || inSearch,
                    query = query,
                    onQuery = { query = it },
                    onStart = { searching = true },
                    onSubmit = { viewModel.search(query) },
                    onExit = {
                        searching = false
                        query = ""
                        viewModel.clearSearch()
                    },
                    onMenu = { scope.launch { drawerState.open() } },
                )
            },
            floatingActionButton = {
                ExtendedFloatingActionButton(
                    onClick = viewModel::compose,
                    expanded = fabExpanded,
                    containerColor = MaterialTheme.colorScheme.primaryContainer,
                    contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                    shape = RoundedCornerShape(16.dp),
                    icon = { Icon(Symbols.Edit, contentDescription = null) },
                    text = { Text("Compose", fontWeight = FontWeight.Medium) },
                )
            },
            snackbarHost = snackbar,
        ) { padding ->
            PullToRefreshBox(
                isRefreshing = viewModel.refreshing,
                onRefresh = {
                    viewModel.refresh()
                    viewModel.loadLabels()
                },
                modifier = Modifier.fillMaxSize().padding(padding),
            ) {
                LazyColumn(state = listState, modifier = Modifier.fillMaxSize()) {
                    item(key = "header") {
                        Text(
                            if (inSearch) "Results" else viewModel.mailbox.title,
                            style = MaterialTheme.typography.labelLarge,
                            color = Muted,
                            modifier = Modifier.padding(start = 16.dp, top = 12.dp, bottom = 4.dp),
                        )
                    }
                    if (viewModel.threads.isEmpty() && !viewModel.refreshing) {
                        item(key = "empty") {
                            Box(Modifier.fillMaxWidth().padding(top = 120.dp), contentAlignment = Alignment.Center) {
                                Text(
                                    if (inSearch) "No results" else "Nothing in ${viewModel.mailbox.title}",
                                    color = Muted,
                                )
                            }
                        }
                    }
                    items(viewModel.threads, key = { it.id }) { thread ->
                        SwipeRow(viewModel, thread)
                    }
                    if (viewModel.hasMore) {
                        item(key = "more") {
                            LaunchedEffect(viewModel.threads.size) { viewModel.loadMore() }
                            Box(Modifier.fillMaxWidth().padding(20.dp), contentAlignment = Alignment.Center) {
                                CircularProgressIndicator(Modifier.size(22.dp), strokeWidth = 2.dp)
                            }
                        }
                    }
                    item(key = "space") { Spacer(Modifier.height(88.dp)) }
                }
            }
        }
    }
}

@Composable
private fun SearchBar(
    viewModel: MailViewModel,
    searching: Boolean,
    query: String,
    onQuery: (String) -> Unit,
    onStart: () -> Unit,
    onSubmit: () -> Unit,
    onExit: () -> Unit,
    onMenu: () -> Unit,
) {
    val focus = remember { FocusRequester() }
    val focusManager = LocalFocusManager.current
    LaunchedEffect(searching) {
        if (searching && viewModel.mailbox.group != MailboxGroup.Search) runCatching { focus.requestFocus() }
    }
    Box(Modifier.statusBarsPadding().padding(horizontal = 16.dp, vertical = 8.dp)) {
        Surface(shape = RoundedCornerShape(28.dp), color = SearchPill, modifier = Modifier.fillMaxWidth().height(56.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(horizontal = 4.dp)) {
                if (searching) {
                    IconButton(onClick = {
                        focusManager.clearFocus()
                        onExit()
                    }) {
                        Icon(Symbols.ArrowBack, contentDescription = "Close search")
                    }
                    BasicTextField(
                        value = query.ifEmpty { if (viewModel.mailbox.group == MailboxGroup.Search) viewModel.mailbox.title else "" },
                        onValueChange = onQuery,
                        singleLine = true,
                        textStyle = MaterialTheme.typography.bodyLarge.copy(color = Ink),
                        cursorBrush = SolidColor(Brand),
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                        keyboardActions = KeyboardActions(onSearch = {
                            focusManager.clearFocus()
                            onSubmit()
                        }),
                        decorationBox = { inner ->
                            Box(contentAlignment = Alignment.CenterStart) {
                                if (query.isEmpty() && viewModel.mailbox.group != MailboxGroup.Search) {
                                    Text("Search in mail", color = Muted, style = MaterialTheme.typography.bodyLarge)
                                }
                                inner()
                            }
                        },
                        modifier = Modifier.weight(1f).focusRequester(focus),
                    )
                    if (query.isNotEmpty()) {
                        IconButton(onClick = { onQuery("") }) {
                            Icon(Symbols.Close, contentDescription = "Clear")
                        }
                    }
                } else {
                    IconButton(onClick = onMenu) {
                        Icon(Symbols.Menu, contentDescription = "Menu")
                    }
                    Text(
                        "Search in mail",
                        color = Muted,
                        style = MaterialTheme.typography.bodyLarge,
                        modifier = Modifier.weight(1f).clickable(onClick = onStart).padding(vertical = 16.dp),
                    )
                    Box(
                        Modifier.padding(end = 8.dp).clickable { viewModel.navigate(Screen.Setup) },
                    ) {
                        SenderAvatar(viewModel.settings.gmailAddress, size = 32.dp)
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SwipeRow(viewModel: MailViewModel, thread: ThreadSummary) {
    val box = viewModel.mailbox
    val (label, icon, color) = when {
        box.isInboxView -> Triple("Archive", Symbols.Archive, ArchiveGreen)
        box.key == "trash" -> Triple("Restore", Symbols.MoveToInbox, RestoreBlue)
        box.key == "spam" -> Triple("Not spam", Symbols.MoveToInbox, RestoreBlue)
        else -> Triple("Delete", Symbols.Delete, DeleteRed)
    }
    val state = rememberSwipeToDismissBoxState(
        confirmValueChange = { value ->
            if (value != SwipeToDismissBoxValue.Settled) {
                viewModel.swipe(thread.id)
                true
            } else {
                false
            }
        },
    )
    SwipeToDismissBox(
        state = state,
        backgroundContent = { SwipeBackground(state.dismissDirection, label, icon, color) },
    ) {
        ThreadRow(
            thread = thread,
            onClick = { viewModel.openThread(thread.id) },
            onStar = { viewModel.toggleStar(thread.id) },
        )
    }
}

@Composable
private fun SwipeBackground(direction: SwipeToDismissBoxValue, label: String, icon: ImageVector, color: Color) {
    val alignment = if (direction == SwipeToDismissBoxValue.EndToStart) Alignment.CenterEnd else Alignment.CenterStart
    Box(
        Modifier.fillMaxSize().background(if (direction == SwipeToDismissBoxValue.Settled) Color.White else color).padding(horizontal = 24.dp),
        contentAlignment = alignment,
    ) {
        if (direction != SwipeToDismissBoxValue.Settled) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(icon, contentDescription = label, tint = Color.White)
            }
        }
    }
}

@Composable
private fun ThreadRow(thread: ThreadSummary, onClick: () -> Unit, onStar: () -> Unit) {
    val weight = if (thread.unread) FontWeight.Bold else FontWeight.Normal
    val textColor = if (thread.unread) Ink else Color(0xFF334155)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(Color.White)
            .clickable(onClick = onClick)
            .padding(start = 16.dp, end = 4.dp, top = 12.dp, bottom = 12.dp),
        verticalAlignment = Alignment.Top,
    ) {
        SenderAvatar(thread.from.ifBlank { "?" })
        Spacer(Modifier.width(16.dp))
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = buildString {
                        append(thread.from.ifBlank { "(unknown)" })
                        if (thread.count > 1) append("  ").append(thread.count)
                    },
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = weight,
                    color = textColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                Text(
                    shortDate(thread.date),
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = weight,
                    color = if (thread.unread) Ink else Muted,
                    modifier = Modifier.padding(start = 8.dp, end = 12.dp),
                )
            }
            Text(
                thread.subject,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = weight,
                color = textColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(end = 12.dp),
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    thread.snippet,
                    style = MaterialTheme.typography.bodyMedium,
                    color = Muted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                IconButton(onClick = onStar, modifier = Modifier.size(36.dp)) {
                    Icon(
                        if (thread.starred) Symbols.StarFill else Symbols.Star,
                        contentDescription = if (thread.starred) "Unstar" else "Star",
                        tint = if (thread.starred) Color(0xFFF0AB00) else Muted,
                        modifier = Modifier.size(22.dp),
                    )
                }
            }
        }
    }
}
