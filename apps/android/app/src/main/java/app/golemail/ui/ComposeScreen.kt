package app.golemail.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import app.golemail.MailViewModel
import app.golemail.data.Draft

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ComposeScreen(viewModel: MailViewModel, draft: Draft, snackbar: @Composable () -> Unit) {
    var from by rememberSaveable(draft) { mutableStateOf(draft.from) }
    var to by rememberSaveable(draft) { mutableStateOf(draft.to) }
    var cc by rememberSaveable(draft) { mutableStateOf(draft.cc) }
    var subject by rememberSaveable(draft) { mutableStateOf(draft.subject) }
    var body by rememberSaveable(draft) { mutableStateOf(draft.body) }
    var includeQuote by rememberSaveable(draft) { mutableStateOf(true) }
    var showCc by rememberSaveable(draft) { mutableStateOf(draft.cc.isNotBlank()) }
    var fromMenu by rememberSaveable { mutableStateOf(false) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(if (draft.forward) "Forward" else if (draft.threadId != null) "Reply" else "Compose") },
                navigationIcon = {
                    IconButton(onClick = { viewModel.back() }) {
                        Icon(Symbols.Close, contentDescription = "Discard")
                    }
                },
                actions = {
                    if (viewModel.sending) {
                        Box(Modifier.size(48.dp), contentAlignment = Alignment.Center) {
                            CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
                        }
                    } else {
                        IconButton(onClick = {
                            viewModel.send(
                                draft.copy(from = from, to = to, cc = cc, subject = subject, body = body),
                                includeQuote,
                            )
                        }) {
                            Icon(Symbols.Send, contentDescription = "Send", tint = Brand)
                        }
                    }
                },
            )
        },
        snackbarHost = snackbar,
    ) { padding ->
        Column(
            Modifier
                .fillMaxSize()
                .padding(padding)
                .imePadding()
                .verticalScroll(rememberScrollState()),
        ) {
            Box {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable(enabled = viewModel.settings.fromAddresses.size > 1) { fromMenu = true }
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("From  ", color = Muted)
                    Text(from, modifier = Modifier.weight(1f))
                    if (viewModel.settings.fromAddresses.size > 1) {
                        Icon(Icons.Filled.ArrowDropDown, contentDescription = null, tint = Muted)
                    }
                }
                DropdownMenu(expanded = fromMenu, onDismissRequest = { fromMenu = false }) {
                    viewModel.settings.fromAddresses.forEach { address ->
                        DropdownMenuItem(text = { Text(address) }, onClick = { from = address; fromMenu = false })
                    }
                }
            }
            HorizontalDivider(color = Hairline)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Field("To", to, { to = it }, KeyboardType.Email, Modifier.weight(1f))
                if (!showCc) {
                    Text(
                        "Cc",
                        color = Brand,
                        modifier = Modifier.clickable { showCc = true }.padding(horizontal = 16.dp, vertical = 12.dp),
                    )
                }
            }
            HorizontalDivider(color = Hairline)
            if (showCc) {
                Field("Cc", cc, { cc = it }, KeyboardType.Email)
                HorizontalDivider(color = Hairline)
            }
            Field("Subject", subject, { subject = it }, KeyboardType.Text)
            HorizontalDivider(color = Hairline)
            TextField(
                value = body,
                onValueChange = { body = it },
                placeholder = { Text("Write your message") },
                modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp),
                minLines = 8,
                colors = plainColors(),
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
            )
            if (draft.quoteHeader != null && !draft.forward) {
                Row(
                    modifier = Modifier.fillMaxWidth().clickable { includeQuote = !includeQuote }.padding(end = 16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Checkbox(checked = includeQuote, onCheckedChange = { includeQuote = it })
                    Text("Include quoted message", style = MaterialTheme.typography.bodyMedium)
                }
            }
            if (draft.quoteHeader != null && (includeQuote || draft.forward)) {
                Column {
                    Text(
                        draft.quoteHeader + "\n" + draft.quoteText.orEmpty().trim().take(1500),
                        style = MaterialTheme.typography.bodyMedium,
                        color = Muted,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun Field(
    label: String,
    value: String,
    onChange: (String) -> Unit,
    keyboard: KeyboardType,
    modifier: Modifier = Modifier.fillMaxWidth(),
) {
    TextField(
        value = value,
        onValueChange = onChange,
        prefix = { Text("$label  ", color = Muted) },
        singleLine = true,
        modifier = modifier,
        colors = plainColors(),
        keyboardOptions = KeyboardOptions(
            keyboardType = keyboard,
            capitalization = if (keyboard == KeyboardType.Text) KeyboardCapitalization.Sentences else KeyboardCapitalization.None,
        ),
    )
}

@Composable
private fun plainColors() = TextFieldDefaults.colors(
    focusedContainerColor = Color.White,
    unfocusedContainerColor = Color.White,
    focusedIndicatorColor = Color.Transparent,
    unfocusedIndicatorColor = Color.Transparent,
)
