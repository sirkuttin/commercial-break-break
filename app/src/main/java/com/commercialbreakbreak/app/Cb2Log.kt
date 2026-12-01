package com.commercialbreakbreak.app

import android.util.Log

/**
 * The app's logging calls: each line goes to Android's log (for adb) and, as it is written, to the
 * report log ([ReportLog]). The report log doesn't read the app's lines back from logcat (which a
 * release build can't do reliably on every device); it gets them here, from the calls themselves.
 */
object Cb2Log {
    fun i(tag: String, message: String): Int {
        ReportLog.record(tag, message, 'I')
        return Log.i(tag, message)
    }

    fun w(tag: String, message: String, error: Throwable? = null): Int {
        ReportLog.record(tag, if (error != null) "$message: $error" else message, 'W')
        return if (error != null) Log.w(tag, message, error) else Log.w(tag, message)
    }

    fun e(tag: String, message: String, error: Throwable? = null): Int {
        ReportLog.record(tag, if (error != null) "$message: $error" else message, 'E')
        return if (error != null) Log.e(tag, message, error) else Log.e(tag, message)
    }
}
