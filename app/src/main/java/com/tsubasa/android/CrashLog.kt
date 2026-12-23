package com.tsubasa.android

import android.content.Context
import java.io.PrintWriter
import java.io.StringWriter

/**
 * Temporary crash diagnostics: keep the last uncaught exception so the next
 * launch can show the exception class and the top frames in the app itself.
 */
object CrashLog {
    private const val PREFS = "crash_log"
    private const val KEY = "last"

    @Volatile
    var last: String? = null
        private set

    fun init(context: Context) {
        val app = context.applicationContext
        val prefs = app.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        last = prefs.getString(KEY, null)
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
            try {
                val sw = StringWriter()
                PrintWriter(sw).use { throwable.printStackTrace(it) }
                prefs.edit().putString(KEY, sw.toString().takeLast(16000)).commit()
            } catch (_: Throwable) {
            }
            if (previous != null) {
                previous.uncaughtException(thread, throwable)
            } else {
                android.os.Process.killProcess(android.os.Process.myPid())
            }
        }
    }

    fun clear(context: Context) {
        last = null
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit().remove(KEY).apply()
    }
}
