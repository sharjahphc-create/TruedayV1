package com.elisha.trueday.app.data.local

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.PrimaryKey
import com.elisha.trueday.app.domain.model.ItemType
import com.elisha.trueday.app.domain.model.PlannerItem
import com.elisha.trueday.app.domain.model.Priority
import com.elisha.trueday.app.domain.model.RepeatRule
import com.elisha.trueday.app.domain.model.SubtaskItem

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
    val isSample: Boolean = false,
    @ColumnInfo(defaultValue = "0")
    val lastModifiedEpochMs: Long = completedAtEpochMs ?: createdAtEpochMs,
    @ColumnInfo(defaultValue = "0")
    val isDeleted: Boolean = false,
    val actualDurationMinutes: Int? = null,
    val estimateAtCompletionMinutes: Int? = null,
    @ColumnInfo(defaultValue = "1")
    val isEstimateUserSet: Boolean = true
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
    isSample = isSample,
    lastModifiedEpochMs = lastModifiedEpochMs,
    isDeleted = isDeleted,
    actualDurationMinutes = actualDurationMinutes,
    estimateAtCompletionMinutes = estimateAtCompletionMinutes,
    isEstimateUserSet = isEstimateUserSet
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
    isSample = isSample,
    lastModifiedEpochMs = if (lastModifiedEpochMs > 0L) lastModifiedEpochMs else (completedAtEpochMs ?: createdAtEpochMs),
    isDeleted = isDeleted,
    actualDurationMinutes = actualDurationMinutes,
    estimateAtCompletionMinutes = estimateAtCompletionMinutes,
    isEstimateUserSet = isEstimateUserSet
)
