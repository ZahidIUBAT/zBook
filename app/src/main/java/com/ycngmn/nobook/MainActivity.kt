package com.ycngmn.nobook

import android.os.Bundle
import android.view.Gravity
import android.widget.FrameLayout
import android.widget.TextView
import androidx.activity.ComponentActivity
import androidx.activity.enableEdgeToEdge

/**
 * DIAGNOSTIC BUILD (v0.2.1-diag1).
 *
 * Deliberately bypasses Compose, the WebView, the ViewModels and StartupTrace:
 * a plain FrameLayout with a solid background and one TextView. If this paints,
 * the Activity window composites normally and the fault sits in the Compose or
 * WebView layer; if it stays black, the window itself is never composited.
 */
class MainActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val root = FrameLayout(this).apply { setBackgroundColor(0xFF121212.toInt()) }
        val label = TextView(this).apply {
            text = "Nobook diagnostic build\nwindow reached onCreate"
            setTextColor(0xFFE8E8E8.toInt())
            textSize = 24f
            gravity = Gravity.CENTER
        }
        root.addView(
            label,
            FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
            )
        )
        setContentView(root)
    }
}
