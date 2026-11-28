package com.example.data.reminder

import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.workDataOf
import com.example.domain.model.CapacityCalculator
import com.example.domain.model.ItemType
import com.example.domain.model.PlannerItem
import java.time.Duration
import java.time.LocalDateTime
import java.time.ZoneId
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class ReminderScheduler @Inject constructor(
    private val workManager: WorkManager
) {

    fun syncReminderForItem(item: PlannerItem): Result<Boolean> {
        return runCatching {
            val workName = uniqueWorkName(item.id)
            val date = item.parsedDueDate
            val time = item.parsedScheduledTime

            if (item.isCompleted || date == null || time == null) {
                workManager.cancelUniqueWork(workName)
                return@runCatching false
            }

            val targetDateTime = LocalDateTime.of(date, time)
            val now = LocalDateTime.now(ZoneId.systemDefault())
            val delayMillis = Duration.between(now, targetDateTime).toMillis()

            if (delayMillis <= 0L) {
                // Time already passed; do not spam past notifications
                workManager.cancelUniqueWork(workName)
                return@runCatching false
            }

            val subtitle = buildString {
                if (item.type == ItemType.EVENT) {
                    append("Fixed Event")
                } else {
                    append(item.type.label)
                }
                if (item.effectiveMinutes > 0) {
                    append(" • ")
                    append(CapacityCalculator.formatDurationCompact(item.effectiveMinutes))
                }
                if (item.notes.isNotBlank()) {
                    append(" — ")
                    append(item.notes.take(80))
                }
            }

            val request = OneTimeWorkRequestBuilder<ReminderWorker>()
                .setInitialDelay(delayMillis, TimeUnit.MILLISECONDS)
                .setInputData(
                    workDataOf(
                        ReminderWorker.KEY_ITEM_ID to item.id,
                        ReminderWorker.KEY_TITLE to item.title,
                        ReminderWorker.KEY_SUBTITLE to subtitle
                    )
                )
                .addTag(TAG_ALL_REMINDERS)
                .build()

            workManager.enqueueUniqueWork(
                workName,
                ExistingWorkPolicy.REPLACE,
                request
            )
            true
        }
    }

    fun cancelReminder(itemId: String) {
        runCatching {
            workManager.cancelUniqueWork(uniqueWorkName(itemId))
        }
    }

    fun cancelAllReminders() {
        runCatching {
            workManager.cancelAllWorkByTag(TAG_ALL_REMINDERS)
        }
    }

    private fun uniqueWorkName(itemId: String): String = "trueday_reminder_$itemId"

    companion object {
        private const val TAG_ALL_REMINDERS = "trueday_reminders_tag"
    }
}
