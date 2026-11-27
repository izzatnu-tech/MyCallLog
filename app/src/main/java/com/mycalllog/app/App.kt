package com.mycalllog.app

import android.app.Application
import com.mycalllog.app.archive.Archive
import com.mycalllog.app.backup.BackupScheduler

class App : Application() {
    override fun onCreate() {
        super.onCreate()
        val p = Prefs.get(this)
        if (p.installTime == 0L) p.installTime = System.currentTimeMillis()
        Archive.schedule(this)
        Archive.observe(this)
        BackupScheduler.reschedule(this)
    }
}
