package com.elisha.trueday.app.data.reminder

import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.workDataOf
import com.elisha.trueday.app.domain.model.CapacityCalculator
import com.elisha.trueday.app.domain.model.ItemType
import com.elisha.trueday.app.domain.model.PlannerItem
import com.elisha.trueday.app.domain.time.TrueDayClock
import java.time.Duration
import java.time.ZonedDateTime
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class ReminderScheduler @Inject constructor(
    private val workManager: WorkManager,
    private val clock: TrueDayClock
) {

    fun syncReminderForItem(item: PlannerItem): Result<Boolean> {
        return runCatching {
            val workName = uniqueWorkName(item.id)
            val delayMillis = computeReminderDelayMillis(item, clock)

            if (delayMillis == null) {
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

    /**
     * Cancels stale queued reminder work and re-enqueues fresh WorkManager delays
     * for every active, non-deleted, future-scheduled item using the current clock and time zone.
     */
    fun rescheduleAllActiveReminders(items: List<PlannerItem>): Int {
        cancelAllReminders()
        var scheduledCount = 0
        items.forEach { item ->
            if (!item.isDeleted && !item.isCompleted && item.parsedDueDate != null && item.parsedScheduledTime != null) {
                val scheduled = syncReminderForItem(item).getOrDefault(false)
                if (scheduled) scheduledCount++
            }
        }
        return scheduledCount
    }

    private fun uniqueWorkName(itemId: String): String = "trueday_reminder_$itemId"

    companion object {
        private const val TAG_ALL_REMINDERS = "trueday_reminders_tag"

        /**
         * Calculates exact elapsed milliseconds until [item]'s reminder time in [clock]'s active
         * time zone (accurately accounting for DST transitions). Returns null if the item is
         * deleted, completed, unscheduled, or already in the past.
         */
        fun computeReminderDelayMillis(item: PlannerItem, clock: TrueDayClock): Long? {
            val date = item.parsedDueDate
            val time = item.parsedScheduledTime
            if (item.isDeleted || item.isCompleted || date == null || time == null) {
                return null
            }
            val nowZoned = clock.nowZoned()
            val targetZoned = ZonedDateTime.of(date, time, clock.zoneId())
            val delayMillis = Duration.between(nowZoned, targetZoned).toMillis()
            return if (delayMillis > 0L) delayMillis else null
        }
    }
}
