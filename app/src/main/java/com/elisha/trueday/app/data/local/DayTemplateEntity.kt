package com.elisha.trueday.app.data.local

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.PrimaryKey
import com.elisha.trueday.app.domain.model.DayTemplate
import com.elisha.trueday.app.domain.model.TemplateItemSpec

@Entity(tableName = "day_templates")
data class DayTemplateEntity(
    @PrimaryKey
    val id: String,
    val name: String,
    val items: List<TemplateItemSpec>,
    val createdAtEpochMs: Long,
    @ColumnInfo(defaultValue = "0")
    val lastModifiedEpochMs: Long = createdAtEpochMs,
    @ColumnInfo(defaultValue = "0")
    val isDeleted: Boolean = false
)

fun DayTemplateEntity.toDomain(): DayTemplate = DayTemplate(
    id = id,
    name = name,
    items = items,
    createdAtEpochMs = createdAtEpochMs,
    lastModifiedEpochMs = lastModifiedEpochMs,
    isDeleted = isDeleted
)

fun DayTemplate.toEntity(): DayTemplateEntity = DayTemplateEntity(
    id = id,
    name = name,
    items = items,
    createdAtEpochMs = createdAtEpochMs,
    lastModifiedEpochMs = if (lastModifiedEpochMs > 0L) lastModifiedEpochMs else createdAtEpochMs,
    isDeleted = isDeleted
)
