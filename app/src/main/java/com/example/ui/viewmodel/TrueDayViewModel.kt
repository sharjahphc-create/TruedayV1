package com.example.ui.viewmodel

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.backup.BackupManager
import com.example.data.pdf.DaySheetPdfGenerator
import com.example.data.repository.TrueDayRepository
import com.example.domain.model.CapacityCalculator
import com.example.domain.model.DayCapacityMetrics
import com.example.domain.model.DaySummary
import com.example.domain.model.DayTemplate
import com.example.domain.model.ItemType
import com.example.domain.model.PlannerItem
import com.example.domain.model.Priority
import com.example.domain.model.ThemeMode
import com.example.domain.model.UserSettings
import com.example.domain.parser.ParsedQuickAdd
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.LocalDate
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
    val isExportingOrImporting: Boolean = false
)

data class TrueDayUiState(
    val isSettingsLoaded: Boolean = false,
    val todayDate: LocalDate = LocalDate.now(),
    val selectedDate: LocalDate = LocalDate.now(),
    val horizonSummaries: List<DaySummary> = emptyList(),
    val settings: UserSettings = UserSettings(),
    val capacity: DayCapacityMetrics = CapacityCalculator.calculate(emptyList(), UserSettings()),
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
}

@HiltViewModel
class TrueDayViewModel @Inject constructor(
    private val repository: TrueDayRepository,
    private val backupManager: BackupManager,
    private val pdfGenerator: DaySheetPdfGenerator
) : ViewModel() {

    private val _selectedDate = MutableStateFlow(LocalDate.now())
    val selectedDate: StateFlow<LocalDate> = _selectedDate.asStateFlow()

    private val modalState = MutableStateFlow(ModalState())
    private val _snackbarEvents = MutableSharedFlow<SnackbarMessage>(extraBufferCapacity = 8)
    val snackbarEvents: SharedFlow<SnackbarMessage> = _snackbarEvents.asSharedFlow()

    val uiState: StateFlow<TrueDayUiState> = combine(
        repository.allItemsFlow,
        repository.allTemplatesFlow,
        repository.settingsFlow,
        modalState,
        _selectedDate
    ) { allItems, templates, settings, modals, activeDate ->
        val today = LocalDate.now()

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

        val inboxItems = allItems
            .filter { it.dueDateIso == null }
            .sortedWith(
                compareBy<PlannerItem>(
                    { it.isCompleted },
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
        val capacity = CapacityCalculator.calculate(selectedDayItems, settings)

        TrueDayUiState(
            isSettingsLoaded = true,
            todayDate = today,
            selectedDate = activeDate,
            horizonSummaries = horizonSummaries,
            settings = settings,
            capacity = capacity,
            todayItems = selectedDayItems,
            top3Items = top3,
            inboxItems = inboxItems,
            upcomingItems = upcomingItems,
            templates = templates,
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
        initialValue = TrueDayUiState()
    )

    // --- 7-Day Horizon & Date Navigation ---

    fun selectDate(date: LocalDate) {
        _selectedDate.value = date
    }

    fun jumpToToday() {
        _selectedDate.value = LocalDate.now()
    }

    // --- Capacity & Settings Controls ---

    fun adjustAvailableMinutes(deltaMinutes: Int) {
        viewModelScope.launch {
            val current = uiState.value.settings.availableMinutes
            val next = (current + deltaMinutes).coerceIn(
                CapacityCalculator.MIN_AVAILABLE_MINUTES,
                CapacityCalculator.MAX_AVAILABLE_MINUTES
            )
            repository.setAvailableMinutes(next)
        }
    }

    fun setAvailableMinutes(minutes: Int) {
        viewModelScope.launch {
            repository.setAvailableMinutes(minutes)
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
            val salt = com.example.data.security.BiometricAuthHelper.generatePinSalt()
            val hash = com.example.data.security.BiometricAuthHelper.hashPin(cleaned, salt)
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

        val newItem = PlannerItem(
            id = UUID.randomUUID().toString(),
            title = cleanedTitle,
            type = parsed.type,
            dueDateIso = parsed.dueDate?.toString(),
            scheduledTimeIso = parsed.scheduledTime?.toString(),
            priority = parsed.priority,
            durationMinutes = if (parsed.type == ItemType.NOTE) 0 else parsed.durationMinutes.coerceIn(1, 480),
            repeatRule = parsed.repeatRule,
            isPinnedTop3 = canPin
        )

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

    private fun formatNextDayLabel(selectedDate: LocalDate, todayDate: LocalDate): String {
        val nextDay = selectedDate.plusDays(1)
        return when (nextDay) {
            todayDate -> "Today"
            todayDate.plusDays(1) -> "tomorrow"
            else -> nextDay.format(DateTimeFormatter.ofPattern("EEE, MMM d", Locale.getDefault()))
        }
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
            checkDeferredReflection(deferred)
        }
    }

    fun dismissOneInOneOut() {
        modalState.update { it.copy(oneInOneOut = null) }
    }

    private fun commitItemSave(item: PlannerItem, isMoveFromExisting: Boolean) {
        viewModelScope.launch {
            repository.saveItem(item)
            val label = when {
                isMoveFromExisting -> "Moved \"${item.title}\" to Today."
                item.dueDateIso == null -> "Captured in Brain Dump Inbox."
                else -> "Added \"${item.title}\"."
            }
            emitMessage(label)
        }
    }

    // --- Task Editor Sheet ---

    fun openNewItemEditor(defaultDueDate: LocalDate?) {
        val blank = PlannerItem(
            id = UUID.randomUUID().toString(),
            title = "",
            type = ItemType.TASK,
            dueDateIso = defaultDueDate?.toString(),
            priority = Priority.MEDIUM,
            durationMinutes = 30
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
            checkDeferredReflection(updated)
        }
    }

    fun moveItemToToday(item: PlannerItem) {
        val todayIso = uiState.value.todayDate.toString()
        val moved = item.copy(dueDateIso = todayIso)
        addOrScheduleItemWithGuardrail(moved, isMoveFromExisting = true)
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
                viewModelScope.launch { repository.saveItem(item) }
            }
        }
    }

    // --- Batch Relief & Balance My Day ---

    fun openBalanceMyDaySheet() {
        val state = uiState.value
        val suggestions = CapacityCalculator.suggestItemsToDefer(state.todayItems, state.settings)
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
            updated.firstOrNull { it.deferredCount >= 3 }?.let { checkDeferredReflection(it) }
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
            updated.firstOrNull { it.deferredCount >= 3 }?.let { checkDeferredReflection(it) }
        }
    }

    // --- 3+ Deferred Reflection Prompt ---

    private fun checkDeferredReflection(item: PlannerItem) {
        if (item.deferredCount >= 3) {
            modalState.update { it.copy(deferredReflectionItem = item) }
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
        val activeToday = uiState.value.todayItems.filter { !it.isCompleted }
        if (activeToday.isEmpty()) {
            emitMessage("Add at least one active item to Today before saving a template.")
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
        val activeToday = uiState.value.todayItems.filter { !it.isCompleted }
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
            emitMessage("Deleted template \"${template.name}\".")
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
                emitMessage("Export failed: ${err.localizedMessage ?: "Unable to write file."}")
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
                                importErrorDialog = err.localizedMessage ?: "Failed to restore backup data."
                            )
                        }
                    }
            }.onFailure { err ->
                modalState.update {
                    it.copy(
                        isExportingOrImporting = false,
                        importErrorDialog = err.localizedMessage ?: "Invalid or corrupted JSON backup file."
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
                emitMessage("PDF export failed: ${err.localizedMessage ?: "Unable to generate PDF."}")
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
