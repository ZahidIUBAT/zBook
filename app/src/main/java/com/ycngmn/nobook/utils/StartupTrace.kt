package com.ycngmn.nobook.utils

import android.os.Environment
import android.os.SystemClock
import android.util.Log
import java.io.File

import com.ycngmn.nobook.NobookApp

/**
 * Milestone trace for startup. Each stage is appended to `filesDir` as it
 * happens, so a stall can be located even when the main thread is too busy to
 * draw a dialog. The same stages drive the watchdog in [NobookApp].
 *
 * Every line is also written to the app-specific external directory
 * (`Downloads`-free, no permission needed) and logged via `Log.d`. App-private
 * storage is unreadable on a release build without `run-as`, and
 * `Downloads/Nobook/` cannot be created on devices where `Downloads` itself is
 * absent, so neither the private copy nor the public one is a reliable channel
 * on a user's handset. `logcat` and `getExternalFilesDir()` are.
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
        // Log first: a stalled synchronous write below must not be able to hide
        // the stage that was reached.
        runCatching { Log.d(TAG, line) }
        val privateDir = NobookApp.filesDir
        if (privateDir != null) {
            runCatching {
                if (!privateDir.exists()) privateDir.mkdirs()
                File(privateDir, TRACE_FILE).appendText("$line\n")
            }
        }
        NobookApp.appContext?.let { context ->
            runCatching {
                val dir = context.getExternalFilesDir(null)
                if (dir == null) return@runCatching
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

    private const val TAG = "NobookStartup"

    private const val TRACE_FILE = "nobook-trace.txt"
    const val MIRROR_DIR = "Nobook"
}
