package net.thunderbird.app.common.mavismail

import android.app.Application
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import net.thunderbird.components.ui.bolt.theme.thunderbird.ThunderbirdBoltTheme
import net.thunderbird.components.ui.testing.ComposeUiTestHarness
import org.junit.Test
import org.robolectric.annotation.Config

@Config(application = Application::class, qualifiers = "en-w960dp-h640dp-land")
class TabletChatScreenTest : ComposeUiTestHarness() {
    @Test
    fun `tablet shows empty detail until explicitly opened and returns to list on close`() = runComposeTest {
        val mail = ChatMail("demo", 1, "<a@example.test>", emptyList(), emptyList(), "peer@example.test",
            setOf("me@example.test"), "Test thread", "Fixture text", 0L, true)
        val rows = projectChats("demo", setOf("me@example.test"), "peer@example.test", listOf(mail))
        setContent {
            var selection by remember { mutableStateOf<ChatSelection?>(null) }
            ThunderbirdBoltTheme {
                TabletChatScreen(rows, selection, { selection = it }, Modifier.requiredSize(960.dp, 640.dp))
            }
        }
        onNodeWithText("Select a conversation").assertExists()
        onNodeWithText("Close").assertDoesNotExist()
        onNodeWithText("Test thread").performClick()
        onNodeWithText("Close").assertExists()
        onNodeWithText("Unread: 1").assertExists()
        onNodeWithText("Close").performClick()
        onNodeWithText("Select a conversation").assertExists()
        onNodeWithText("Unread: 1").assertExists()
    }
}
