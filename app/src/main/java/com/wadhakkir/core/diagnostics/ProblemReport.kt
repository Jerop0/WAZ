package com.wadhakkir.core.diagnostics

import android.app.ActivityManager
import android.app.ApplicationExitInfo
import android.content.Context
import android.os.Build
import com.wadhakkir.BuildConfig
import java.io.File
import java.io.IOException
import java.time.Instant
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter

/**
 * The last problem of the app, kept on this phone only, for «انسخ تقرير المشكلة» in the settings. It is never sent by itself and never in a
 * backup. It holds the version, the phone's model and the names of the code that failed; the message of an error is left out, because it
 * could hold what the person wrote.
 */
object ProblemReport {
    private const val LAST_CRASH = "last_crash.txt"
    private const val LAST_FAILURE = "last_failure.txt"
    private const val MOST_FRAMES = 40
    private const val MOST_CAUSES = 4
    @Volatile private var folder: File? = null

    /** Called first of all when the app starts. Android's own handling of a crash goes on as before. */
    fun install(context: Context) {
        folder = context.noBackupFilesDir
        val before = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, error ->
            write(LAST_CRASH, "توقّف التطبيق", thread.name, error)
            before?.uncaughtException(thread, error)
        }
    }

    /** Something failed and the app went on. */
    fun caught(what: String, error: Throwable) = write(LAST_FAILURE, "خطأ لم يوقف التطبيق: $what", Thread.currentThread().name, error)

    private fun write(file: String, title: String, thread: String, error: Throwable) {
        val where = folder ?: return
        try {
            File(where, file).writeText("$title\n${time(System.currentTimeMillis())}\n${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})\n$thread\n${describe(error)}")
        } catch (_: IOException) {
            // A full phone: then there is no report, and nothing else may fail because of it.
        }
    }

    private fun time(ms: Long): String = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm 'UTC'", java.util.Locale.ROOT).withZone(ZoneOffset.UTC).format(Instant.ofEpochMilli(ms))

    /** The kinds of the errors and the places in the code, without their messages. Pure. */
    fun describe(error: Throwable): String = buildString {
        var now: Throwable? = error
        var n = 0
        while (now != null && n < MOST_CAUSES) {
            append(if (n == 0) "" else "caused by ").append(now.javaClass.name).append('\n')
            now.stackTrace.take(MOST_FRAMES).forEach { append("  at ").append(it.className).append('.').append(it.methodName).append(':').append(it.lineNumber).append('\n') }
            now = now.cause?.takeIf { it !== now }
            n++
        }
    }

    /** What «انسخ تقرير المشكلة» copies. Null when no problem is known. */
    fun text(context: Context): String? {
        val kept = listOf(LAST_CRASH, LAST_FAILURE).mapNotNull { name -> File(context.noBackupFilesDir, name).takeIf { it.isFile }?.let { f -> try { f.readText() } catch (_: IOException) { null } } }
        val parts = kept + listOfNotNull(lastExit(context))
        if (parts.isEmpty()) return null
        return (listOf("WaZaker ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE}) · Android ${Build.VERSION.RELEASE} (${Build.VERSION.SDK_INT}) · ${Build.MANUFACTURER} ${Build.MODEL}") + parts).joinToString("\n\n")
    }

    /** Android remembers why it ended the app: also when it did not answer, which the app itself cannot see. */
    private fun lastExit(context: Context): String? {
        if (Build.VERSION.SDK_INT < 30) return null
        val names = mapOf(ApplicationExitInfo.REASON_ANR to "لم يستجب التطبيق (ANR)", ApplicationExitInfo.REASON_CRASH to "توقّف التطبيق", ApplicationExitInfo.REASON_CRASH_NATIVE to "توقّف التطبيق (native)")
        val exits = context.getSystemService(ActivityManager::class.java)?.getHistoricalProcessExitReasons(context.packageName, 0, 10).orEmpty()
        return exits.firstOrNull { it.reason in names }?.let { "${names[it.reason]}\n${time(it.timestamp)}" }
    }
}
