package com.example

import android.app.Application
import com.example.data.reminder.ReminderNotificationHelper
import dagger.hilt.android.HiltAndroidApp

@HiltAndroidApp
class TrueDayApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        ReminderNotificationHelper.ensureNotificationChannel(this)
    }
}
