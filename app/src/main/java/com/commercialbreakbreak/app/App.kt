package com.commercialbreakbreak.app

import android.app.Application

/** The app's process: keeps the report log ([ReportLog]) and a crash's trace ([CrashReport]) from the start. */
class App : Application() {
    override fun onCreate() {
        super.onCreate()
        CrashReport.install(this)
        ReportLog.start(this)
        // Services added since the last run join the user's choice (see ServiceChoice.noteNewServices).
        runCatching { ServiceChoice.noteNewServices(this) }
    }
}
