package com.ycngmn.nobook

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.core.view.WindowCompat
import com.ycngmn.nobook.ui.screens.MessagesWebView
import com.ycngmn.nobook.ui.theme.NobookTheme
import com.ycngmn.nobook.utils.MESSAGES_URL

/**
 * Full-screen desktop Messages (and therefore Messenger calling).
 *
 * Separate from [MainActivity] so the desktop user agent and the Messages chrome
 * never leak into the Facebook feed, and so the "mobile browser can't use
 * Messenger" interstitial is never served.
 */
class MessagesActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        WindowCompat.setDecorFitsSystemWindows(window, false)
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)

        setContent {
            NobookTheme {
                MessagesWebView(intent?.data?.toString() ?: MESSAGES_URL)
            }
        }
    }
}
