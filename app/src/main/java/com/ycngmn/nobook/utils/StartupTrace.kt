package com.ycngmn.nobook.utils

import android.os.Environment
import android.os.SystemClock
import java.io.File

import com.ycngmn.nobook.NobookApp

/**
 * Milestone trace for startup. Each stage is appended to `filesDir` as it
 * happens, so a stall can be located even when the main thread is too busy to
 * draw a dialog. The same stages drive the watchdog in [NobookApp].
 *
 * Every line is also mirrored to `Downloads/Nobook/` (best effort, wrapped in
 * `runCatching`): app-private storage is unreadable on a release build without
 * `run-as`, so a mirrored copy is the only way to see the trace on the device
 * the user actually runs.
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
        appendLine("${System.currentTimeMillis()} +${elapsedMs()}ms $stage")
    }

    /** Appends a diagnostic line without changing [stage]. */
    fun note(line: String) = appendLine("${System.currentTimeMillis()} $line")

    fun elapsedMs(): Long = SystemClock.elapsedRealtime() - startMs

    fun summary(): String =
        "stage: $stage (at +${stageAtMs - startMs}ms, now +${elapsedMs()}ms)"

    private fun appendLine(line: String) {
        val dir = NobookApp.filesDir
        if (dir != null) {
            runCatching {
                if (!dir.exists()) dir.mkdirs()
                File(dir, TRACE_FILE).appendText("$line\n")
            }
        }
        runCatching {
            val mirrorDir = File(
                Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS),
                MIRROR_DIR
            )
            if (!mirrorDir.exists()) mirrorDir.mkdirs()
            File(mirrorDir, TRACE_FILE).appendText("$line\n")
        }
    }

    private const val TRACE_FILE = "nobook-trace.txt"
    const val MIRROR_DIR = "Nobook"
}
