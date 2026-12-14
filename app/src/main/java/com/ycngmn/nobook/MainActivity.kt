package com.ycngmn.nobook

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.core.view.WindowCompat
import com.ycngmn.nobook.ui.screens.NobookWebView
import com.ycngmn.nobook.ui.theme.NobookTheme
import com.ycngmn.nobook.utils.StartupTrace

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        StartupTrace.mark("activity-oncreate-enter")
        WindowCompat.setDecorFitsSystemWindows(window, false)
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        StartupTrace.mark("activity-oncreate-super")
        // The window was observed laid out but never composited: WMS held it at
        // alpha 0.0 with the enter animation still pending, and the activity
        // never reached RESUMED to advance it. Dropping the window animation
        // removes the alpha ramp, so the window composites as soon as it is drawn.
        window.setWindowAnimations(0)

        setContent {
            val intentUrl = intent?.data?.toString()
            NobookTheme {
                NobookWebView(
                    url = intentUrl
                        ?: "https://facebook.com/"
                )
            }
        }
        StartupTrace.mark("set-content-complete")
    }
}