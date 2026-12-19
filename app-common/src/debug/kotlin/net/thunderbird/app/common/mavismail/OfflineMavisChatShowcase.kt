package net.thunderbird.app.common.mavismail

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import net.thunderbird.app.common.R
import net.thunderbird.components.ui.bolt.atom.text.TextTitleMedium
import net.thunderbird.components.ui.bolt.theme.thunderbird.ThunderbirdBoltTheme

/** Debug/source preview only. Contains invented mail, no account, mail transport or mailbox permissions. */
@Preview(name = "Mavis Mail — offline tablet", widthDp = 960, heightDp = 640, locale = "ru")
@Composable
fun OfflineMavisChatShowcase() {
    val threads = remember {
        val me = "me@example.test"
        val peer = "peer@example.test"
        val rows = listOf(
            ChatMail("demo", 1, "<a@example.test>", emptyList(), emptyList(), peer, setOf(me),
                "Расписание на выходные", "Встречаемся в субботу?", 1_798_798_800_000L, false),
            ChatMail("demo", 2, "<b@example.test>", emptyList(), listOf("<a@example.test>"), me, setOf(peer),
                "Re: Расписание на выходные", "Да, давай после обеда.", 1_798_802_400_000L, false),
            ChatMail("demo", 3, "<c@example.test>", emptyList(), emptyList(), peer, setOf(me),
                "Книги", "Нашёл список рекомендаций для нашего книжного клуба.", 1_798_806_000_000L, true),
        )
        projectChats("demo", setOf(me), peer, rows)
    }
    // Only the selected row ID is saveable; no message text is stored in the Activity bundle.
    var selectedId by rememberSaveable { mutableStateOf<Long?>(null) }
    ThunderbirdBoltTheme {
        Column(Modifier.fillMaxSize()) {
            TextTitleMedium(stringResource(R.string.mavis_chat_demo), modifier = Modifier.padding(12.dp))
            TabletChatScreen(
                threads = threads,
                selection = selectedId?.let { ChatSelection("demo", it) },
                onSelect = { selectedId = it?.localId },
                modifier = Modifier.weight(1f),
            )
        }
    }
}
