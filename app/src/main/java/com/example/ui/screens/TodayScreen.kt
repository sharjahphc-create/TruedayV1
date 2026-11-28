package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.BookmarkAdd
import androidx.compose.material.icons.outlined.CheckCircleOutline
import androidx.compose.material.icons.outlined.HealthAndSafety
import androidx.compose.material.icons.outlined.Layers
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.automirrored.outlined.ScheduleSend
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.domain.model.CapacityCalculator
import com.example.domain.model.ItemType
import com.example.domain.model.PlannerItem
import com.example.domain.parser.ParsedQuickAdd
import com.example.ui.components.QuickAddBar
import com.example.ui.components.RealisticDayBar
import com.example.ui.components.SevenDayHorizonStrip
import com.example.ui.components.SwipeablePlannerItemCard
import com.example.ui.components.TopThreeBox
import com.example.ui.theme.TabularMonoSmall
import com.example.ui.viewmodel.TrueDayUiState
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

@Composable
fun TodayScreen(
    uiState: TrueDayUiState,
    onSelectDate: (LocalDate) -> Unit,
    onJumpToToday: () -> Unit,
    onDecrementHours: () -> Unit,
    onIncrementHours: () -> Unit,
    onToggleRealityTax: (Boolean) -> Unit,
    onToggleRoughDayMode: (Boolean) -> Unit,
    onBalanceMyDay: () -> Unit,
    onMoveAllUnfinishedToTomorrow: () -> Unit,
    onSaveTemplate: () -> Unit,
    onApplyTemplate: () -> Unit,
    onQuickAdd: (ParsedQuickAdd) -> Unit,
    onOpenFullEditor: () -> Unit,
    onEditItem: (PlannerItem) -> Unit,
    onToggleComplete: (PlannerItem) -> Unit,
    onDeferToTomorrow: (PlannerItem) -> Unit,
    onTogglePin: (PlannerItem) -> Unit,
    onNotificationPermissionDenied: () -> Unit,
    onNotifyMessage: (String) -> Unit = {},
    onBeforeExternalActivity: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val colorScheme = MaterialTheme.colorScheme
    var overflowExpanded by remember { mutableStateOf(false) }

    val formattedDateHeader = remember(uiState.selectedDate) {
        uiState.selectedDate
            .format(DateTimeFormatter.ofPattern("EEE, MMM d", Locale.getDefault()))
            .uppercase(Locale.getDefault())
    }

    val roughDay = uiState.settings.roughDayModeEnabled

    // Unpinned active items (hidden when Rough Day Mode filters strictly to Top 3)
    val unpinnedActiveEvents = remember(uiState.todayItems, roughDay) {
        if (roughDay) emptyList()
        else uiState.todayItems.filter { !it.isCompleted && !it.isPinnedTop3 && it.type == ItemType.EVENT }
    }
    val unpinnedActiveTasks = remember(uiState.todayItems, roughDay) {
        if (roughDay) emptyList()
        else uiState.todayItems.filter { !it.isCompleted && !it.isPinnedTop3 && it.type == ItemType.TASK }
    }
    val unpinnedActiveNotes = remember(uiState.todayItems, roughDay) {
        if (roughDay) emptyList()
        else uiState.todayItems.filter { !it.isCompleted && !it.isPinnedTop3 && it.type == ItemType.NOTE }
    }
    val completedItems = remember(uiState.todayItems, roughDay) {
        if (roughDay) emptyList()
        else uiState.todayItems.filter { it.isCompleted && !it.isPinnedTop3 }
    }

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 640.dp)
                .imePadding()
        ) {
            // Top Editorial Header Bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = formattedDateHeader,
                        style = TabularMonoSmall,
                        color = colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = "TrueDay",
                        style = MaterialTheme.typography.headlineMedium,
                        color = colorScheme.onBackground
                    )
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    // Prominent Rough Day Mode Toggle
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = if (roughDay) colorScheme.inverseSurface else colorScheme.surface,
                        border = BorderStroke(
                            width = 1.dp,
                            color = if (roughDay) colorScheme.inverseSurface else colorScheme.outline
                        ),
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .clickable { onToggleRoughDayMode(!roughDay) }
                            .minimumInteractiveComponentSize()
                            .testTag("rough_day_toggle")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.HealthAndSafety,
                                contentDescription = "Toggle Rough Day Mode",
                                tint = if (roughDay) colorScheme.inverseOnSurface else colorScheme.onSurface,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = stringResource(R.string.today_rough_day_mode),
                                style = TabularMonoSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = if (roughDay) colorScheme.inverseOnSurface else colorScheme.onSurface
                            )
                        }
                    }

                    // Top-bar overflow menu (Batch relief + Templates)
                    Box {
                        IconButton(
                            onClick = { overflowExpanded = true },
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("today_overflow_menu_button")
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.MoreVert,
                                contentDescription = "More actions"
                            )
                        }
                        DropdownMenu(
                            expanded = overflowExpanded,
                            onDismissRequest = { overflowExpanded = false }
                        ) {
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        if (uiState.isViewingToday) {
                                            stringResource(R.string.today_move_unfinished_tomorrow)
                                        } else {
                                            "Move all unfinished to next day"
                                        }
                                    )
                                },
                                leadingIcon = {
                                    Icon(Icons.AutoMirrored.Outlined.ScheduleSend, contentDescription = null)
                                },
                                onClick = {
                                    overflowExpanded = false
                                    onMoveAllUnfinishedToTomorrow()
                                },
                                modifier = Modifier.testTag("menu_move_unfinished_tomorrow")
                            )
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.today_save_as_template)) },
                                leadingIcon = {
                                    Icon(Icons.Outlined.BookmarkAdd, contentDescription = null)
                                },
                                onClick = {
                                    overflowExpanded = false
                                    onSaveTemplate()
                                },
                                modifier = Modifier.testTag("menu_save_template")
                            )
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.today_apply_template)) },
                                leadingIcon = {
                                    Icon(Icons.Outlined.Layers, contentDescription = null)
                                },
                                onClick = {
                                    overflowExpanded = false
                                    onApplyTemplate()
                                },
                                modifier = Modifier.testTag("menu_apply_template")
                            )
                        }
                    }
                }
            }

            // 7-Day Future Horizon Strip + Calendar Date Jump (directly below TopAppBar, above Realistic Day Bar)
            SevenDayHorizonStrip(
                horizonSummaries = uiState.horizonSummaries,
                selectedDate = uiState.selectedDate,
                todayDate = uiState.todayDate,
                onSelectDate = onSelectDate,
                onJumpToToday = onJumpToToday
            )

            Spacer(modifier = Modifier.height(4.dp))

            // Main scrollable honesty timeline
            LazyColumn(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .testTag("today_task_list"),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                // Headline Realistic Day Bar
                item(key = "realistic_day_bar") {
                    RealisticDayBar(
                        metrics = uiState.capacity,
                        onDecrementHours = onDecrementHours,
                        onIncrementHours = onIncrementHours,
                        onToggleRealityTax = onToggleRealityTax,
                        onBalanceMyDay = onBalanceMyDay
                    )
                }

                // Rough Day Mode active banner
                item(key = "rough_day_banner") {
                    AnimatedVisibility(visible = roughDay) {
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = MaterialTheme.shapes.small,
                            color = colorScheme.secondaryContainer,
                            border = BorderStroke(1.dp, colorScheme.secondary)
                        ) {
                            Text(
                                text = stringResource(R.string.today_rough_day_active_banner),
                                style = MaterialTheme.typography.bodySmall,
                                color = colorScheme.onSecondaryContainer,
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
                            )
                        }
                    }
                }

                // Top 3 Priorities Pin Box
                item(key = "top_three_box") {
                    TopThreeBox(
                        pinnedItems = uiState.top3Items,
                        onToggleComplete = onToggleComplete,
                        onUnpin = onTogglePin,
                        onItemClick = onEditItem
                    )
                }

                // Empty State
                if (uiState.todayItems.isEmpty()) {
                    item(key = "today_empty_state") {
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 12.dp),
                            shape = MaterialTheme.shapes.medium,
                            color = colorScheme.surface,
                            border = BorderStroke(1.dp, colorScheme.outline)
                        ) {
                            Column(
                                modifier = Modifier.padding(24.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.CheckCircleOutline,
                                    contentDescription = null,
                                    modifier = Modifier.size(32.dp),
                                    tint = colorScheme.onSurfaceVariant
                                )
                                Text(
                                    text = stringResource(R.string.today_empty_title),
                                    style = MaterialTheme.typography.titleLarge,
                                    textAlign = TextAlign.Center
                                )
                                Text(
                                    text = stringResource(R.string.today_empty_subtitle),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = colorScheme.onSurfaceVariant,
                                    textAlign = TextAlign.Center
                                )
                            }
                        }
                    }
                }

                // Fixed Events Section
                if (unpinnedActiveEvents.isNotEmpty()) {
                    item(key = "header_events") {
                        SectionHeader(
                            title = stringResource(R.string.today_events_section),
                            count = unpinnedActiveEvents.size
                        )
                    }
                    items(items = unpinnedActiveEvents, key = { it.id }) { item ->
                        SwipeablePlannerItemCard(
                            item = item,
                            todayDate = uiState.todayDate,
                            onToggleComplete = { onToggleComplete(item) },
                            onDeferToTomorrow = { onDeferToTomorrow(item) },
                            onTogglePin = { onTogglePin(item) },
                            onClick = { onEditItem(item) }
                        )
                    }
                }

                // Tasks Section
                if (unpinnedActiveTasks.isNotEmpty()) {
                    item(key = "header_tasks") {
                        SectionHeader(
                            title = stringResource(R.string.today_tasks_section),
                            count = unpinnedActiveTasks.size
                        )
                    }
                    items(items = unpinnedActiveTasks, key = { it.id }) { item ->
                        SwipeablePlannerItemCard(
                            item = item,
                            todayDate = uiState.todayDate,
                            onToggleComplete = { onToggleComplete(item) },
                            onDeferToTomorrow = { onDeferToTomorrow(item) },
                            onTogglePin = { onTogglePin(item) },
                            onClick = { onEditItem(item) }
                        )
                    }
                }

                // Quick Notes Section (0 min)
                if (unpinnedActiveNotes.isNotEmpty()) {
                    item(key = "header_notes") {
                        SectionHeader(
                            title = "${stringResource(R.string.today_notes_section)} · 0m",
                            count = unpinnedActiveNotes.size
                        )
                    }
                    items(items = unpinnedActiveNotes, key = { it.id }) { item ->
                        SwipeablePlannerItemCard(
                            item = item,
                            todayDate = uiState.todayDate,
                            onToggleComplete = { onToggleComplete(item) },
                            onDeferToTomorrow = { onDeferToTomorrow(item) },
                            onTogglePin = { onTogglePin(item) },
                            onClick = { onEditItem(item) }
                        )
                    }
                }

                // Completed Section
                if (completedItems.isNotEmpty()) {
                    item(key = "header_completed") {
                        SectionHeader(
                            title = stringResource(R.string.today_completed_section),
                            count = completedItems.size
                        )
                    }
                    items(items = completedItems, key = { it.id }) { item ->
                        SwipeablePlannerItemCard(
                            item = item,
                            todayDate = uiState.todayDate,
                            onToggleComplete = { onToggleComplete(item) },
                            onDeferToTomorrow = { onDeferToTomorrow(item) },
                            onTogglePin = { onTogglePin(item) },
                            onClick = { onEditItem(item) }
                        )
                    }
                }

                // Subtle gesture legend + Tomorrow queue indicator
                item(key = "today_footer") {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 10.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        if (uiState.upcomingItems.isNotEmpty()) {
                            val totalQueuedMins = uiState.upcomingItems.sumOf { it.effectiveMinutes }
                            Text(
                                text = "${uiState.upcomingItems.size} item(s) queued for Tomorrow / Upcoming (${CapacityCalculator.formatDurationCompact(totalQueuedMins)})",
                                style = TabularMonoSmall,
                                color = colorScheme.onSurfaceVariant
                            )
                        }
                        Text(
                            text = if (uiState.isViewingToday) {
                                "Swipe right to complete · Swipe left to move to tomorrow"
                            } else {
                                "Swipe right to complete · Swipe left to move to next day"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = colorScheme.onSurfaceVariant.copy(alpha = 0.75f),
                            textAlign = TextAlign.Center
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                    }
                }
            }

            // Docked Rapid-Logging Quick-Add Bar (defaults new items to selectedDate)
            QuickAddBar(
                defaultDate = uiState.selectedDate,
                todayDate = uiState.todayDate,
                onSubmit = onQuickAdd,
                onOpenFullEditor = onOpenFullEditor,
                onNotificationPermissionDenied = onNotificationPermissionDenied,
                onNotifyMessage = onNotifyMessage,
                onBeforeExternalActivity = onBeforeExternalActivity,
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
            )
        }
    }
}

@Composable
private fun SectionHeader(title: String, count: Int) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 8.dp, bottom = 2.dp, start = 2.dp, end = 2.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(
            text = count.toString(),
            style = TabularMonoSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}
