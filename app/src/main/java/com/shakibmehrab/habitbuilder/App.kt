package com.shakibmehrab.habitbuilder

import android.app.Application
import com.shakibmehrab.habitbuilder.data.Store
import com.shakibmehrab.habitbuilder.remind.Reminders

class App : Application() {
    override fun onCreate() {
        super.onCreate()
        store = Store(this) {
            reminders.schedule()
            reminders.tidy()
        }
        reminders = Reminders(this)
        reminders.schedule()
    }

    companion object {
        lateinit var store: Store
            private set
        lateinit var reminders: Reminders
            private set
    }
}
