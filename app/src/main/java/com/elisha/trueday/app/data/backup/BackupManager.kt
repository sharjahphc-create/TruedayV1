package com.elisha.trueday.app.data.backup

import android.content.Context
import android.net.Uri
import com.elisha.trueday.app.domain.model.CapacityCalculator
import com.elisha.trueday.app.domain.model.DayTemplate
import com.elisha.trueday.app.domain.model.ItemType
import com.elisha.trueday.app.domain.model.PlannerItem
import com.elisha.trueday.app.domain.model.UserSettings
import com.elisha.trueday.app.domain.model.WeekdayCapacity
import com.elisha.trueday.app.domain.time.TrueDayClock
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
    val exportedAtEpochMs: Long = 0L,
    val settings: UserSettings = UserSettings(weekdayCapacity = WeekdayCapacity.default()),
    val items: List<PlannerItem> = emptyList(),
    val templates: List<DayTemplate> = emptyList()
) {
    companion object {
        const val MIN_SUPPORTED_SCHEMA_VERSION = 1
        const val CURRENT_SCHEMA_VERSION = 3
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
    private val json: Json,
    private val clock: TrueDayClock
) {

    suspend fun exportToUri(
        uri: Uri,
        settings: UserSettings,
        items: List<PlannerItem>,
        templates: List<DayTemplate>
    ): Result<BackupSummary> = withContext(Dispatchers.IO) {
        runCatching {
            val activeItems = items.filterNot { it.isDeleted }
            val activeTemplates = templates.filterNot { it.isDeleted }
            val encoded = encodeBackup(
                settings = settings,
                items = activeItems,
                templates = activeTemplates,
                json = json,
                exportedAtEpochMs = clock.nowEpochMs()
            )
            context.contentResolver.openOutputStream(uri)?.use { stream ->
                stream.write(encoded.toByteArray(Charsets.UTF_8))
                stream.flush()
            } ?: error("Could not open destination file for writing.")

            BackupSummary(itemCount = activeItems.size, templateCount = activeTemplates.size)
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
            json: Json,
            exportedAtEpochMs: Long = 0L
        ): String {
            val normalizedCapacity = settings.effectiveWeekdayCapacity.clamped(
                CapacityCalculator.MIN_AVAILABLE_MINUTES,
                CapacityCalculator.MAX_AVAILABLE_MINUTES
            )
            val normalizedSettings = settings.copy(
                availableMinutes = normalizedCapacity.monday,
                weekdayCapacity = normalizedCapacity,
                dayStartHour = TrueDayClock.clampDayStartHour(settings.dayStartHour)
            )
            val activeItems = items
                .filterNot { it.isDeleted }
                .map { item ->
                    item.copy(
                        lastModifiedEpochMs = if (item.lastModifiedEpochMs > 0L) {
                            item.lastModifiedEpochMs
                        } else {
                            item.completedAtEpochMs ?: item.createdAtEpochMs
                        },
                        isDeleted = false
                    )
                }
            val activeTemplates = templates
                .filterNot { it.isDeleted }
                .map { template ->
                    template.copy(
                        lastModifiedEpochMs = if (template.lastModifiedEpochMs > 0L) {
                            template.lastModifiedEpochMs
                        } else {
                            template.createdAtEpochMs
                        },
                        isDeleted = false
                    )
                }
            val payload = TrueDayBackupPayload(
                schemaVersion = TrueDayBackupPayload.CURRENT_SCHEMA_VERSION,
                appIdentifier = TrueDayBackupPayload.APP_IDENTIFIER,
                exportedAtEpochMs = exportedAtEpochMs,
                settings = normalizedSettings,
                items = activeItems,
                templates = activeTemplates
            )
            return json.encodeToString(payload)
        }

        fun parseAndValidateJson(
            rawText: String,
            json: Json
        ): Result<TrueDayBackupPayload> = runCatching {
            if (rawText.isBlank()) {
                error("Selected backup file is empty. No existing data was changed.")
            }
            if (rawText.length > MAX_BACKUP_BYTES) {
                error("Backup file is too large to import safely. No existing data was changed.")
            }

            val parsed = try {
                json.decodeFromString<TrueDayBackupPayload>(rawText)
            } catch (_: Exception) {
                error("This file could not be read as a valid TrueDay backup. No existing data was changed.")
            }

            if (parsed.appIdentifier != TrueDayBackupPayload.APP_IDENTIFIER) {
                error("Unrecognized backup format. Expected a TrueDay backup file. No existing data was changed.")
            }
            if (parsed.schemaVersion > TrueDayBackupPayload.CURRENT_SCHEMA_VERSION) {
                error(
                    "This backup was created by a newer version of TrueDay (backup version ${parsed.schemaVersion}). " +
                        "Please update TrueDay before importing it. No existing data was changed."
                )
            }
            if (parsed.schemaVersion < TrueDayBackupPayload.MIN_SUPPORTED_SCHEMA_VERSION) {
                error(
                    "This backup file has an invalid version number (${parsed.schemaVersion}) " +
                        "and cannot be imported. No existing data was changed."
                )
            }

            val sanitizedItems = parsed.items.mapIndexed { index, item ->
                if (item.id.isBlank() || item.title.isBlank()) {
                    error("Backup contains an invalid task entry at position ${index + 1}. No existing data was changed.")
                }
                item.dueDateIso?.let { iso ->
                    if (runCatching { LocalDate.parse(iso) }.isFailure) {
                        error("Backup contains an invalid date \"$iso\" for \"${item.title}\". No existing data was changed.")
                    }
                }
                item.scheduledTimeIso?.let { iso ->
                    if (runCatching { LocalTime.parse(iso) }.isFailure) {
                        error("Backup contains an invalid time \"$iso\" for \"${item.title}\". No existing data was changed.")
                    }
                }
                val resolvedLastModified = if (item.lastModifiedEpochMs > 0L) {
                    item.lastModifiedEpochMs
                } else {
                    item.completedAtEpochMs ?: item.createdAtEpochMs
                }
                item.copy(
                    title = item.title.trim(),
                    durationMinutes = if (item.type == ItemType.NOTE) 0 else item.durationMinutes.coerceIn(0, 480),
                    deferredCount = item.deferredCount.coerceAtLeast(0),
                    lastModifiedEpochMs = resolvedLastModified,
                    actualDurationMinutes = item.actualDurationMinutes?.coerceIn(0, 1440),
                    estimateAtCompletionMinutes = item.estimateAtCompletionMinutes?.coerceIn(0, 480)
                )
            }

            val sanitizedTemplates = parsed.templates.mapIndexed { index, template ->
                if (template.id.isBlank() || template.name.isBlank()) {
                    error("Backup contains an invalid template at position ${index + 1}. No existing data was changed.")
                }
                val resolvedLastModified = if (template.lastModifiedEpochMs > 0L) {
                    template.lastModifiedEpochMs
                } else {
                    template.createdAtEpochMs
                }
                template.copy(
                    name = template.name.trim(),
                    items = template.items.filter { it.title.isNotBlank() }.map { spec ->
                        spec.copy(
                            title = spec.title.trim(),
                            durationMinutes = if (spec.type == ItemType.NOTE) 0 else spec.durationMinutes.coerceIn(0, 480)
                        )
                    },
                    lastModifiedEpochMs = resolvedLastModified
                )
            }

            // Accepts v1 (single availableMinutes), v2 (7-weekday), and v3 (v2 + soft-delete/history/dayStartHour)
            // while tolerating missing optional fields gracefully.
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
                weekdayCapacity = resolvedCapacity,
                dayStartHour = TrueDayClock.clampDayStartHour(parsed.settings.dayStartHour)
            )

            parsed.copy(
                schemaVersion = TrueDayBackupPayload.CURRENT_SCHEMA_VERSION,
                settings = sanitizedSettings,
                items = sanitizedItems,
                templates = sanitizedTemplates
            )
        }
    }
}
