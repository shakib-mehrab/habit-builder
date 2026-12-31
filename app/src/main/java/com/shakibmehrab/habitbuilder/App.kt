package com.shakibmehrab.habitbuilder

import android.app.Application
import com.shakibmehrab.habitbuilder.backup.Backup
import com.shakibmehrab.habitbuilder.data.Store
import com.shakibmehrab.habitbuilder.remind.Reminders
import com.shakibmehrab.habitbuilder.update.Updates

class App : Application() {
    override fun onCreate() {
        super.onCreate()
        store = Store(this) {
            reminders.schedule()
            reminders.tidy()
            Widget.refresh(this)
            backup.changed()
        }
        reminders = Reminders(this)
        backup = Backup(this, store)
        updates = Updates(this)
        reminders.schedule()
    }

    companion object {
        lateinit var store: Store
            private set
        lateinit var reminders: Reminders
            private set
        lateinit var backup: Backup
            private set
        lateinit var updates: Updates
            private set
    }
}
