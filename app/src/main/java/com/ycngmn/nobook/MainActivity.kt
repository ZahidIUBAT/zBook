package com.ycngmn.nobook

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Text
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import com.ycngmn.nobook.ui.theme.NobookTheme

/**
 * DIAGNOSTIC BUILD (v0.2.1-diag2).
 *
 * Compose is retained, but the WebView, the ViewModels, the JS bridges and
 * StartupTrace are not: the screen is one Box with one Text. This separates
 * "Compose cannot draw in this app" from "the WebView blocks the first frame".
 */
class MainActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.setWindowAnimations(0)
        enableEdgeToEdge()
        setContent {
            NobookTheme {
                Box(modifier = Modifier.fillMaxSize().background(Color(0xFF121212))) {
                    Text(
                        text = "Nobook diagnostic build - Compose reached composition",
                        color = Color(0xFFE8E8E8),
                        modifier = Modifier.align(Alignment.Center)
                    )
                }
            }
        }
    }
}
