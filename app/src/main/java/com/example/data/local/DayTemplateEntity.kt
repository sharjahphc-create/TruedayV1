package com.example.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey
import com.example.domain.model.DayTemplate
import com.example.domain.model.TemplateItemSpec

@Entity(tableName = "day_templates")
data class DayTemplateEntity(
    @PrimaryKey
    val id: String,
    val name: String,
    val items: List<TemplateItemSpec>,
    val createdAtEpochMs: Long
)

fun DayTemplateEntity.toDomain(): DayTemplate = DayTemplate(
    id = id,
    name = name,
    items = items,
    createdAtEpochMs = createdAtEpochMs
)

fun DayTemplate.toEntity(): DayTemplateEntity = DayTemplateEntity(
    id = id,
    name = name,
    items = items,
    createdAtEpochMs = createdAtEpochMs
)
