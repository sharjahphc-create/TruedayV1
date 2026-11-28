package com.elisha.trueday.app

import android.app.Application
import com.elisha.trueday.app.data.reminder.ReminderNotificationHelper
import dagger.hilt.android.HiltAndroidApp

@HiltAndroidApp
class TrueDayApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        ReminderNotificationHelper.ensureNotificationChannel(this)
    }
}
