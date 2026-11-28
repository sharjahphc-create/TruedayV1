package com.elisha.trueday.app.ui.viewmodel

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.elisha.trueday.app.data.backup.BackupManager
import com.elisha.trueday.app.data.pdf.DaySheetPdfGenerator
import com.elisha.trueday.app.data.repository.TrueDayRepository
import com.elisha.trueday.app.domain.model.CapacityCalculator
import com.elisha.trueday.app.domain.model.DayCapacityMetrics
import com.elisha.trueday.app.domain.model.DaySummary
import com.elisha.trueday.app.domain.model.DayTemplate
import com.elisha.trueday.app.domain.model.DeferredReflectionPolicy
import com.elisha.trueday.app.domain.model.ItemType
import com.elisha.trueday.app.domain.model.OnboardingPolicy
import com.elisha.trueday.app.domain.model.PlannerItem
import com.elisha.trueday.app.domain.model.Priority
import com.elisha.trueday.app.domain.model.RepeatRule
import com.elisha.trueday.app.domain.model.ThemeMode
import com.elisha.trueday.app.domain.model.UserSettings
import com.elisha.trueday.app.domain.model.WeekdayCapacity
import com.elisha.trueday.app.domain.model.excludingSamples
import com.elisha.trueday.app.domain.parser.ParsedQuickAdd
import com.elisha.trueday.app.domain.time.DayBoundaryPolicy
import com.elisha.trueday.app.domain.time.TrueDayClock
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.util.Locale
import java.util.UUID
import javax.inject.Inject

data class OneInOneOutPrompt(
    val incomingItem: PlannerItem,
    val isMoveFromExisting: Boolean,
    val swapCandidates: List<PlannerItem>
)

data class EditorSheetState(
    val item: PlannerItem,
    val isNew: Boolean,
    val focusSubtasks: Boolean = false
)

data class SnackbarMessage(
    val message: String,
    val actionLabel: String? = null,
    val onAction: (() -> Unit)? = null
)

private data class ModalState(
    val oneInOneOut: OneInOneOutPrompt? = null,
    val balanceSuggestions: List<PlannerItem>? = null,
    val deferredReflectionItem: PlannerItem? = null,
    val editorSheet: EditorSheetState? = null,
    val importErrorDialog: String? = null,
    val showSaveTemplateDialog: Boolean = false,
    val showApplyTemplateSheet: Boolean = false,
    val isExportingOrImporting: Boolean = false,
    val isReplayingOnboarding: Boolean = false
)

private data class PlannerDataBundle(
    val allItems: List<PlannerItem>,
    val inboxItems: List<PlannerItem>,
    val templates: List<DayTemplate>
)

data class TrueDayUiState(
    val isSettingsLoaded: Boolean = false,
    val showOnboarding: Boolean = false,
    val isReplayingOnboarding: Boolean = false,
    val sampleItemCount: Int = 0,
    val todayDate: LocalDate = LocalDate.ofEpochDay(0),
    val selectedDate: LocalDate = LocalDate.ofEpochDay(0),
    val horizonSummaries: List<DaySummary> = emptyList(),
    val settings: UserSettings = UserSettings(weekdayCapacity = WeekdayCapacity.default()),
    val capacity: DayCapacityMetrics = CapacityCalculator.calculate(
        todayItems = emptyList(),
        settings = UserSettings(weekdayCapacity = WeekdayCapacity.default()),
        date = LocalDate.ofEpochDay(0)
    ),
    val todayItems: List<PlannerItem> = emptyList(),
    val top3Items: List<PlannerItem> = emptyList(),
    val inboxItems: List<PlannerItem> = emptyList(),
    val upcomingItems: List<PlannerItem> = emptyList(),
    val templates: List<DayTemplate> = emptyList(),
    val oneInOneOut: OneInOneOutPrompt? = null,
    val balanceSuggestions: List<PlannerItem>? = null,
    val deferredReflectionItem: PlannerItem? = null,
    val editorSheet: EditorSheetState? = null,
    val importErrorDialog: String? = null,
    val showSaveTemplateDialog: Boolean = false,
    val showApplyTemplateSheet: Boolean = false,
    val isExportingOrImporting: Boolean = false
) {
    val isViewingToday: Boolean
        get() = selectedDate == todayDate

    val hasSampleItems: Boolean
        get() = sampleItemCount > 0
}

