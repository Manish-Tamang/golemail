package app.golemail.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.NavigationDrawerItem
import androidx.compose.material3.NavigationDrawerItemDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.golemail.MailViewModel
import app.golemail.Mailbox
import app.golemail.MailboxGroup
import app.golemail.R

fun iconFor(box: Mailbox): ImageVector = when (box.key) {
    "primary", "inbox" -> Symbols.Inbox
    "promotions" -> Symbols.Promotions
    "social" -> Symbols.Social
    "updates" -> Symbols.Updates
    "forums" -> Symbols.Forums
    "domain" -> Symbols.AtSign
    "starred" -> Symbols.Star
    "snoozed", "scheduled" -> Symbols.Schedule
    "important" -> Symbols.Important
    "sent" -> Symbols.Send
    "drafts" -> Symbols.Draft
    "all" -> Symbols.AllMail
    "spam" -> Symbols.Report
    "trash" -> Symbols.Delete
    else -> if (box.group == MailboxGroup.Search) Symbols.Search else Symbols.Label
}

@Composable
fun MailDrawer(viewModel: MailViewModel, onSelect: (Mailbox) -> Unit, onSettings: () -> Unit) {
    ModalDrawerSheet(
        drawerContainerColor = Color.White,
        modifier = Modifier.width(304.dp),
    ) {
        Column(Modifier.fillMaxHeight().verticalScroll(rememberScrollState()).padding(bottom = 16.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.padding(start = 28.dp, top = 20.dp, bottom = 16.dp),
            ) {
                Image(painterResource(R.drawable.ic_logo), contentDescription = null, modifier = Modifier.size(28.dp))
                Spacer(Modifier.width(12.dp))
                Text("Golemail", style = MaterialTheme.typography.titleLarge)
            }
            val groups = viewModel.mailboxes.groupBy { it.group }
            groups[MailboxGroup.Inboxes]?.forEach { DrawerRow(viewModel, it, onSelect) }
            DrawerDivider()
            SectionLabel("All labels")
            groups[MailboxGroup.System]?.forEach { DrawerRow(viewModel, it, onSelect) }
            groups[MailboxGroup.Labels]?.takeIf { it.isNotEmpty() }?.let { labels ->
                DrawerDivider()
                SectionLabel("Labels")
                labels.forEach { DrawerRow(viewModel, it, onSelect) }
            }
            DrawerDivider()
            NavigationDrawerItem(
                label = { Text("Settings") },
                icon = { Icon(Symbols.Settings, contentDescription = null) },
                selected = false,
                onClick = onSettings,
                modifier = Modifier.padding(NavigationDrawerItemDefaults.ItemPadding),
            )
            Text(
                viewModel.settings.gmailAddress,
                style = MaterialTheme.typography.bodyMedium,
                color = Muted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(horizontal = 28.dp, vertical = 12.dp),
            )
        }
    }
}

@Composable
private fun DrawerRow(viewModel: MailViewModel, box: Mailbox, onSelect: (Mailbox) -> Unit) {
    val count = viewModel.countFor(box)
    val selected = viewModel.mailbox.key == box.key
    NavigationDrawerItem(
        label = {
            Text(
                box.title,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
            )
        },
        icon = { Icon(iconFor(box), contentDescription = null, modifier = Modifier.size(22.dp)) },
        badge = {
            if (count > 0) {
                Text(
                    if (count > 999) "999+" else count.toString(),
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                )
            }
        },
        selected = selected,
        onClick = { onSelect(box) },
        colors = NavigationDrawerItemDefaults.colors(
            selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
            selectedIconColor = MaterialTheme.colorScheme.onPrimaryContainer,
            selectedTextColor = MaterialTheme.colorScheme.onPrimaryContainer,
            selectedBadgeColor = MaterialTheme.colorScheme.onPrimaryContainer,
            unselectedContainerColor = Color.Transparent,
            unselectedIconColor = Ink,
            unselectedTextColor = Ink,
        ),
        modifier = Modifier.padding(NavigationDrawerItemDefaults.ItemPadding).padding(vertical = 0.dp),
    )
}

@Composable
private fun SectionLabel(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.labelLarge,
        color = Muted,
        modifier = Modifier.padding(start = 28.dp, top = 12.dp, bottom = 8.dp),
    )
}

@Composable
private fun DrawerDivider() {
    HorizontalDivider(color = Hairline, modifier = Modifier.padding(horizontal = 28.dp, vertical = 8.dp))
}
