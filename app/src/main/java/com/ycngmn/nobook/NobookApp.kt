package com.ycngmn.nobook

import android.app.Activity
import android.app.AlertDialog
import android.app.Application
import android.os.Build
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

/**
 * Installs an uncaught-exception handler so the failure that kills the app is
 * visible on the device instead of only reaching `logcat`.
 *
 * The handler writes a full report to `getExternalFilesDir` (falling back to
 * `filesDir` when external storage is unavailable) and posts a dialog onto the
 * foreground activity showing the first frames of the trace. The default
 * handler is deliberately *not* chained, so the dialog stays on screen long
 * enough to read; dismissing it finishes the activity.
 *
 * This is diagnostic scaffolding: once a crash is identified the handler can
 * be reduced to a log line, or kept as a user-visible crash report.
 */
class NobookApp : Application() {

    /** Path of the app-private directory, used by [StartupTrace]. */
    companion object {
        @Volatile
        var filesDir: File? = null
            private set
    }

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
        super.onCreate()
        NobookApp.filesDir = filesDir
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
        runCatching { Log.e(TAG, "startup stalled: ${StartupTrace.summary()}") }
        runCatching { showDialog("Startup stalled", StartupTrace.summary()) }
    }

    private fun installCrashHandler() {
        Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
            val report = runCatching { buildReport(thread, throwable) }
                .getOrElse { "${throwable.javaClass.name}: ${throwable.message}" }
            runCatching { Log.e(TAG, report) }
            runCatching { writeReport(report) }
            runCatching { showDialog("Nobook stopped unexpectedly", "${throwable.javaClass.simpleName}: ${throwable.message ?: "no message"}") }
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
        // App-private storage: always available, and the dialog below already
        // surfaces the trace on-device, so external storage is not required.
        val dir = filesDir
        runCatching {
            if (!dir.exists()) dir.mkdirs()
            File(dir, "nobook-crash-${System.currentTimeMillis()}.txt").appendText("$report\n\n")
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
    }
}
