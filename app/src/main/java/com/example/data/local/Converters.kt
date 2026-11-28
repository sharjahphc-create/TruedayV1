package com.example.data.local

import androidx.room.TypeConverter
import com.example.domain.model.ItemType
import com.example.domain.model.Priority
import com.example.domain.model.RepeatRule
import com.example.domain.model.SubtaskItem
import com.example.domain.model.TemplateItemSpec
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

class Converters {

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    @TypeConverter
    fun fromItemType(value: ItemType): String = value.name

    @TypeConverter
    fun toItemType(value: String): ItemType =
        runCatching { ItemType.valueOf(value) }.getOrDefault(ItemType.TASK)

    @TypeConverter
    fun fromPriority(value: Priority): String = value.name

    @TypeConverter
    fun toPriority(value: String): Priority =
        runCatching { Priority.valueOf(value) }.getOrDefault(Priority.MEDIUM)

    @TypeConverter
    fun fromRepeatRule(value: RepeatRule): String = value.name

    @TypeConverter
    fun toRepeatRule(value: String): RepeatRule =
        runCatching { RepeatRule.valueOf(value) }.getOrDefault(RepeatRule.NONE)

    @TypeConverter
    fun fromSubtaskList(list: List<SubtaskItem>): String =
        runCatching { json.encodeToString(list) }.getOrDefault("[]")

    @TypeConverter
    fun toSubtaskList(raw: String): List<SubtaskItem> =
        runCatching { json.decodeFromString<List<SubtaskItem>>(raw) }.getOrDefault(emptyList())

    @TypeConverter
    fun fromTemplateItemSpecList(list: List<TemplateItemSpec>): String =
        runCatching { json.encodeToString(list) }.getOrDefault("[]")

    @TypeConverter
    fun toTemplateItemSpecList(raw: String): List<TemplateItemSpec> =
        runCatching { json.decodeFromString<List<TemplateItemSpec>>(raw) }.getOrDefault(emptyList())
}
