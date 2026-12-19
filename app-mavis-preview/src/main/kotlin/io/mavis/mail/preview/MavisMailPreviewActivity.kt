package io.mavis.mail.preview

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import net.thunderbird.app.common.mavismail.OfflineMavisChatShowcase

class MavisMailPreviewActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { OfflineMavisChatShowcase() }
    }
}
