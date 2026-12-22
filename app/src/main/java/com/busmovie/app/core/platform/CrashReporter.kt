package com.busmovie.app.core.platform

import android.content.Context
import android.os.Build
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

object CrashReporter {
    private const val CRASH_FILE_NAME = "last_crash.txt"
    private var installed = false

    fun install(context: Context) {
        if (installed) return
        installed = true
        val appContext = context.applicationContext
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
            runCatching {
                val fmt = SimpleDateFormat("yyyy-MM-dd HH:mm:ss 'UTC'", Locale.US).apply {
                    timeZone = TimeZone.getTimeZone("UTC")
                }
                val sb = StringBuilder()
                sb.appendLine("Time: ${fmt.format(Date())}")
                sb.appendLine("Device: ${Build.MANUFACTURER} ${Build.MODEL} (API ${Build.VERSION.SDK_INT})")
                sb.appendLine("Thread: ${thread.name}")
                var cur: Throwable? = throwable
                var depth = 0
                while (cur != null && depth < 3) {
                    val prefix = if (depth == 0) "Exception" else "Caused by"
                    sb.appendLine("$prefix: ${cur.javaClass.name}: ${cur.message.orEmpty()}")
                    cur.stackTrace.take(8).forEach { el ->
                        sb.appendLine("  at $el")
                    }
                    cur = cur.cause
                    depth++
                }
                File(appContext.filesDir, CRASH_FILE_NAME).writeText(sb.toString().trim())
            }
            previous?.uncaughtException(thread, throwable)
        }
    }

    fun readLastCrash(context: Context): String? = runCatching {
        val file = File(context.applicationContext.filesDir, CRASH_FILE_NAME)
        if (file.exists()) file.readText().trim().takeIf { it.isNotEmpty() } else null
    }.getOrNull()

    fun clearLastCrash(context: Context) {
        runCatching {
            File(context.applicationContext.filesDir, CRASH_FILE_NAME).delete()
        }
    }
}
