package com.example.data.local

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.PrimaryKey
import com.example.domain.model.ItemType
import com.example.domain.model.PlannerItem
import com.example.domain.model.Priority
import com.example.domain.model.RepeatRule
import com.example.domain.model.SubtaskItem

@Entity(tableName = "planner_items")
data class PlannerItemEntity(
    @PrimaryKey
    val id: String,
    val title: String,
    val notes: String,
    val type: ItemType,
    val dueDateIso: String?,
    val scheduledTimeIso: String?,
    val priority: Priority,
    val durationMinutes: Int,
    val subtasks: List<SubtaskItem>,
    val repeatRule: RepeatRule,
    val isPinnedTop3: Boolean,
    val isCompleted: Boolean,
    val deferredCount: Int,
    val createdAtEpochMs: Long,
    val completedAtEpochMs: Long?,
    @ColumnInfo(defaultValue = "0")
    val isSample: Boolean = false
)

fun PlannerItemEntity.toDomain(): PlannerItem = PlannerItem(
    id = id,
    title = title,
    notes = notes,
    type = type,
    dueDateIso = dueDateIso,
    scheduledTimeIso = scheduledTimeIso,
    priority = priority,
    durationMinutes = durationMinutes,
    subtasks = subtasks,
    repeatRule = repeatRule,
    isPinnedTop3 = isPinnedTop3,
    isCompleted = isCompleted,
    deferredCount = deferredCount,
    createdAtEpochMs = createdAtEpochMs,
    completedAtEpochMs = completedAtEpochMs,
    isSample = isSample
)

fun PlannerItem.toEntity(): PlannerItemEntity = PlannerItemEntity(
    id = id,
    title = title,
    notes = notes,
    type = type,
    dueDateIso = dueDateIso,
    scheduledTimeIso = scheduledTimeIso,
    priority = priority,
    durationMinutes = if (type == ItemType.NOTE) 0 else durationMinutes.coerceIn(0, 480),
    subtasks = subtasks,
    repeatRule = repeatRule,
    isPinnedTop3 = isPinnedTop3,
    isCompleted = isCompleted,
    deferredCount = deferredCount,
    createdAtEpochMs = createdAtEpochMs,
    completedAtEpochMs = completedAtEpochMs,
    isSample = isSample
)
