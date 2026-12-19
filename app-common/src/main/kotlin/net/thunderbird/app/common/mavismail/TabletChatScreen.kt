package net.thunderbird.app.common.mavismail

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import java.text.DateFormat
import java.util.Date
import net.thunderbird.app.common.R
import net.thunderbird.components.ui.bolt.atom.DividerVertical
import net.thunderbird.components.ui.bolt.atom.button.ButtonText
import net.thunderbird.components.ui.bolt.atom.text.TextBodyMedium
import net.thunderbird.components.ui.bolt.atom.text.TextLabelSmall
import net.thunderbird.components.ui.bolt.atom.text.TextTitleMedium
import net.thunderbird.components.ui.bolt.theme.BoltTheme

/** Passive view: rendering a list or receiving an update never selects a conversation or mutates a mailbox. */
@Composable
internal fun TabletChatScreen(
    threads: List<ChatThread>,
    selection: ChatSelection?,
    onSelect: (ChatSelection?) -> Unit,
    modifier: Modifier = Modifier,
) {
    val selected = threads.firstOrNull { it.contains(selection) }
    BoxWithConstraints(modifier.fillMaxSize().background(BoltTheme.colors.surface)) {
        val wide = maxWidth >= 600.dp
        Row(Modifier.fillMaxSize()) {
            if (wide || selected == null) {
                Column(Modifier.weight(if (wide) 0.38f else 1f).fillMaxHeight().padding(12.dp)) {
                    TextTitleMedium(stringResource(R.string.mavis_chat_title), color = BoltTheme.colors.onSurface)
                    if (threads.isEmpty()) {
                        TextBodyMedium(stringResource(R.string.mavis_chat_empty), color = BoltTheme.colors.onSurfaceVariant)
                    }
                    LazyColumn {
                        items(threads, key = { it.anchor }) { chat ->
                            val first = chat.bubbles.first().mail
                            val count = chat.bubbles.count { it.unread }
                            val background = if (chat === selected) BoltTheme.colors.secondaryContainer else BoltTheme.colors.surface
                            val foreground = if (chat === selected) BoltTheme.colors.onSecondaryContainer else BoltTheme.colors.onSurface
                            Column(
                                Modifier.fillMaxWidth().background(background, RoundedCornerShape(8.dp))
                                    .clickable(role = Role.Button) { onSelect(ChatSelection(first.account, chat.anchor)) }
                                    .padding(12.dp),
                            ) {
                                TextTitleMedium(
                                    first.subject.ifBlank { stringResource(R.string.mavis_chat_untitled) },
                                    color = foreground, maxLines = 2, overflow = TextOverflow.Ellipsis,
                                )
                                if (count > 0) TextLabelSmall(stringResource(R.string.mavis_chat_unread, count), color = foreground)
                                TextBodyMedium(
                                    chat.bubbles.last().mail.plainText,
                                    color = foreground, maxLines = 1, overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                }
            }
            if (wide) DividerVertical(Modifier.fillMaxHeight())
            if (selected != null) {
                key(selected.bubbles.first().mail.account, selection?.localId) {
                    ChatContents(selected, onClose = { onSelect(null) }, modifier = Modifier.weight(0.62f))
                }
            } else if (wide) {
                Box(Modifier.weight(0.62f).fillMaxHeight().padding(12.dp), contentAlignment = Alignment.Center) {
                    TextBodyMedium(stringResource(R.string.mavis_chat_choose), color = BoltTheme.colors.onSurfaceVariant)
                }
            }
        }
    }
}

@Composable
private fun ChatContents(thread: ChatThread, onClose: () -> Unit, modifier: Modifier = Modifier) {
    val dateFormat = remember(LocalConfiguration.current) {
        DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT)
    }
    Column(modifier.fillMaxHeight().padding(12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            TextTitleMedium(
                thread.bubbles.first().mail.subject.ifBlank { stringResource(R.string.mavis_chat_untitled) },
                modifier = Modifier.weight(1f), color = BoltTheme.colors.onSurface, maxLines = 2, overflow = TextOverflow.Ellipsis,
            )
            ButtonText(text = stringResource(R.string.mavis_chat_close), onClick = onClose)
        }
        LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items(thread.bubbles, key = { it.mail.localId }) { bubble ->
                val fg = if (bubble.outgoing) BoltTheme.colors.onPrimaryContainer else BoltTheme.colors.onSurface
                val bg = if (bubble.outgoing) BoltTheme.colors.primaryContainer else BoltTheme.colors.surfaceContainer
                Box(Modifier.fillMaxWidth(), contentAlignment = if (bubble.outgoing) Alignment.CenterEnd else Alignment.CenterStart) {
                    Column(Modifier.fillMaxWidth(0.85f).background(bg, RoundedCornerShape(14.dp)).padding(12.dp)) {
                        val label = stringResource(if (bubble.outgoing) R.string.mavis_chat_you else R.string.mavis_chat_peer)
                        TextLabelSmall(stringResource(R.string.mavis_chat_stamp, label, dateFormat.format(Date(bubble.mail.date))), color = fg)
                        TextBodyMedium(bubble.mail.plainText.ifBlank { stringResource(R.string.mavis_chat_no_text) }, color = fg)
                    }
                }
            }
        }
    }
}
