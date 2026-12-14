package com.ycngmn.nobook

import android.app.Activity
import android.app.AlertDialog
import android.app.Application
import android.os.Build
import android.os.Environment
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.util.Log
import java.io.File
import java.io.PrintWriter
import java.io.StringWriter
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

import com.ycngmn.nobook.utils.StartupTrace

/**
 * Installs an uncaught-exception handler and a startup stall watchdog.
 *
 * The exception handler writes a full report to app-private storage and posts
 * a dialog with the exception type and first frames; the default handler is
 * deliberately not chained so the dialog stays readable. The watchdog reports
 * the last recorded [StartupTrace] stage if startup does not complete within
 * [STALL_TIMEOUT_MS], which turns a silent hang into a visible one.
 *
 * This is diagnostic scaffolding: once a startup failure is identified the
 * watchdog can be reduced to a log line, or kept as a user-visible report.
 */
class NobookApp : Application() {

    private var currentActivity: Activity? = null

    private val activityCallbacks = object : Application.ActivityLifecycleCallbacks {
        override fun onActivityCreated(activity: Activity, savedInstanceState: Bundle?) {
            // Track from onCreate, not onResume: a crash during composition or
            // WebView setup happens before the activity is resumed.
            currentActivity = activity
        }

        override fun onActivityStarted(activity: Activity) = Unit

        override fun onActivityResumed(activity: Activity) {
            currentActivity = activity
        }

        override fun onActivityPaused(activity: Activity) {
            if (currentActivity === activity) currentActivity = null
        }

        override fun onActivityStopped(activity: Activity) = Unit

        override fun onActivitySaveInstanceState(activity: Activity, outState: Bundle) = Unit

        override fun onActivityDestroyed(activity: Activity) {
            if (currentActivity === activity) currentActivity = null
        }
    }

    override fun onCreate() {
        // First line: proves the Application subclass was instantiated at all.
        // filesDir is not set yet, so this only reaches the Downloads mirror.
        StartupTrace.note("app-oncreate-enter (filesDir not yet set)")
        super.onCreate()
        Companion.filesDir = filesDir
        Companion.appContext = applicationContext
        StartupTrace.mark("app-oncreate-end")
        installCrashHandler()
        registerActivityLifecycleCallbacks(activityCallbacks)
        scheduleStallWatchdog()
    }

    private fun scheduleStallWatchdog() {
        Handler(Looper.getMainLooper()).postDelayed({ watchdogFired() }, STALL_TIMEOUT_MS)
    }

    private fun watchdogFired() {
        if (StartupTrace.stage == "ready") return
        StartupTrace.note("watchdog-fired: ${StartupTrace.summary()}")
        runCatching { Log.e(TAG, "startup stalled: ${StartupTrace.summary()}") }
        runCatching { showDialog("Startup stalled", StartupTrace.summary()) }
    }

    private fun installCrashHandler() {
        // DIAGNOSTIC: keep a handle on the platform handler so a throw is loud
        // (reported below, then rethrown to the default handler) instead of
        // being swallowed into a permanently black screen.
        val platformHandler = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
            val report = runCatching { buildReport(thread, throwable) }
                .getOrElse { "${throwable.javaClass.name}: ${throwable.message}" }
            runCatching { Log.e(TAG, report) }
            runCatching { writeReport(report) }
            runCatching {
                showDialog(
                    "Nobook stopped unexpectedly",
                    "${throwable.javaClass.simpleName}: ${throwable.message ?: "no message"}"
                )
            }
            platformHandler?.unhandledException(thread, throwable)
        }
    }

    private fun buildReport(thread: Thread, throwable: Throwable): String {
        val trace = StringWriter().also { throwable.printStackTrace(PrintWriter(it)) }.toString()
        return buildString {
            appendLine("Nobook crash report")
            appendLine("Time: ${TIMESTAMP.format(Date())}")
            appendLine("Thread: ${thread.name} (id=${thread.id})")
            appendLine(
                "Device: ${Build.MANUFACTURER} ${Build.MODEL} / Android ${Build.VERSION.RELEASE} " +
                    "(SDK ${Build.VERSION.SDK_INT})"
            )
            appendLine("----")
            append(trace)
        }
    }

    private fun writeReport(report: String) {
        // App-private storage: always available, and the dialog already
        // surfaces the trace on-device.
        val stamp = System.currentTimeMillis()
        val dir = filesDir
        runCatching {
            if (!dir.exists()) dir.mkdirs()
            File(dir, "nobook-crash-$stamp.txt").appendText("$report\n\n")
        }
        // Mirror so a report written before any window exists is still readable.
        runCatching {
            val mirrorDir = File(
                Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS),
                StartupTrace.MIRROR_DIR
            )
            if (!mirrorDir.exists()) mirrorDir.mkdirs()
            File(mirrorDir, "nobook-crash-$stamp.txt").appendText("$report\n\n")
        }
    }

    private fun showDialog(title: String, message: String) {
        val activity = currentActivity ?: return
        Handler(Looper.getMainLooper()).post {
            if (activity.isFinishing || activity.isDestroyed) return@post
            runCatching {
                AlertDialog.Builder(activity)
                    .setTitle(title)
                    .setMessage(message)
                    .setPositiveButton("OK") { _, _ -> activity.finish() }
                    .setCancelable(false)
                    .show()
            }
        }
    }

    companion object {
        private const val TAG = "NobookCrash"
        private const val STALL_TIMEOUT_MS = 15_000L
        private val TIMESTAMP = SimpleDateFormat("yyyy-MM-dd HH:mm:ss.SSS Z", Locale.US)

        /** App-private directory, handed to [StartupTrace] for milestone logging. */
        @Volatile
        var filesDir: File? = null

        /** Application context, used by [StartupTrace] for the external mirror. */
        @Volatile
        var appContext: android.content.Context? = null
    }
}