@HiltViewModel
class TrueDayViewModel @Inject constructor(
    private val repository: TrueDayRepository,
    private val backupManager: BackupManager,
    private val pdfGenerator: DaySheetPdfGenerator,
    private val clock: TrueDayClock
) : ViewModel() {

    @Volatile
    private var activeDayStartHour: Int = TrueDayClock.DEFAULT_DAY_START_HOUR

    private val _logicalToday = MutableStateFlow(
        clock.currentLogicalDate(TrueDayClock.DEFAULT_DAY_START_HOUR)
    )
    private val _selectedDate = MutableStateFlow(_logicalToday.value)
    val selectedDate: StateFlow<LocalDate> = _selectedDate.asStateFlow()

    init {
        viewModelScope.launch {
            repository.upgradeSettingsIfNeeded()
            repository.purgeExpiredDeletedData()
            repository.rescheduleAllReminders()
            // Safeguard: existing users who already have tasks or templates never see onboarding
            val currentSettings = repository.getSettingsSnapshot()
            activeDayStartHour = currentSettings.effectiveDayStartHour
            refreshTodayIfNeeded(activeDayStartHour)
            if (!currentSettings.hasCompletedOnboarding) {
                val hasExistingData = repository.getAllItemsSnapshot().isNotEmpty() ||
                    repository.getAllTemplatesSnapshot().isNotEmpty()
                if (hasExistingData) {
                    repository.markOnboardingCompleted()
                }
            }
        }

        // Automatically refresh logical "Today" while the app remains open across the day boundary
        viewModelScope.launch {
            repository.settingsFlow
                .map { it.effectiveDayStartHour }
                .distinctUntilChanged()
                .collectLatest { dayStartHour ->
                    activeDayStartHour = dayStartHour
                    refreshTodayIfNeeded(dayStartHour)
                    while (true) {
                        val msToBoundary = clock.millisUntilNextDayBoundary(dayStartHour)
                        val sleepMs = minOf(msToBoundary + 250L, 60_000L)
                        delay(sleepMs)
                        refreshTodayIfNeeded(dayStartHour)
                    }
                }
        }
    }

    private val modalState = MutableStateFlow(ModalState())
    private val _snackbarEvents = MutableSharedFlow<SnackbarMessage>(extraBufferCapacity = 8)
    val snackbarEvents: SharedFlow<SnackbarMessage> = _snackbarEvents.asSharedFlow()

    private val dataBundleFlow = combine(
        repository.allItemsFlow,
        repository.unscheduledInboxFlow,
        repository.allTemplatesFlow
    ) { allItems, unscheduledInbox, templates ->
        PlannerDataBundle(
            allItems = allItems,
            inboxItems = unscheduledInbox,
            templates = templates
        )
    }

    val uiState: StateFlow<TrueDayUiState> = combine(
        dataBundleFlow,
        repository.settingsFlow,
        modalState,
        _selectedDate,
        _logicalToday
    ) { bundle, settings, modals, activeDate, logicalToday ->
        val today = logicalToday
        val allItems = bundle.allItems

        val selectedDayItems = CapacityCalculator.itemsForDate(
            allItems = allItems,
            targetDate = activeDate,
            todayDate = today
        ).sortedWith(
            compareBy<PlannerItem>(
                { it.isCompleted },
                { !it.isPinnedTop3 },
                { it.priority.sortRank },
                { it.parsedScheduledTime?.toSecondOfDay() ?: Int.MAX_VALUE },
                { it.createdAtEpochMs }
            )
        )

        // Strictly sourced from Room's observeUnscheduledInboxItems()
        // (dueDateIso IS NULL AND isCompleted = 0 AND repeatRule = 'NONE')
        val inboxItems = bundle.inboxItems.sortedWith(
            compareBy<PlannerItem>(
                { it.priority.sortRank },
                { -it.createdAtEpochMs }
            )
        )

        val upcomingItems = allItems
            .filter { item ->
                val date = item.parsedDueDate
                date != null && date.isAfter(activeDate)
            }
            .sortedWith(
                compareBy<PlannerItem>(
                    { it.parsedDueDate?.toEpochDay() ?: Long.MAX_VALUE },
                    { it.priority.sortRank },
                    { it.createdAtEpochMs }
                )
            )

        val horizonSummaries = CapacityCalculator.calculateHorizonSummaries(
            allItems = allItems,
            selectedDate = activeDate,
            todayDate = today,
            settings = settings
        )

        val top3 = selectedDayItems.filter { it.isPinnedTop3 }.take(3)
        val capacity = CapacityCalculator.calculate(
            todayItems = selectedDayItems,
            settings = settings,
            date = activeDate
        )

        val sampleCount = allItems.count { it.isSample }
        val shouldShowOnboarding = OnboardingPolicy.shouldShowOnboarding(
            hasCompletedOnboarding = settings.hasCompletedOnboarding,
            existingItemCount = allItems.size,
            existingTemplateCount = bundle.templates.size,
            isReplayRequested = modals.isReplayingOnboarding
        )

        TrueDayUiState(
            isSettingsLoaded = true,
            showOnboarding = shouldShowOnboarding,
            isReplayingOnboarding = modals.isReplayingOnboarding,
            sampleItemCount = sampleCount,
            todayDate = today,
            selectedDate = activeDate,
            horizonSummaries = horizonSummaries,
            settings = settings,
            capacity = capacity,
            todayItems = selectedDayItems,
            top3Items = top3,
            inboxItems = inboxItems,
            upcomingItems = upcomingItems,
            templates = bundle.templates,
            oneInOneOut = modals.oneInOneOut,
            balanceSuggestions = modals.balanceSuggestions,
            deferredReflectionItem = modals.deferredReflectionItem,
            editorSheet = modals.editorSheet,
            importErrorDialog = modals.importErrorDialog,
            showSaveTemplateDialog = modals.showSaveTemplateDialog,
            showApplyTemplateSheet = modals.showApplyTemplateSheet,
            isExportingOrImporting = modals.isExportingOrImporting
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = TrueDayUiState(
            todayDate = _logicalToday.value,
            selectedDate = _selectedDate.value,
            capacity = CapacityCalculator.calculate(
                todayItems = emptyList(),
                settings = UserSettings(weekdayCapacity = WeekdayCapacity.default()),
                date = _selectedDate.value
            )
        )
    )

    // --- 7-Day Horizon, Clock & Date Navigation ---

    fun currentLocalTime(): LocalTime = clock.nowLocalTime()

    fun rescheduleAllReminders() {
        viewModelScope.launch {
            repository.rescheduleAllReminders()
        }
    }

    fun refreshTodayIfNeeded(dayStartHourOverride: Int? = null) {
        val startHour = dayStartHourOverride ?: activeDayStartHour
        val previousToday = _logicalToday.value
        val updatedToday = clock.currentLogicalDate(startHour)
        if (updatedToday != previousToday) {
            _logicalToday.value = updatedToday
            _selectedDate.value = DayBoundaryPolicy.reconcileSelectedDate(
                currentSelectedDate = _selectedDate.value,
                previousTodayDate = previousToday,
                newTodayDate = updatedToday
            )
        }
    }

    fun selectDate(date: LocalDate) {
        _selectedDate.value = date
    }

    fun jumpToToday() {
        refreshTodayIfNeeded()
        _selectedDate.value = _logicalToday.value
    }

    fun adjustDayStartHour(deltaHours: Int) {
        val current = uiState.value.settings.effectiveDayStartHour
        val next = TrueDayClock.clampDayStartHour(current + deltaHours)
        if (next != current) {
            setDayStartHour(next)
        }
    }

    fun setDayStartHour(hour: Int) {
        val clamped = TrueDayClock.clampDayStartHour(hour)
        activeDayStartHour = clamped
        refreshTodayIfNeeded(clamped)
        viewModelScope.launch {
            repository.setDayStartHour(clamped)
        }
    }

    // --- Capacity & Settings Controls ---

    fun adjustAvailableMinutes(deltaMinutes: Int) {
        adjustAvailableMinutesForDay(uiState.value.selectedDate.dayOfWeek, deltaMinutes)
    }

    fun adjustAvailableMinutesForDay(dayOfWeek: DayOfWeek, deltaMinutes: Int) {
        viewModelScope.launch {
            val current = uiState.value.settings.availableMinutesFor(dayOfWeek)
            val next = (current + deltaMinutes).coerceIn(
                CapacityCalculator.MIN_AVAILABLE_MINUTES,
                CapacityCalculator.MAX_AVAILABLE_MINUTES
            )
            repository.setAvailableMinutesForDay(dayOfWeek, next)
        }
    }

    fun copyMondayToAllWeekdays() {
        viewModelScope.launch {
            val mondayMinutes = uiState.value.settings.availableMinutesFor(DayOfWeek.MONDAY)
            repository.copyMondayToAllWeekdays()
            emitMessage(
                "Copied Monday's hours (${CapacityCalculator.formatDurationCompact(mondayMinutes)}) to Monday–Friday."
            )
        }
    }

    fun setAvailableMinutes(minutes: Int) {
        viewModelScope.launch {
            repository.setAvailableMinutesForDay(uiState.value.selectedDate.dayOfWeek, minutes)
        }
    }

    fun skipOnboarding() {
        modalState.update { it.copy(isReplayingOnboarding = false) }
        viewModelScope.launch {
            repository.markOnboardingCompleted()
        }
    }

    fun finishOnboarding(todayAvailableMinutes: Int?, addSampleTasks: Boolean) {
        val today = uiState.value.todayDate
        modalState.update { it.copy(isReplayingOnboarding = false) }
        viewModelScope.launch {
            repository.completeOnboarding(
                availableMinutes = todayAvailableMinutes,
                todayDayOfWeek = today.dayOfWeek
            )
            if (addSampleTasks) {
                val added = repository.insertSampleItems(today)
                emitMessage(
                    "Added ${added.size} sample tasks for today. You can clear them anytime in one tap."
                )
            }
        }
    }

    fun replayOnboardingFromSettings() {
        modalState.update { it.copy(isReplayingOnboarding = true) }
    }

    fun clearSampleItems() {
        viewModelScope.launch {
            val removed = repository.clearSampleItems()
            if (removed.isEmpty()) {
                emitMessage("No sample tasks to clear.")
                return@launch
            }
            emitMessage(
                message = "Cleared ${removed.size} sample task(s).",
                actionLabel = "Undo"
            ) {
                viewModelScope.launch {
                    repository.restoreItems(removed)
                }
            }
        }
    }

    fun dismissQuickAddHint() {
        viewModelScope.launch {
            repository.dismissQuickAddHint()
        }
    }

    fun toggleRealityTax(enabled: Boolean) {
        viewModelScope.launch {
            repository.setRealityTaxEnabled(enabled)
        }
    }

    fun toggleRoughDayMode(enabled: Boolean) {
        viewModelScope.launch {
            repository.setRoughDayModeEnabled(enabled)
            if (enabled) {
                emitMessage("Rough Day Mode on — 2h cap, Top 3 priorities only.")
            } else {
                emitMessage("Rough Day Mode off — full schedule restored.")
            }
        }
    }

    fun setThemeMode(mode: ThemeMode) {
        viewModelScope.launch {
            repository.setThemeMode(mode)
        }
    }

    fun setBiometricLockEnabled(enabled: Boolean) {
        viewModelScope.launch {
            repository.setBiometricLockEnabled(enabled)
            emitMessage(
                if (enabled) "Privacy lock enabled."
                else "Privacy lock disabled."
            )
        }
    }

    fun saveAppPinAndEnableLock(pin: String) {
        val cleaned = pin.filter { it.isDigit() }
        if (cleaned.length !in 4..6) {
            emitMessage("PIN must be 4 to 6 digits.")
            return
        }
        viewModelScope.launch {
            val salt = com.elisha.trueday.app.data.security.BiometricAuthHelper.generatePinSalt()
            val hash = com.elisha.trueday.app.data.security.BiometricAuthHelper.hashPin(cleaned, salt)
            repository.setAppPin(hash, salt)
            repository.setBiometricLockEnabled(true)
            emitMessage("TrueDay Privacy Lock enabled with App PIN.")
        }
    }

    fun clearAppPin() {
        viewModelScope.launch {
            repository.setAppPin(null, null)
            emitMessage("App PIN removed.")
        }
    }

    // --- Quick Add & Item Creation ---

    fun submitQuickAdd(parsed: ParsedQuickAdd) {
        val cleanedTitle = parsed.title.trim()
        if (cleanedTitle.isBlank()) {
            emitMessage("Enter a title before adding.")
            return
        }

        val state = uiState.value
        val targetMatchesSelectedDay = isDateOnSelectedDay(
            date = parsed.dueDate,
            selectedDate = state.selectedDate,
            todayDate = state.todayDate
        )
        val canPin = parsed.isPinnedTop3 && targetMatchesSelectedDay && state.top3Items.size < 3
        if (parsed.isPinnedTop3 && targetMatchesSelectedDay && state.top3Items.size >= 3) {
            emitMessage("Top 3 is already full. Added unpinned.")
        }

        val resolvedDueDate = if (parsed.repeatRule != RepeatRule.NONE && parsed.dueDate == null) {
            state.selectedDate
        } else {
            parsed.dueDate
        }
        val nowMs = clock.nowEpochMs()
        val newItem = PlannerItem(
            id = UUID.randomUUID().toString(),
            title = cleanedTitle,
            type = parsed.type,
            dueDateIso = resolvedDueDate?.toString(),
            scheduledTimeIso = parsed.scheduledTime?.toString(),
            priority = parsed.priority,
            durationMinutes = if (parsed.type == ItemType.NOTE) 0 else parsed.durationMinutes.coerceIn(0, 480),
            repeatRule = parsed.repeatRule,
            isPinnedTop3 = canPin,
            createdAtEpochMs = nowMs,
            lastModifiedEpochMs = nowMs
        )

        if (parsed.usedSymbolShortcut) {
            viewModelScope.launch {
                repository.recordSymbolShortcutUse()
            }
        }

        addOrScheduleItemWithGuardrail(newItem, isMoveFromExisting = false)
    }

    private fun isDateOnSelectedDay(
        date: LocalDate?,
        selectedDate: LocalDate,
        todayDate: LocalDate
    ): Boolean {
        if (date == null) return false
        return if (selectedDate == todayDate) {
            !date.isAfter(todayDate)
        } else {
            date == selectedDate
        }
    }

    private fun formatDateLabel(date: LocalDate, todayDate: LocalDate): String {
        return when (date) {
            todayDate -> "Today"
            todayDate.plusDays(1) -> "tomorrow"
            else -> date.format(DateTimeFormatter.ofPattern("EEE, MMM d", Locale.getDefault()))
        }
    }

    private fun formatNextDayLabel(selectedDate: LocalDate, todayDate: LocalDate): String {
        return formatDateLabel(selectedDate.plusDays(1), todayDate)
    }

    private fun addOrScheduleItemWithGuardrail(
        item: PlannerItem,
        isMoveFromExisting: Boolean
    ) {
        val state = uiState.value
        val targetMatchesSelectedDay = isDateOnSelectedDay(
            date = item.parsedDueDate,
            selectedDate = state.selectedDate,
            todayDate = state.todayDate
        )
        val addsTime = item.type != ItemType.NOTE && item.effectiveMinutes > 0 && !item.isCompleted

        if (targetMatchesSelectedDay && addsTime && state.capacity.isAtOrOverCapacity) {
            val swapCandidates = state.todayItems.filter {
                !it.isCompleted && it.type != ItemType.NOTE && it.id != item.id
            }
            if (swapCandidates.isNotEmpty()) {
                modalState.update {
                    it.copy(
                        oneInOneOut = OneInOneOutPrompt(
                            incomingItem = item,
                            isMoveFromExisting = isMoveFromExisting,
                            swapCandidates = swapCandidates
                        )
                    )
                }
                return
            }
        }

        commitItemSave(item, isMoveFromExisting)
    }

    fun resolveOneInOneOutKeepBoth() {
        val pending = modalState.value.oneInOneOut ?: return
        modalState.update { it.copy(oneInOneOut = null) }
        commitItemSave(pending.incomingItem, pending.isMoveFromExisting)
    }

    fun resolveOneInOneOutSwap(existingToDefer: PlannerItem) {
        val pending = modalState.value.oneInOneOut ?: return
        modalState.update { it.copy(oneInOneOut = null) }
        val state = uiState.value
        val nextDayLabel = formatNextDayLabel(state.selectedDate, state.todayDate)
        viewModelScope.launch {
            val deferred = repository.deferToTomorrow(existingToDefer, state.selectedDate)
            repository.saveItem(pending.incomingItem)
            emitMessage(
                message = "Swapped \"${existingToDefer.title}\" to $nextDayLabel.",
                actionLabel = "Undo"
            ) {
                viewModelScope.launch {
                    repository.saveItem(existingToDefer)
                    if (!pending.isMoveFromExisting) {
                        repository.deleteItem(pending.incomingItem.id)
                    }
                }
            }
            checkDeferredReflection(
                previousDeferredCount = existingToDefer.deferredCount,
                updatedItem = deferred
            )
        }
    }

    fun dismissOneInOneOut() {
        modalState.update { it.copy(oneInOneOut = null) }
    }

    private fun commitItemSave(item: PlannerItem, isMoveFromExisting: Boolean) {
        val todayDate = uiState.value.todayDate
        viewModelScope.launch {
            repository.saveItem(item)
            val label = when {
                isMoveFromExisting -> {
                    val target = item.parsedDueDate?.let { formatDateLabel(it, todayDate) } ?: "Inbox"
                    "Scheduled \"${item.title}\" for $target."
                }
                item.dueDateIso == null -> "Captured in Inbox."
                else -> "Added \"${item.title}\"."
            }
            emitMessage(label)
        }
    }

    // --- Task Editor Sheet ---

    fun openNewItemEditor(defaultDueDate: LocalDate?) {
        val nowMs = clock.nowEpochMs()
        val blank = PlannerItem(
            id = UUID.randomUUID().toString(),
            title = "",
            type = ItemType.TASK,
            dueDateIso = defaultDueDate?.toString(),
            priority = Priority.MEDIUM,
            durationMinutes = if (defaultDueDate == null) 0 else 30,
            createdAtEpochMs = nowMs,
            lastModifiedEpochMs = nowMs
        )
        modalState.update {
            it.copy(editorSheet = EditorSheetState(item = blank, isNew = true))
        }
    }

    fun openEditItemEditor(item: PlannerItem, focusSubtasks: Boolean = false) {
        modalState.update {
            it.copy(editorSheet = EditorSheetState(item = item, isNew = false, focusSubtasks = focusSubtasks))
        }
    }

    fun dismissEditorSheet() {
        modalState.update { it.copy(editorSheet = null) }
    }

    fun saveFromEditor(edited: PlannerItem, isNew: Boolean) {
        if (edited.title.isBlank()) {
            emitMessage("Title cannot be empty.")
            return
        }

        val state = uiState.value
        val existingTop3ExcludingSelf = state.top3Items.count { it.id != edited.id }
        val normalizedItem = if (edited.isPinnedTop3 && existingTop3ExcludingSelf >= 3) {
            emitMessage("Top 3 Priorities is limited to 3 anchors. Unpin one first.")
            edited.copy(isPinnedTop3 = false)
        } else {
            edited
        }

        modalState.update { it.copy(editorSheet = null) }

        if (isNew) {
            addOrScheduleItemWithGuardrail(normalizedItem, isMoveFromExisting = false)
        } else {
            viewModelScope.launch {
                repository.saveItem(normalizedItem)
                emitMessage("Saved \"${normalizedItem.title}\".")
            }
        }
    }

    // --- Task Actions (Complete, Defer, Pin, Move, Delete, Subtasks) ---

    fun toggleComplete(item: PlannerItem) {
        viewModelScope.launch {
            val spawnedNext = repository.toggleComplete(item, uiState.value.selectedDate)
            val msg = when {
                !item.isCompleted && spawnedNext != null ->
                    "Completed \"${item.title}\". Next repeat scheduled."
                !item.isCompleted -> "Completed \"${item.title}\"."
                else -> "Marked \"${item.title}\" active."
            }
            emitMessage(msg, actionLabel = "Undo") {
                viewModelScope.launch {
                    repository.saveItem(item)
                    if (spawnedNext != null) {
                        repository.deleteItem(spawnedNext.id)
                    }
                }
            }
        }
    }

    fun deferItemToTomorrow(item: PlannerItem) {
        val state = uiState.value
        val nextDayLabel = formatNextDayLabel(state.selectedDate, state.todayDate)
        viewModelScope.launch {
            val updated = repository.deferToTomorrow(item, state.selectedDate)
            emitMessage(
                message = "Moved \"${item.title}\" to $nextDayLabel (↻${updated.deferredCount}).",
                actionLabel = "Undo"
            ) {
                viewModelScope.launch {
                    repository.saveItem(item)
                }
            }
            checkDeferredReflection(
                previousDeferredCount = item.deferredCount,
                updatedItem = updated
            )
        }
    }

    fun moveItemToToday(item: PlannerItem) {
        scheduleItemToDate(item, uiState.value.todayDate)
    }

    fun scheduleItemToDate(item: PlannerItem, targetDate: LocalDate) {
        val state = uiState.value
        val targetIso = targetDate.toString()
        val scheduled = item.copy(dueDateIso = targetIso)
        if (isDateOnSelectedDay(targetDate, state.selectedDate, state.todayDate)) {
            addOrScheduleItemWithGuardrail(scheduled, isMoveFromExisting = true)
        } else {
            val targetLabel = formatDateLabel(targetDate, state.todayDate)
            viewModelScope.launch {
                repository.moveItemToDate(item, targetDate)
                emitMessage(
                    message = "Scheduled \"${item.title}\" for $targetLabel.",
                    actionLabel = "Undo"
                ) {
                    viewModelScope.launch { repository.saveItem(item) }
                }
            }
        }
    }

    fun updateItemDuration(item: PlannerItem, durationMinutes: Int) {
        val clamped = if (item.type == ItemType.NOTE) 0 else durationMinutes.coerceIn(0, 480)
        val updated = item.copy(durationMinutes = clamped)
        viewModelScope.launch {
            repository.saveItem(updated)
            val label = if (clamped == 0) "Unestimated" else CapacityCalculator.formatDurationCompact(clamped)
            emitMessage("Set \"${item.title}\" to $label.")
        }
    }

    fun moveItemToInbox(item: PlannerItem) {
        viewModelScope.launch {
            repository.moveItemToDate(item, null)
            emitMessage(
                message = "Moved \"${item.title}\" to Inbox.",
                actionLabel = "Undo"
            ) {
                viewModelScope.launch { repository.saveItem(item) }
            }
        }
    }

    fun togglePinTop3(item: PlannerItem) {
        val state = uiState.value
        if (!item.isPinnedTop3 && state.top3Items.size >= 3) {
            emitMessage("Top 3 is full (3/3). Unpin an existing priority first.")
            return
        }
        viewModelScope.launch {
            val updated = item.copy(isPinnedTop3 = !item.isPinnedTop3)
            repository.saveItem(updated)
            emitMessage(
                if (updated.isPinnedTop3) "Pinned \"${item.title}\" to Top 3."
                else "Unpinned \"${item.title}\"."
            )
        }
    }

    fun toggleSubtask(item: PlannerItem, subtaskId: String) {
        viewModelScope.launch {
            repository.toggleSubtask(item, subtaskId)
        }
    }

    fun deleteItem(item: PlannerItem) {
        viewModelScope.launch {
            repository.deleteItem(item.id)
            modalState.update { state ->
                state.copy(
                    editorSheet = if (state.editorSheet?.item?.id == item.id) null else state.editorSheet,
                    deferredReflectionItem = if (state.deferredReflectionItem?.id == item.id) null else state.deferredReflectionItem
                )
            }
            emitMessage(
                message = "Deleted \"${item.title}\".",
                actionLabel = "Undo"
            ) {
                viewModelScope.launch { repository.restoreItems(listOf(item)) }
            }
        }
    }

    // --- Batch Relief & Balance My Day ---

    fun openBalanceMyDaySheet() {
        val state = uiState.value
        val suggestions = CapacityCalculator.suggestItemsToDefer(
            todayItems = state.todayItems,
            settings = state.settings,
            date = state.selectedDate
        )
        if (suggestions.isEmpty()) {
            emitMessage("Your day is already within realistic capacity.")
            return
        }
        modalState.update { it.copy(balanceSuggestions = suggestions) }
    }

    fun dismissBalanceMyDaySheet() {
        modalState.update { it.copy(balanceSuggestions = null) }
    }

    fun confirmBalanceMyDay(selectedItems: List<PlannerItem>) {
        modalState.update { it.copy(balanceSuggestions = null) }
        if (selectedItems.isEmpty()) return
        val state = uiState.value
        val nextDayLabel = formatNextDayLabel(state.selectedDate, state.todayDate)
        viewModelScope.launch {
            val updated = repository.deferManyToTomorrow(selectedItems, state.selectedDate)
            emitMessage(
                message = "Balanced day — moved ${selectedItems.size} item(s) to $nextDayLabel.",
                actionLabel = "Undo"
            ) {
                viewModelScope.launch { repository.restoreItems(selectedItems) }
            }
            val previousById = selectedItems.associate { it.id to it.deferredCount }
            updated.firstOrNull { item ->
                DeferredReflectionPolicy.shouldPromptReflection(
                    previousDeferredCount = previousById[item.id] ?: 0,
                    newDeferredCount = item.deferredCount
                )
            }?.let { item ->
                checkDeferredReflection(previousById[item.id] ?: 0, item)
            }
        }
    }

    fun moveAllUnfinishedToTomorrow() {
        val state = uiState.value
        val unfinished = state.todayItems.filter { !it.isCompleted }
        if (unfinished.isEmpty()) {
            emitMessage("No unfinished items left on this day.")
            return
        }
        val nextDayLabel = formatNextDayLabel(state.selectedDate, state.todayDate)
        viewModelScope.launch {
            val updated = repository.deferManyToTomorrow(unfinished, state.selectedDate)
            emitMessage(
                message = "Moved ${unfinished.size} unfinished item(s) to $nextDayLabel.",
                actionLabel = "Undo"
            ) {
                viewModelScope.launch { repository.restoreItems(unfinished) }
            }
            val previousById = unfinished.associate { it.id to it.deferredCount }
            updated.firstOrNull { item ->
                DeferredReflectionPolicy.shouldPromptReflection(
                    previousDeferredCount = previousById[item.id] ?: 0,
                    newDeferredCount = item.deferredCount
                )
            }?.let { item ->
                checkDeferredReflection(previousById[item.id] ?: 0, item)
            }
        }
    }

    fun clearCompletedForSelectedDay() {
        val completed = uiState.value.todayItems.filter { it.isCompleted }
        if (completed.isEmpty()) {
            emitMessage("No completed items to clear.")
            return
        }
        viewModelScope.launch {
            repository.deleteItems(completed)
            emitMessage(
                message = "Cleared ${completed.size} completed item(s).",
                actionLabel = "Undo"
            ) {
                viewModelScope.launch { repository.restoreItems(completed) }
            }
        }
    }

    // --- 3-Postponement Reflection Prompt (triggers once at 3; never nags repeatedly) ---

    private fun checkDeferredReflection(previousDeferredCount: Int, updatedItem: PlannerItem) {
        if (DeferredReflectionPolicy.shouldPromptReflection(previousDeferredCount, updatedItem.deferredCount)) {
            modalState.update { it.copy(deferredReflectionItem = updatedItem) }
        }
    }

    fun dismissDeferredReflection() {
        modalState.update { it.copy(deferredReflectionItem = null) }
    }

    fun breakDownDeferredItem(item: PlannerItem) {
        modalState.update {
            it.copy(
                deferredReflectionItem = null,
                editorSheet = EditorSheetState(item = item, isNew = false, focusSubtasks = true)
            )
        }
    }

    // --- Reusable Day Templates ---

    fun openSaveTemplateDialog() {
        val activeToday = uiState.value.todayItems.filter { !it.isCompleted }.excludingSamples()
        if (activeToday.isEmpty()) {
            emitMessage("Add at least one non-sample active item to Today before saving a template.")
            return
        }
        modalState.update { it.copy(showSaveTemplateDialog = true) }
    }

    fun dismissSaveTemplateDialog() {
        modalState.update { it.copy(showSaveTemplateDialog = false) }
    }

    fun saveCurrentDayAsTemplate(templateName: String) {
        val cleaned = templateName.trim()
        if (cleaned.isBlank()) {
            emitMessage("Give your routine template a name.")
            return
        }
        val activeToday = uiState.value.todayItems.filter { !it.isCompleted }.excludingSamples()
        if (activeToday.isEmpty()) {
            modalState.update { it.copy(showSaveTemplateDialog = false) }
            emitMessage("Sample tasks are not saved into templates. Add your own item first.")
            return
        }
        modalState.update { it.copy(showSaveTemplateDialog = false) }
        viewModelScope.launch {
            repository.saveTemplateFromItems(cleaned, activeToday)
            emitMessage("Saved template \"$cleaned\" (${activeToday.size} items).")
        }
    }

    fun openApplyTemplateSheet() {
        modalState.update { it.copy(showApplyTemplateSheet = true) }
    }

    fun dismissApplyTemplateSheet() {
        modalState.update { it.copy(showApplyTemplateSheet = false) }
    }

    fun applyTemplateToToday(template: DayTemplate) {
        modalState.update { it.copy(showApplyTemplateSheet = false) }
        val state = uiState.value
        val targetLabel = if (state.isViewingToday) {
            "Today"
        } else {
            state.selectedDate.format(DateTimeFormatter.ofPattern("EEE, MMM d", Locale.getDefault()))
        }
        viewModelScope.launch {
            val count = repository.applyTemplateToToday(
                template = template,
                existingTop3Count = state.top3Items.size,
                today = state.selectedDate
            )
            emitMessage("Applied \"${template.name}\" — added $count item(s) to $targetLabel.")
        }
    }

    fun deleteTemplate(template: DayTemplate) {
        viewModelScope.launch {
            repository.deleteTemplate(template.id)
            emitMessage(
                message = "Deleted template \"${template.name}\".",
                actionLabel = "Undo"
            ) {
                viewModelScope.launch { repository.restoreTemplate(template) }
            }
        }
    }

    // --- Zero-Permission SAF JSON Backup & PDF Day Sheet ---

    fun exportJsonBackup(uri: Uri) {
        viewModelScope.launch {
            modalState.update { it.copy(isExportingOrImporting = true) }
            val result = runCatching {
                val settings = repository.getSettingsSnapshot()
                val items = repository.getAllItemsSnapshot()
                val templates = repository.getAllTemplatesSnapshot()
                backupManager.exportToUri(uri, settings, items, templates).getOrThrow()
            }
            modalState.update { it.copy(isExportingOrImporting = false) }
            result.onSuccess { summary ->
                emitMessage("Backup exported (${summary.itemCount} items, ${summary.templateCount} templates).")
            }.onFailure { err ->
                emitMessage("Could not export backup: ${err.localizedMessage ?: "Unable to write file."}")
            }
        }
    }

    fun importJsonBackup(uri: Uri) {
        viewModelScope.launch {
            modalState.update { it.copy(isExportingOrImporting = true) }
            val parsed = backupManager.parseAndValidateFromUri(uri)
            parsed.onSuccess { payload ->
                runCatching { repository.restoreFullBackup(payload) }
                    .onSuccess {
                        modalState.update { it.copy(isExportingOrImporting = false) }
                        emitMessage("Restored ${payload.items.size} items and ${payload.templates.size} templates.")
                    }
                    .onFailure { err ->
                        modalState.update {
                            it.copy(
                                isExportingOrImporting = false,
                                importErrorDialog = err.localizedMessage ?: "Could not restore backup data."
                            )
                        }
                    }
            }.onFailure { err ->
                modalState.update {
                    it.copy(
                        isExportingOrImporting = false,
                        importErrorDialog = err.localizedMessage ?: "This file could not be read as a TrueDay backup."
                    )
                }
            }
        }
    }

    fun dismissImportErrorDialog() {
        modalState.update { it.copy(importErrorDialog = null) }
    }

    fun exportPrintablePdf(uri: Uri) {
        viewModelScope.launch {
            modalState.update { it.copy(isExportingOrImporting = true) }
            val state = uiState.value
            val result = pdfGenerator.exportDaySheetToUri(
                uri = uri,
                date = state.selectedDate,
                metrics = state.capacity,
                todayItems = state.todayItems
            )
            modalState.update { it.copy(isExportingOrImporting = false) }
            result.onSuccess {
                emitMessage("Printable monochrome PDF Day Sheet saved.")
            }.onFailure { err ->
                emitMessage("Could not save PDF: ${err.localizedMessage ?: "Unable to generate PDF."}")
            }
        }
    }

    fun notifyMessage(message: String) {
        emitMessage(message)
    }

    private fun emitMessage(
        message: String,
        actionLabel: String? = null,
        onAction: (() -> Unit)? = null
    ) {
        _snackbarEvents.tryEmit(SnackbarMessage(message, actionLabel, onAction))
    }
}
