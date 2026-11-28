package com.elisha.trueday.app.data.reminder

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters

class ReminderWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val itemId = inputData.getString(KEY_ITEM_ID).orEmpty()
        val title = inputData.getString(KEY_TITLE).orEmpty()
        val subtitle = inputData.getString(KEY_SUBTITLE).orEmpty()

        if (title.isBlank()) return Result.success()

        // Gracefully succeeds even if user later revoked POST_NOTIFICATIONS
        ReminderNotificationHelper.showReminderNotification(
            context = applicationContext,
            itemId = itemId.ifBlank { title },
            title = title,
            subtitle = subtitle
        )
        return Result.success()
    }

    companion object {
        const val KEY_ITEM_ID = "item_id"
        const val KEY_TITLE = "title"
        const val KEY_SUBTITLE = "subtitle"
    }
}
