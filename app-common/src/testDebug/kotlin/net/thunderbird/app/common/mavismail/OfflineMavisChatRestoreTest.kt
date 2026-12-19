package net.thunderbird.app.common.mavismail

import android.app.Application
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.performClick
import net.thunderbird.components.ui.testing.ComposeUiTestHarness
import org.junit.Test
import org.robolectric.annotation.Config

@Config(application = Application::class, qualifiers = "en-w960dp-h640dp-land")
class OfflineMavisChatRestoreTest : ComposeUiTestHarness() {
    @Test
    fun `selected synthetic chat survives disposal and saveable state restoration`() = runComposeTest {
        setContent {
            val holder = rememberSaveableStateHolder()
            var shown by remember { mutableStateOf(true) }
            Column {
                BasicText(if (shown) "Remove test screen" else "Restore test screen", Modifier.clickable { shown = !shown })
                if (shown) holder.SaveableStateProvider("offline-screen") { OfflineMavisChatShowcase() }
            }
        }
        onNodeWithText("Расписание на выходные").performClick()
        onNodeWithText("Встречаемся в субботу?").assertExists()
        onNodeWithText("Remove test screen").performClick()
        onNodeWithText("Встречаемся в субботу?").assertDoesNotExist()
        onNodeWithText("Restore test screen").performClick()
        onNodeWithText("Встречаемся в субботу?").assertExists()
    }
}
