package com.example.data.backup

import android.content.Context
import android.net.Uri
import com.example.domain.model.CapacityCalculator
import com.example.domain.model.DayTemplate
import com.example.domain.model.ItemType
import com.example.domain.model.PlannerItem
import com.example.domain.model.UserSettings
import com.example.domain.model.WeekdayCapacity
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.time.LocalDate
import java.time.LocalTime
import javax.inject.Inject
import javax.inject.Singleton

@Serializable
data class TrueDayBackupPayload(
    val schemaVersion: Int = CURRENT_SCHEMA_VERSION,
    val appIdentifier: String = APP_IDENTIFIER,
    val exportedAtEpochMs: Long = System.currentTimeMillis(),
    val settings: UserSettings = UserSettings(weekdayCapacity = WeekdayCapacity.default()),
    val items: List<PlannerItem> = emptyList(),
    val templates: List<DayTemplate> = emptyList()
) {
    companion object {
        const val MIN_SUPPORTED_SCHEMA_VERSION = 1
        const val CURRENT_SCHEMA_VERSION = 2
        const val APP_IDENTIFIER = "TrueDay"
    }
}

data class BackupSummary(
    val itemCount: Int,
    val templateCount: Int
)

@Singleton
class BackupManager @Inject constructor(
    @ApplicationContext private val context: Context,
    private val json: Json
) {

    suspend fun exportToUri(
        uri: Uri,
        settings: UserSettings,
        items: List<PlannerItem>,
        templates: List<DayTemplate>
    ): Result<BackupSummary> = withContext(Dispatchers.IO) {
        runCatching {
            val encoded = encodeBackup(
                settings = settings,
                items = items,
                templates = templates,
                json = json
            )
            context.contentResolver.openOutputStream(uri)?.use { stream ->
                stream.write(encoded.toByteArray(Charsets.UTF_8))
                stream.flush()
            } ?: error("Could not open destination file for writing.")

            BackupSummary(itemCount = items.size, templateCount = templates.size)
        }
    }

    suspend fun parseAndValidateFromUri(uri: Uri): Result<TrueDayBackupPayload> = withContext(Dispatchers.IO) {
        runCatching {
            val rawText = context.contentResolver.openInputStream(uri)?.use { stream ->
                stream.bufferedReader(Charsets.UTF_8).readText()
            } ?: error("Could not open selected file for reading.")

            parseAndValidateJson(rawText, json).getOrThrow()
        }
    }

    companion object {
        private const val MAX_BACKUP_BYTES = 5 * 1024 * 1024 // 5 MB guardrail

        fun encodeBackup(
            settings: UserSettings,
            items: List<PlannerItem>,
            templates: List<DayTemplate>,
            json: Json
        ): String {
            val normalizedCapacity = settings.effectiveWeekdayCapacity.clamped(
                CapacityCalculator.MIN_AVAILABLE_MINUTES,
                CapacityCalculator.MAX_AVAILABLE_MINUTES
            )
            val normalizedSettings = settings.copy(
                availableMinutes = normalizedCapacity.monday,
                weekdayCapacity = normalizedCapacity
            )
            val payload = TrueDayBackupPayload(
                schemaVersion = TrueDayBackupPayload.CURRENT_SCHEMA_VERSION,
                appIdentifier = TrueDayBackupPayload.APP_IDENTIFIER,
                exportedAtEpochMs = System.currentTimeMillis(),
                settings = normalizedSettings,
                items = items,
                templates = templates
            )
            return json.encodeToString(payload)
        }

        fun parseAndValidateJson(
            rawText: String,
            json: Json
        ): Result<TrueDayBackupPayload> = runCatching {
            if (rawText.isBlank()) {
                error("Selected JSON file is empty.")
            }
            if (rawText.length > MAX_BACKUP_BYTES) {
                error("Backup file is too large to import safely.")
            }

            val parsed = try {
                json.decodeFromString<TrueDayBackupPayload>(rawText)
            } catch (_: Exception) {
                error("This file is not a valid TrueDay JSON backup.")
            }

            if (parsed.appIdentifier != TrueDayBackupPayload.APP_IDENTIFIER) {
                error("Unrecognized backup format. Expected a TrueDay backup file.")
            }
            if (parsed.schemaVersion !in TrueDayBackupPayload.MIN_SUPPORTED_SCHEMA_VERSION..TrueDayBackupPayload.CURRENT_SCHEMA_VERSION) {
                error("Unsupported backup schema version (${parsed.schemaVersion}).")
            }

            val sanitizedItems = parsed.items.mapIndexed { index, item ->
                if (item.id.isBlank() || item.title.isBlank()) {
                    error("Backup contains an invalid task entry at position ${index + 1}.")
                }
                item.dueDateIso?.let { iso ->
                    if (runCatching { LocalDate.parse(iso) }.isFailure) {
                        error("Backup contains an invalid date \"$iso\" for \"${item.title}\".")
                    }
                }
                item.scheduledTimeIso?.let { iso ->
                    if (runCatching { LocalTime.parse(iso) }.isFailure) {
                        error("Backup contains an invalid time \"$iso\" for \"${item.title}\".")
                    }
                }
                item.copy(
                    title = item.title.trim(),
                    durationMinutes = if (item.type == ItemType.NOTE) 0 else item.durationMinutes.coerceIn(0, 480),
                    deferredCount = item.deferredCount.coerceAtLeast(0)
                )
            }

            val sanitizedTemplates = parsed.templates.mapIndexed { index, template ->
                if (template.id.isBlank() || template.name.isBlank()) {
                    error("Backup contains an invalid template at position ${index + 1}.")
                }
                template.copy(
                    name = template.name.trim(),
                    items = template.items.filter { it.title.isNotBlank() }.map { spec ->
                        spec.copy(
                            title = spec.title.trim(),
                            durationMinutes = if (spec.type == ItemType.NOTE) 0 else spec.durationMinutes.coerceIn(0, 480)
                        )
                    }
                )
            }

            // Both v1 single-value backups (weekdayCapacity == null) and v2 7-weekday backups
            // resolve cleanly into clamped 7-weekday capacity while tolerating missing fields.
            val clampedLegacy = parsed.settings.availableMinutes.coerceIn(
                CapacityCalculator.MIN_AVAILABLE_MINUTES,
                CapacityCalculator.MAX_AVAILABLE_MINUTES
            )
            val resolvedCapacity = (
                parsed.settings.weekdayCapacity ?: WeekdayCapacity.uniform(clampedLegacy)
            ).clamped(
                CapacityCalculator.MIN_AVAILABLE_MINUTES,
                CapacityCalculator.MAX_AVAILABLE_MINUTES
            )

            val sanitizedSettings = parsed.settings.copy(
                availableMinutes = resolvedCapacity.monday,
                weekdayCapacity = resolvedCapacity
            )

            parsed.copy(
                settings = sanitizedSettings,
                items = sanitizedItems,
                templates = sanitizedTemplates
            )
        }
    }
}
