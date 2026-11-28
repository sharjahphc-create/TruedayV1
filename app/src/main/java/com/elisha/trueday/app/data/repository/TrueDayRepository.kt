package com.elisha.trueday.app.data.repository

import com.elisha.trueday.app.data.backup.TrueDayBackupPayload
import com.elisha.trueday.app.data.local.PlannerDao
import com.elisha.trueday.app.data.local.TemplateDao
import com.elisha.trueday.app.data.local.TrueDayDatabase
import com.elisha.trueday.app.data.local.toDomain
import com.elisha.trueday.app.data.local.toEntity
import com.elisha.trueday.app.data.preferences.SettingsDataStore
import com.elisha.trueday.app.data.reminder.ReminderScheduler
import com.elisha.trueday.app.domain.model.CapacityCalculator
import com.elisha.trueday.app.domain.model.DayTemplate
import com.elisha.trueday.app.domain.model.ItemType
import com.elisha.trueday.app.domain.model.PlannerItem
import com.elisha.trueday.app.domain.model.RepeatRule
import com.elisha.trueday.app.domain.model.SampleTasksFactory
import com.elisha.trueday.app.domain.model.SubtaskItem
import com.elisha.trueday.app.domain.model.TemplateItemSpec
import com.elisha.trueday.app.domain.model.ThemeMode
import com.elisha.trueday.app.domain.model.UserSettings
import com.elisha.trueday.app.domain.model.excludingDeleted
import com.elisha.trueday.app.domain.model.excludingSamples
import com.elisha.trueday.app.domain.time.TrueDayClock
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.time.DayOfWeek
import java.time.LocalDate
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class TrueDayRepository @Inject constructor(
    private val plannerDao: PlannerDao,
    private val templateDao: TemplateDao,
    private val settingsDataStore: SettingsDataStore,
    private val reminderScheduler: ReminderScheduler,
    private val clock: TrueDayClock
) {

    val allItemsFlow: Flow<List<PlannerItem>> =
        plannerDao.observeAllItems().map { list -> list.map { it.toDomain() } }

    val unscheduledInboxFlow: Flow<List<PlannerItem>> =
        plannerDao.observeUnscheduledInboxItems().map { list -> list.map { it.toDomain() } }

    val allTemplatesFlow: Flow<List<DayTemplate>> =
        templateDao.observeAllTemplates().map { list -> list.map { it.toDomain() } }

    val settingsFlow: Flow<UserSettings> = settingsDataStore.settingsFlow

    suspend fun getAllItemsSnapshot(): List<PlannerItem> =
        plannerDao.getAllItemsSnapshot().map { it.toDomain() }

    suspend fun getAllTemplatesSnapshot(): List<DayTemplate> =
        templateDao.getAllTemplatesSnapshot().map { it.toDomain() }

    suspend fun getSettingsSnapshot(): UserSettings = settingsDataStore.getSnapshot()

    private suspend fun logicalToday(): LocalDate =
        clock.currentLogicalDate(settingsDataStore.getSnapshot().effectiveDayStartHour)

    suspend fun saveItem(item: PlannerItem, nowEpochMs: Long = clock.nowEpochMs()) {
        // Repeating items always belong on a scheduled date so they never clutter the Inbox
        val safeDueDateIso = if (item.repeatRule != RepeatRule.NONE && item.dueDateIso == null) {
            logicalToday().toString()
        } else {
            item.dueDateIso
        }
        val safeCreated = if (item.createdAtEpochMs > 0L) item.createdAtEpochMs else nowEpochMs
        val normalized = item.copy(
            title = item.title.trim(),
            dueDateIso = safeDueDateIso,
            durationMinutes = if (item.type == ItemType.NOTE) 0 else item.durationMinutes.coerceIn(0, 480),
            createdAtEpochMs = safeCreated,
            lastModifiedEpochMs = nowEpochMs,
            isDeleted = false
        )
        plannerDao.upsertItem(normalized.toEntity())
        reminderScheduler.syncReminderForItem(normalized)
    }

    suspend fun deleteItem(itemId: String, nowEpochMs: Long = clock.nowEpochMs()) {
        plannerDao.softDeleteItemById(itemId, nowEpochMs)
        reminderScheduler.cancelReminder(itemId)
    }

    suspend fun deleteItems(items: List<PlannerItem>, nowEpochMs: Long = clock.nowEpochMs()) {
        if (items.isEmpty()) return
        val ids = items.map { it.id }
        plannerDao.softDeleteItemsByIds(ids, nowEpochMs)
        ids.forEach { reminderScheduler.cancelReminder(it) }
    }

    suspend fun restoreItems(items: List<PlannerItem>, nowEpochMs: Long = clock.nowEpochMs()) {
        if (items.isEmpty()) return
        val restored = items.map { item ->
            item.copy(
                isDeleted = false,
                lastModifiedEpochMs = nowEpochMs
            )
        }
        plannerDao.upsertItems(restored.map { it.toEntity() })
        restored.forEach { reminderScheduler.syncReminderForItem(it) }
    }

    /**
     * Toggles completion. When completing a repeating item for the first time,
     * automatically spawns its next occurrence with reset subtasks.
     * Returns the spawned next occurrence (if any) so Undo can clean it up cleanly.
     */
    suspend fun toggleComplete(
        item: PlannerItem,
        today: LocalDate? = null,
        nowEpochMs: Long = clock.nowEpochMs()
    ): PlannerItem? {
        val effectiveToday = today ?: logicalToday()
        val nowCompleted = !item.isCompleted
        val updated = item.copy(
            isCompleted = nowCompleted,
            completedAtEpochMs = if (nowCompleted) nowEpochMs else null,
            estimateAtCompletionMinutes = if (nowCompleted) item.effectiveMinutes else null,
            lastModifiedEpochMs = nowEpochMs,
            isDeleted = false
        )
        plannerDao.upsertItem(updated.toEntity())
        reminderScheduler.syncReminderForItem(updated)

        if (nowCompleted && item.repeatRule != RepeatRule.NONE) {
            val baseDate = item.parsedDueDate ?: effectiveToday
            val nextDate = CapacityCalculator.nextOccurrenceDate(baseDate, item.repeatRule)
            if (nextDate != null) {
                val spawned = item.copy(
                    id = UUID.randomUUID().toString(),
                    dueDateIso = nextDate.toString(),
                    isCompleted = false,
                    completedAtEpochMs = null,
                    deferredCount = 0,
                    subtasks = item.subtasks.map { it.copy(id = UUID.randomUUID().toString(), isCompleted = false) },
                    createdAtEpochMs = nowEpochMs,
                    lastModifiedEpochMs = nowEpochMs,
                    isDeleted = false,
                    actualDurationMinutes = null,
                    estimateAtCompletionMinutes = null
                )
                plannerDao.upsertItem(spawned.toEntity())
                reminderScheduler.syncReminderForItem(spawned)
                return spawned
            }
        }
        return null
    }

    /**
     * Moves a task to tomorrow and increments its deferred counter (↻).
     * Returns the updated item so the ViewModel can trigger the 3+ deferrals prompt.
     */
    suspend fun deferToTomorrow(
        item: PlannerItem,
        today: LocalDate? = null,
        nowEpochMs: Long = clock.nowEpochMs()
    ): PlannerItem {
        val effectiveToday = today ?: logicalToday()
        val tomorrowIso = effectiveToday.plusDays(1).toString()
        val updated = item.copy(
            dueDateIso = tomorrowIso,
            isPinnedTop3 = false,
            deferredCount = item.deferredCount + 1,
            lastModifiedEpochMs = nowEpochMs,
            isDeleted = false
        )
        plannerDao.upsertItem(updated.toEntity())
        reminderScheduler.syncReminderForItem(updated)
        return updated
    }

    suspend fun deferManyToTomorrow(
        items: List<PlannerItem>,
        today: LocalDate? = null,
        nowEpochMs: Long = clock.nowEpochMs()
    ): List<PlannerItem> {
        val effectiveToday = today ?: logicalToday()
        val tomorrowIso = effectiveToday.plusDays(1).toString()
        val updated = items.map { item ->
            item.copy(
                dueDateIso = tomorrowIso,
                isPinnedTop3 = false,
                deferredCount = item.deferredCount + 1,
                lastModifiedEpochMs = nowEpochMs,
                isDeleted = false
            )
        }
        plannerDao.upsertItems(updated.map { it.toEntity() })
        updated.forEach { reminderScheduler.syncReminderForItem(it) }
        return updated
    }

    suspend fun moveItemToDate(
        item: PlannerItem,
        targetDate: LocalDate?,
        nowEpochMs: Long = clock.nowEpochMs()
    ): PlannerItem {
        val updated = item.copy(
            dueDateIso = targetDate?.toString(),
            isPinnedTop3 = if (targetDate == null) false else item.isPinnedTop3,
            repeatRule = if (targetDate == null) RepeatRule.NONE else item.repeatRule,
            lastModifiedEpochMs = nowEpochMs,
            isDeleted = false
        )
        plannerDao.upsertItem(updated.toEntity())
        reminderScheduler.syncReminderForItem(updated)
        return updated
    }

    suspend fun toggleSubtask(
        item: PlannerItem,
        subtaskId: String,
        nowEpochMs: Long = clock.nowEpochMs()
    ) {
        val updatedSubtasks = item.subtasks.map { sub ->
            if (sub.id == subtaskId) sub.copy(isCompleted = !sub.isCompleted) else sub
        }
        saveItem(item.copy(subtasks = updatedSubtasks), nowEpochMs = nowEpochMs)
    }

    suspend fun saveTemplateFromItems(
        name: String,
        sourceItems: List<PlannerItem>,
        nowEpochMs: Long = clock.nowEpochMs()
    ): DayTemplate {
        val realItems = sourceItems.excludingDeleted().excludingSamples()
        val template = DayTemplate(
            id = UUID.randomUUID().toString(),
            name = name.trim(),
            items = realItems.map { item ->
                TemplateItemSpec(
                    title = item.title,
                    notes = item.notes,
                    type = item.type,
                    scheduledTimeIso = item.scheduledTimeIso,
                    priority = item.priority,
                    durationMinutes = item.effectiveMinutes,
                    subtasks = item.subtasks.map { it.title },
                    repeatRule = item.repeatRule,
                    isPinnedTop3 = item.isPinnedTop3
                )
            },
            createdAtEpochMs = nowEpochMs,
            lastModifiedEpochMs = nowEpochMs,
            isDeleted = false
        )
        templateDao.upsertTemplate(template.toEntity())
        return template
    }

    suspend fun applyTemplateToToday(
        template: DayTemplate,
        existingTop3Count: Int,
        today: LocalDate? = null,
        nowEpochMs: Long = clock.nowEpochMs()
    ): Int {
        val effectiveToday = today ?: logicalToday()
        var remainingPinSlots = (3 - existingTop3Count).coerceAtLeast(0)
        val todayIso = effectiveToday.toString()
        val created = template.items.mapIndexed { idx, spec ->
            val shouldPin = spec.isPinnedTop3 && remainingPinSlots > 0
            if (shouldPin) remainingPinSlots--
            val stamp = nowEpochMs + idx
            PlannerItem(
                id = UUID.randomUUID().toString(),
                title = spec.title,
                notes = spec.notes,
                type = spec.type,
                dueDateIso = todayIso,
                scheduledTimeIso = spec.scheduledTimeIso,
                priority = spec.priority,
                durationMinutes = if (spec.type == ItemType.NOTE) 0 else spec.durationMinutes.coerceIn(1, 480),
                subtasks = spec.subtasks.map { SubtaskItem(title = it) },
                repeatRule = spec.repeatRule,
                isPinnedTop3 = shouldPin,
                isCompleted = false,
                deferredCount = 0,
                createdAtEpochMs = stamp,
                lastModifiedEpochMs = stamp,
                isDeleted = false,
                isEstimateUserSet = true
            )
        }
        plannerDao.upsertItems(created.map { it.toEntity() })
        created.forEach { reminderScheduler.syncReminderForItem(it) }
        return created.size
    }

    suspend fun deleteTemplate(templateId: String, nowEpochMs: Long = clock.nowEpochMs()) {
        templateDao.softDeleteTemplateById(templateId, nowEpochMs)
    }

    suspend fun restoreTemplate(template: DayTemplate, nowEpochMs: Long = clock.nowEpochMs()) {
        templateDao.upsertTemplate(
            template.copy(
                isDeleted = false,
                lastModifiedEpochMs = nowEpochMs
            ).toEntity()
        )
    }

    suspend fun restoreFullBackup(payload: TrueDayBackupPayload) {
        reminderScheduler.cancelAllReminders()
        plannerDao.replaceAll(payload.items.map { it.toEntity() })
        templateDao.replaceAll(payload.templates.map { it.toEntity() })
        settingsDataStore.restoreSettings(payload.settings)
        payload.items.filterNot { it.isDeleted }.forEach { reminderScheduler.syncReminderForItem(it) }
    }

    suspend fun insertSampleItems(
        today: LocalDate? = null,
        nowEpochMs: Long = clock.nowEpochMs()
    ): List<PlannerItem> {
        val effectiveToday = today ?: logicalToday()
        val samples = SampleTasksFactory.createSampleItems(effectiveToday, nowEpochMs)
        plannerDao.upsertItems(samples.map { it.toEntity() })
        return samples
    }

    suspend fun clearSampleItems(nowEpochMs: Long = clock.nowEpochMs()): List<PlannerItem> {
        val existingSamples = plannerDao.getSampleItemsSnapshot().map { it.toDomain() }
        if (existingSamples.isEmpty()) return emptyList()
        plannerDao.softDeleteSampleItems(nowEpochMs)
        existingSamples.forEach { reminderScheduler.cancelReminder(it.id) }
        return existingSamples
    }

    /**
     * Safely removes items and templates that have been soft-deleted for more than 30 days.
     * Never touches active items or recently deleted items.
     */
    suspend fun purgeExpiredDeletedData(nowEpochMs: Long = clock.nowEpochMs()): Pair<Int, Int> {
        val cutoffEpochMs = nowEpochMs - TrueDayDatabase.SOFT_DELETE_RETENTION_MS
        val purgedItems = plannerDao.purgeSoftDeletedOlderThan(cutoffEpochMs)
        val purgedTemplates = templateDao.purgeSoftDeletedOlderThan(cutoffEpochMs)
        return purgedItems to purgedTemplates
    }

    suspend fun rescheduleAllReminders(): Int {
        val activeItems = getAllItemsSnapshot()
        return reminderScheduler.rescheduleAllActiveReminders(activeItems)
    }

    // Settings updates
    suspend fun upgradeSettingsIfNeeded() = settingsDataStore.upgradeSettingsIfNeeded()
    suspend fun setAvailableMinutes(minutes: Int) = settingsDataStore.setAvailableMinutes(minutes)
    suspend fun setAvailableMinutesForDay(dayOfWeek: DayOfWeek, minutes: Int) =
        settingsDataStore.setAvailableMinutesForDay(dayOfWeek, minutes)
    suspend fun copyMondayToAllWeekdays() = settingsDataStore.copyMondayToAllWeekdays()
    suspend fun setDayStartHour(hour: Int) = settingsDataStore.setDayStartHour(hour)
    suspend fun setRealityTaxEnabled(enabled: Boolean) = settingsDataStore.setRealityTaxEnabled(enabled)
    suspend fun setRoughDayModeEnabled(enabled: Boolean) = settingsDataStore.setRoughDayModeEnabled(enabled)
    suspend fun setThemeMode(mode: ThemeMode) = settingsDataStore.setThemeMode(mode)
    suspend fun setBiometricLockEnabled(enabled: Boolean) = settingsDataStore.setBiometricLockEnabled(enabled)
    suspend fun setAppPin(hash: String?, salt: String?) = settingsDataStore.setAppPin(hash, salt)
    suspend fun completeOnboarding(availableMinutes: Int?, todayDayOfWeek: DayOfWeek? = null) {
        val dayOfWeek = todayDayOfWeek ?: logicalToday().dayOfWeek
        settingsDataStore.completeOnboarding(availableMinutes, dayOfWeek)
    }
    suspend fun markOnboardingCompleted() = settingsDataStore.markOnboardingCompleted()
    suspend fun recordSymbolShortcutUse() = settingsDataStore.recordSymbolShortcutUse()
    suspend fun dismissQuickAddHint() = settingsDataStore.dismissQuickAddHint()
}
