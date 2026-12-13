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
import java.io.FileWriter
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
 * `getFilesDir` when external storage is unavailable) and posts a dialog onto
 * the foreground activity showing the first frames of the trace. The default
 * handler is deliberately *not* chained, so the dialog stays on screen long
 * enough to read; dismissing it finishes the activity.
 *
 * This is diagnostic scaffolding: once a crash is identified the handler can
 * be reduced to a log line, or kept as a user-visible crash report.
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

        override fun onActivityStopped(activity: Activity) = Unit

        override fun onActivitySaveInstanceState(activity: Activity, outState: Bundle) = Unit

        override fun onActivityDestroyed(activity: Activity) {
            if (currentActivity === activity) currentActivity = null
        }
    }

    override fun onCreate() {
        super.onCreate()
        installCrashHandler()
        registerActivityLifecycleCallbacks(activityCallbacks)
    }

    private fun installCrashHandler() {
        Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
            val report = runCatching { buildReport(thread, throwable) }.getOrElse {
                "${throwable.javaClass.name}: ${throwable.message}"
            }
            runCatching { Log.e(TAG, report) }
            runCatching { writeReport(report) }
            runCatching { showDialog(throwable) }
        }
    }

    private fun buildReport(thread: Thread, throwable: Throwable): String {
        val trace = StringWriter().also { throwable.printStackTrace(PrintWriter(it)) }.toString()
        return buildString {
            appendLine("Nobook crash report")
            appendLine("Time: ${TIMESTAMP.format(Date())}")
            appendLine("Thread: ${thread.name} (id=${thread.id})")
            appendLine("App: ${packageName} ${BuildConfig.VERSION_NAME} (versionCode ${BuildConfig.VERSION_CODE})")
            appendLine(
                "Device: ${Build.MANUFACTURER} ${Build.MODEL} / Android ${Build.VERSION.RELEASE} " +
                    "(SDK ${Build.VERSION.SDK_INT})"
            )
            appendLine("----")
            append(trace)
        }
    }

    private fun writeReport(report: String) {
        // `?: return` makes the Elvis chain non-null, so `dir` can be declared
        // as File and used directly below.
        val dir: File = runCatching { externalFilesDir(null) }.getOrNull()
            ?: runCatching { filesDir }.getOrNull()
            ?: return
        runCatching {
            if (!dir.exists()) dir.mkdirs()
            File(dir, "nobook-crash-${System.currentTimeMillis()}.txt").let { file ->
                FileWriter(file, true).use { writer -> writer.append(report).append("\n\n") }
            }
        }
    }

    private fun showDialog(throwable: Throwable) {
        val activity = currentActivity ?: return
        Handler(Looper.getMainLooper()).post {
            if (activity.isFinishing || activity.isDestroyed) return@post
            val summary = "${throwable.javaClass.simpleName}: ${throwable.message ?: "no message"}"
            val frames = throwable.stackTrace.take(8).joinToString("\n") {
                "   at ${it.toString().take(140)}"
            }
            runCatching {
                AlertDialog.Builder(activity)
                    .setTitle("Nobook stopped unexpectedly")
                    .setMessage("$summary\n\n$frames")
                    .setPositiveButton("OK") { _, _ -> activity.finish() }
                    .setCancelable(false)
                    .show()
            }
        }
    }

    companion object {
        private const val TAG = "NobookCrash"
        private val TIMESTAMP = SimpleDateFormat("yyyy-MM-dd HH:mm:ss.SSS Z", Locale.US)
    }
}
