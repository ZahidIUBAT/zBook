package com.ycngmn.nobook.utils

import android.os.SystemClock
import java.io.File

import com.ycngmn.nobook.NobookApp

/**
 * Milestone trace for startup. Each stage is written to `filesDir` as it happens,
 * so a stall can be located even when the main thread is too busy to draw a
 * dialog. The same stages drive the watchdog in [NobookApp].
 */
object StartupTrace {

    private val startMs = SystemClock.elapsedRealtime()

    @Volatile
    var stage: String = "not-created"

    @Volatile
    var stageAtMs: Long = 0L

    fun mark(stage: String) {
        this.stage = stage
        this.stageAtMs = SystemClock.elapsedRealtime()
        val dir = NobookApp.filesDir ?: return
        runCatching {
            if (!dir.exists()) dir.mkdirs()
            File(dir, "nobook-trace.txt").appendText("${System.currentTimeMillis()} +${elapsedMs()}ms $stage\n")
        }
    }

    fun elapsedMs(): Long = SystemClock.elapsedRealtime() - startMs

    fun summary(): String =
        "stage: $stage (at +${stageAtMs - startMs}ms, now +${elapsedMs()}ms)"
}
