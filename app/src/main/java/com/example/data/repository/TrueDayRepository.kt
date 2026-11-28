package com.example.data.repository

import com.example.data.backup.TrueDayBackupPayload
import com.example.data.local.PlannerDao
import com.example.data.local.TemplateDao
import com.example.data.local.toDomain
import com.example.data.local.toEntity
import com.example.data.preferences.SettingsDataStore
import com.example.data.reminder.ReminderScheduler
import com.example.domain.model.CapacityCalculator
import com.example.domain.model.DayTemplate
import com.example.domain.model.ItemType
import com.example.domain.model.PlannerItem
import com.example.domain.model.RepeatRule
import com.example.domain.model.SampleTasksFactory
import com.example.domain.model.SubtaskItem
import com.example.domain.model.TemplateItemSpec
import com.example.domain.model.ThemeMode
import com.example.domain.model.UserSettings
import com.example.domain.model.excludingSamples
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
    private val reminderScheduler: ReminderScheduler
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

    suspend fun saveItem(item: PlannerItem) {
        // Repeating items always belong on a scheduled date so they never clutter the Inbox
        val safeDueDateIso = if (item.repeatRule != RepeatRule.NONE && item.dueDateIso == null) {
            LocalDate.now().toString()
        } else {
            item.dueDateIso
        }
        val normalized = item.copy(
            title = item.title.trim(),
            dueDateIso = safeDueDateIso,
            durationMinutes = if (item.type == ItemType.NOTE) 0 else item.durationMinutes.coerceIn(0, 480)
        )
        plannerDao.upsertItem(normalized.toEntity())
        reminderScheduler.syncReminderForItem(normalized)
    }

    suspend fun deleteItem(itemId: String) {
        plannerDao.deleteItemById(itemId)
        reminderScheduler.cancelReminder(itemId)
    }

    suspend fun deleteItems(items: List<PlannerItem>) {
        if (items.isEmpty()) return
        val ids = items.map { it.id }
        plannerDao.deleteItemsByIds(ids)
        ids.forEach { reminderScheduler.cancelReminder(it) }
    }

    suspend fun restoreItems(items: List<PlannerItem>) {
        if (items.isEmpty()) return
        plannerDao.upsertItems(items.map { it.toEntity() })
        items.forEach { reminderScheduler.syncReminderForItem(it) }
    }

    /**
     * Toggles completion. When completing a repeating item for the first time,
     * automatically spawns its next occurrence with reset subtasks.
     * Returns the spawned next occurrence (if any) so Undo can clean it up cleanly.
     */
    suspend fun toggleComplete(item: PlannerItem, today: LocalDate = LocalDate.now()): PlannerItem? {
        val nowCompleted = !item.isCompleted
        val updated = item.copy(
            isCompleted = nowCompleted,
            completedAtEpochMs = if (nowCompleted) System.currentTimeMillis() else null
        )
        plannerDao.upsertItem(updated.toEntity())
        reminderScheduler.syncReminderForItem(updated)

        if (nowCompleted && item.repeatRule != RepeatRule.NONE) {
            val baseDate = item.parsedDueDate ?: today
            val nextDate = CapacityCalculator.nextOccurrenceDate(baseDate, item.repeatRule)
            if (nextDate != null) {
                val spawned = item.copy(
                    id = UUID.randomUUID().toString(),
                    dueDateIso = nextDate.toString(),
                    isCompleted = false,
                    completedAtEpochMs = null,
                    deferredCount = 0,
                    subtasks = item.subtasks.map { it.copy(id = UUID.randomUUID().toString(), isCompleted = false) },
                    createdAtEpochMs = System.currentTimeMillis()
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
    suspend fun deferToTomorrow(item: PlannerItem, today: LocalDate = LocalDate.now()): PlannerItem {
        val tomorrowIso = today.plusDays(1).toString()
        val updated = item.copy(
            dueDateIso = tomorrowIso,
            isPinnedTop3 = false,
            deferredCount = item.deferredCount + 1
        )
        plannerDao.upsertItem(updated.toEntity())
        reminderScheduler.syncReminderForItem(updated)
        return updated
    }

    suspend fun deferManyToTomorrow(items: List<PlannerItem>, today: LocalDate = LocalDate.now()): List<PlannerItem> {
        val tomorrowIso = today.plusDays(1).toString()
        val updated = items.map { item ->
            item.copy(
                dueDateIso = tomorrowIso,
                isPinnedTop3 = false,
                deferredCount = item.deferredCount + 1
            )
        }
        plannerDao.upsertItems(updated.map { it.toEntity() })
        updated.forEach { reminderScheduler.syncReminderForItem(it) }
        return updated
    }

    suspend fun moveItemToDate(item: PlannerItem, targetDate: LocalDate?): PlannerItem {
        val updated = item.copy(
            dueDateIso = targetDate?.toString(),
            isPinnedTop3 = if (targetDate == null) false else item.isPinnedTop3,
            repeatRule = if (targetDate == null) RepeatRule.NONE else item.repeatRule
        )
        plannerDao.upsertItem(updated.toEntity())
        reminderScheduler.syncReminderForItem(updated)
        return updated
    }

    suspend fun toggleSubtask(item: PlannerItem, subtaskId: String) {
        val updatedSubtasks = item.subtasks.map { sub ->
            if (sub.id == subtaskId) sub.copy(isCompleted = !sub.isCompleted) else sub
        }
        saveItem(item.copy(subtasks = updatedSubtasks))
    }

    suspend fun saveTemplateFromItems(name: String, sourceItems: List<PlannerItem>): DayTemplate {
        val realItems = sourceItems.excludingSamples()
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
            createdAtEpochMs = System.currentTimeMillis()
        )
        templateDao.upsertTemplate(template.toEntity())
        return template
    }

    suspend fun applyTemplateToToday(
        template: DayTemplate,
        existingTop3Count: Int,
        today: LocalDate = LocalDate.now()
    ): Int {
        var remainingPinSlots = (3 - existingTop3Count).coerceAtLeast(0)
        val todayIso = today.toString()
        val created = template.items.mapIndexed { idx, spec ->
            val shouldPin = spec.isPinnedTop3 && remainingPinSlots > 0
            if (shouldPin) remainingPinSlots--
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
                createdAtEpochMs = System.currentTimeMillis() + idx
            )
        }
        plannerDao.upsertItems(created.map { it.toEntity() })
        created.forEach { reminderScheduler.syncReminderForItem(it) }
        return created.size
    }

    suspend fun deleteTemplate(templateId: String) {
        templateDao.deleteTemplateById(templateId)
    }

    suspend fun restoreFullBackup(payload: TrueDayBackupPayload) {
        reminderScheduler.cancelAllReminders()
        plannerDao.replaceAll(payload.items.map { it.toEntity() })
        templateDao.replaceAll(payload.templates.map { it.toEntity() })
        settingsDataStore.restoreSettings(payload.settings)
        payload.items.forEach { reminderScheduler.syncReminderForItem(it) }
    }

    suspend fun insertSampleItems(today: LocalDate = LocalDate.now()): List<PlannerItem> {
        val samples = SampleTasksFactory.createSampleItems(today)
        plannerDao.upsertItems(samples.map { it.toEntity() })
        return samples
    }

    suspend fun clearSampleItems(): List<PlannerItem> {
        val existingSamples = plannerDao.getSampleItemsSnapshot().map { it.toDomain() }
        if (existingSamples.isEmpty()) return emptyList()
        plannerDao.deleteSampleItems()
        existingSamples.forEach { reminderScheduler.cancelReminder(it.id) }
        return existingSamples
    }

    // Settings updates
    suspend fun upgradeSettingsIfNeeded() = settingsDataStore.upgradeSettingsIfNeeded()
    suspend fun setAvailableMinutes(minutes: Int) = settingsDataStore.setAvailableMinutes(minutes)
    suspend fun setAvailableMinutesForDay(dayOfWeek: DayOfWeek, minutes: Int) =
        settingsDataStore.setAvailableMinutesForDay(dayOfWeek, minutes)
    suspend fun copyMondayToAllWeekdays() = settingsDataStore.copyMondayToAllWeekdays()
    suspend fun setRealityTaxEnabled(enabled: Boolean) = settingsDataStore.setRealityTaxEnabled(enabled)
    suspend fun setRoughDayModeEnabled(enabled: Boolean) = settingsDataStore.setRoughDayModeEnabled(enabled)
    suspend fun setThemeMode(mode: ThemeMode) = settingsDataStore.setThemeMode(mode)
    suspend fun setBiometricLockEnabled(enabled: Boolean) = settingsDataStore.setBiometricLockEnabled(enabled)
    suspend fun setAppPin(hash: String?, salt: String?) = settingsDataStore.setAppPin(hash, salt)
    suspend fun completeOnboarding(availableMinutes: Int?, todayDayOfWeek: DayOfWeek = LocalDate.now().dayOfWeek) =
        settingsDataStore.completeOnboarding(availableMinutes, todayDayOfWeek)
    suspend fun markOnboardingCompleted() = settingsDataStore.markOnboardingCompleted()
    suspend fun recordSymbolShortcutUse() = settingsDataStore.recordSymbolShortcutUse()
    suspend fun dismissQuickAddHint() = settingsDataStore.dismissQuickAddHint()
}
