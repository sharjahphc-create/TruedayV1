package com.elisha.trueday.app

import com.elisha.trueday.app.data.backup.BackupManager
import com.elisha.trueday.app.data.backup.TrueDayBackupPayload
import com.elisha.trueday.app.data.local.DayTemplateEntity
import com.elisha.trueday.app.data.local.PlannerDao
import com.elisha.trueday.app.data.local.PlannerItemEntity
import com.elisha.trueday.app.data.local.TemplateDao
import com.elisha.trueday.app.data.local.TrueDayDatabase
import com.elisha.trueday.app.data.local.toDomain
import com.elisha.trueday.app.data.local.toEntity
import com.elisha.trueday.app.domain.model.CapacityCalculator
import com.elisha.trueday.app.domain.model.DayTemplate
import com.elisha.trueday.app.domain.model.ItemType
import com.elisha.trueday.app.domain.model.PlannerItem
import com.elisha.trueday.app.domain.model.Priority
import com.elisha.trueday.app.domain.model.RepeatRule
import com.elisha.trueday.app.domain.model.SubtaskItem
import com.elisha.trueday.app.domain.model.TemplateItemSpec
import com.elisha.trueday.app.domain.model.UserSettings
import com.elisha.trueday.app.domain.model.WeekdayCapacity
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.time.DayOfWeek
import java.time.LocalDate

/**
 * Phase 2 JVM unit tests covering:
 * - Backup schema v1, v2, and v3 import/upgrade, too-new/empty/damaged rejection, and export-import parity
 * - Soft delete hiding items/templates from active queries while preserving rows in storage, Undo restore,
 *   lastModifiedEpochMs tracking, sample task soft delete, and 30-day safe purge
 * - Exported Room schema files (2.json & 3.json) and non-destructive migration invariants
 */
class TrueDayDataProtectionTest {

    private val json = Json {
        prettyPrint = true
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    private val baseDate = LocalDate.of(2026, 11, 27)

    // --- Backup Schema v1, v2, v3 & Error Handling Tests ---

    @Test
    fun `importing v1 v2 and v3 backups upgrades missing fields automatically`() {
        val createdCompleted = 1_700_000_000_000L
        val completedAt = 1_700_004_000_000L
        val createdActive = 1_700_001_000_000L
        val templateCreated = 1_700_002_000_000L

        // 1. Legacy v1 backup (single availableMinutes, no v2/v3 columns)
        val v1Json = """
            {
              "schemaVersion": 1,
              "appIdentifier": "TrueDay",
              "settings": {
                "availableMinutes": 390,
                "realityTaxEnabled": true
              },
              "items": [
                {
                  "id": "v1-done",
                  "title": "Done v1 task",
                  "isCompleted": true,
                  "createdAtEpochMs": $createdCompleted,
                  "completedAtEpochMs": $completedAt
                },
                {
                  "id": "v1-open",
                  "title": "Open v1 task",
                  "createdAtEpochMs": $createdActive
                }
              ],
              "templates": [
                {
                  "id": "v1-tpl",
                  "name": "Morning",
                  "createdAtEpochMs": $templateCreated
                }
              ]
            }
        """.trimIndent()

        val v1Payload = BackupManager.parseAndValidateJson(v1Json, json).getOrThrow()
        assertEquals(TrueDayBackupPayload.CURRENT_SCHEMA_VERSION, v1Payload.schemaVersion)
        DayOfWeek.entries.forEach { day ->
            assertEquals(390, v1Payload.settings.availableMinutesFor(day))
        }
        val v1Done = v1Payload.items.first { it.id == "v1-done" }
        assertEquals(completedAt, v1Done.lastModifiedEpochMs)
        assertFalse(v1Done.isDeleted)
        assertNull(v1Done.actualDurationMinutes)
        assertNull(v1Done.estimateAtCompletionMinutes)
        assertTrue(v1Done.isEstimateUserSet)

        val v1Open = v1Payload.items.first { it.id == "v1-open" }
        assertEquals(createdActive, v1Open.lastModifiedEpochMs)
        assertFalse(v1Open.isDeleted)
        assertTrue(v1Open.isEstimateUserSet)

        val v1Tpl = v1Payload.templates.first()
        assertEquals(templateCreated, v1Tpl.lastModifiedEpochMs)
        assertFalse(v1Tpl.isDeleted)

        // 2. Legacy v2 backup (weekdayCapacity present, no v3 columns)
        val v2Json = """
            {
              "schemaVersion": 2,
              "appIdentifier": "TrueDay",
              "settings": {
                "weekdayCapacity": {
                  "monday": 480,
                  "saturday": 150
                }
              },
              "items": [
                {
                  "id": "v2-item",
                  "title": "V2 task",
                  "isSample": true,
                  "createdAtEpochMs": $createdActive
                }
              ]
            }
        """.trimIndent()

        val v2Payload = BackupManager.parseAndValidateJson(v2Json, json).getOrThrow()
        assertEquals(480, v2Payload.settings.availableMinutesFor(DayOfWeek.MONDAY))
        assertEquals(150, v2Payload.settings.availableMinutesFor(DayOfWeek.SATURDAY))
        assertEquals(360, v2Payload.settings.availableMinutesFor(DayOfWeek.TUESDAY))
        val v2Item = v2Payload.items.first()
        assertEquals(createdActive, v2Item.lastModifiedEpochMs)
        assertTrue(v2Item.isSample)
        assertFalse(v2Item.isDeleted)
        assertTrue(v2Item.isEstimateUserSet)
        assertNull(v2Item.actualDurationMinutes)

        // 3. v3 backup with explicit v3 fields and partial missing fields
        val v3Json = """
            {
              "schemaVersion": 3,
              "appIdentifier": "TrueDay",
              "items": [
                {
                  "id": "v3-item",
                  "title": "V3 measured task",
                  "durationMinutes": 45,
                  "createdAtEpochMs": $createdActive,
                  "lastModifiedEpochMs": ${createdActive + 9000},
                  "actualDurationMinutes": 52,
                  "estimateAtCompletionMinutes": 45,
                  "isEstimateUserSet": false
                }
              ]
            }
        """.trimIndent()

        val v3Payload = BackupManager.parseAndValidateJson(v3Json, json).getOrThrow()
        val v3Item = v3Payload.items.first()
        assertEquals(createdActive + 9000, v3Item.lastModifiedEpochMs)
        assertEquals(52, v3Item.actualDurationMinutes)
        assertEquals(45, v3Item.estimateAtCompletionMinutes)
        assertFalse(v3Item.isEstimateUserSet)
        assertFalse(v3Item.isDeleted)
    }

    @Test
    fun `empty damaged wrong-app and too-new backup files fail cleanly with friendly message`() {
        val emptyResult = BackupManager.parseAndValidateJson("   ", json)
        assertTrue(emptyResult.isFailure)
        assertTrue(emptyResult.exceptionOrNull()!!.message!!.contains("empty", ignoreCase = true))

        val damagedResult = BackupManager.parseAndValidateJson("{not valid json!!!", json)
        assertTrue(damagedResult.isFailure)
        assertTrue(damagedResult.exceptionOrNull()!!.message!!.contains("No existing data was changed"))

        val wrongAppResult = BackupManager.parseAndValidateJson(
            """{"schemaVersion": 3, "appIdentifier": "SomeOtherApp"}""",
            json
        )
        assertTrue(wrongAppResult.isFailure)
        assertTrue(wrongAppResult.exceptionOrNull()!!.message!!.contains("TrueDay"))

        val tooNewResult = BackupManager.parseAndValidateJson(
            """{"schemaVersion": 4, "appIdentifier": "TrueDay"}""",
            json
        )
        assertTrue(tooNewResult.isFailure)
        val tooNewMsg = tooNewResult.exceptionOrNull()!!.message!!
        assertTrue(tooNewMsg.contains("newer version", ignoreCase = true))
        assertTrue(tooNewMsg.contains("4"))

        val invalidVersionResult = BackupManager.parseAndValidateJson(
            """{"schemaVersion": 0, "appIdentifier": "TrueDay"}""",
            json
        )
        assertTrue(invalidVersionResult.isFailure)
    }

    @Test
    fun `backup export then import round-trip yields identical data and excludes soft-deleted rows`() {
        val settings = UserSettings(
            availableMinutes = 420,
            weekdayCapacity = WeekdayCapacity(
                monday = 420,
                tuesday = 390,
                wednesday = 360,
                thursday = 330,
                friday = 300,
                saturday = 180,
                sunday = 120
            ),
            realityTaxEnabled = true,
            roughDayModeEnabled = false,
            hasCompletedOnboarding = true,
            symbolShortcutUseCount = 2,
            quickAddHintDismissed = true
        )

        val activeItem = PlannerItem(
            id = "active-1",
            title = "Write quarterly summary",
            notes = "Keep it concise",
            type = ItemType.TASK,
            dueDateIso = baseDate.toString(),
            scheduledTimeIso = "09:30",
            priority = Priority.HIGH,
            durationMinutes = 90,
            subtasks = listOf(SubtaskItem(id = "sub-1", title = "Gather numbers", isCompleted = true)),
            repeatRule = RepeatRule.WEEKLY,
            isPinnedTop3 = true,
            isCompleted = false,
            deferredCount = 1,
            createdAtEpochMs = 1_710_000_000_000L,
            completedAtEpochMs = null,
            isSample = false,
            lastModifiedEpochMs = 1_710_005_000_000L,
            isDeleted = false,
            actualDurationMinutes = 85,
            estimateAtCompletionMinutes = 90,
            isEstimateUserSet = true
        )

        val deletedItem = PlannerItem(
            id = "deleted-1",
            title = "Should not appear in export",
            dueDateIso = baseDate.toString(),
            createdAtEpochMs = 1_710_000_000_000L,
            lastModifiedEpochMs = 1_710_006_000_000L,
            isDeleted = true
        )

        val activeTemplate = DayTemplate(
            id = "tpl-1",
            name = "Focus Routine",
            items = listOf(
                TemplateItemSpec(
                    title = "Morning review",
                    durationMinutes = 30,
                    priority = Priority.HIGH,
                    isPinnedTop3 = true
                )
            ),
            createdAtEpochMs = 1_710_000_000_000L,
            lastModifiedEpochMs = 1_710_007_000_000L,
            isDeleted = false
        )

        val deletedTemplate = DayTemplate(
            id = "tpl-deleted",
            name = "Old deleted routine",
            createdAtEpochMs = 1_710_000_000_000L,
            lastModifiedEpochMs = 1_710_008_000_000L,
            isDeleted = true
        )

        val encoded = BackupManager.encodeBackup(
            settings = settings,
            items = listOf(activeItem, deletedItem),
            templates = listOf(activeTemplate, deletedTemplate),
            json = json
        )

        val decoded = BackupManager.parseAndValidateJson(encoded, json).getOrThrow()
        assertEquals(3, decoded.schemaVersion)
        assertEquals(settings, decoded.settings)
        assertEquals(listOf(activeItem), decoded.items)
        assertEquals(listOf(activeTemplate), decoded.templates)
    }

    // --- Soft Delete, Undo, Defensive Filtering & 30-Day Purge Tests ---

    @Test
    fun `soft-deleted items disappear from active lists and capacity math but remain in storage and support undo`() = runTest {
        val dao = InMemoryPlannerDao()
        val templateDao = InMemoryTemplateDao()
        val t0 = 1_720_000_000_000L
        val tDelete = t0 + 10_000L
        val tRestore = t0 + 20_000L

        val task1 = PlannerItem(
            id = "t1",
            title = "Prepare slides",
            dueDateIso = baseDate.toString(),
            durationMinutes = 60,
            createdAtEpochMs = t0,
            lastModifiedEpochMs = t0
        )
        val task2 = PlannerItem(
            id = "t2",
            title = "Send invoice",
            dueDateIso = baseDate.toString(),
            durationMinutes = 30,
            createdAtEpochMs = t0,
            lastModifiedEpochMs = t0
        )
        val sample = PlannerItem(
            id = "sample_task_1",
            title = "Sample item",
            dueDateIso = baseDate.toString(),
            durationMinutes = 15,
            isSample = true,
            createdAtEpochMs = t0,
            lastModifiedEpochMs = t0
        )
        dao.upsertItems(listOf(task1.toEntity(), task2.toEntity(), sample.toEntity()))

        // Soft delete task2 -> hidden from active list, still present in DB with updated lastModified
        dao.softDeleteItemById("t2", tDelete)
        assertEquals(listOf("t1", "sample_task_1"), dao.observeAllItems().first().map { it.id })
        assertNull(dao.getItemById("t2"))
        val rawDeleted = dao.getItemByIdIncludingDeleted("t2")
        assertNotNull(rawDeleted)
        assertTrue(rawDeleted!!.isDeleted)
        assertEquals(tDelete, rawDeleted.lastModifiedEpochMs)

        // Defensive check: CapacityCalculator ignores soft-deleted items even if passed directly
        val mixedItems = listOf(task1, rawDeleted.toDomain())
        val metrics = CapacityCalculator.calculate(
            todayItems = mixedItems,
            settings = UserSettings(availableMinutes = 120, realityTaxEnabled = false),
            date = baseDate
        )
        assertEquals(60, metrics.rawPlannedMinutes)

        // Undo restores task2 with fresh lastModified
        dao.restoreItemById("t2", tRestore)
        assertEquals(3, dao.getAllItemsSnapshot().size)
        val restored = dao.getItemById("t2")!!
        assertFalse(restored.isDeleted)
        assertEquals(tRestore, restored.lastModifiedEpochMs)

        // Sample task soft delete follows the exact same rule
        dao.softDeleteSampleItems(tRestore + 1000L)
        assertTrue(dao.getSampleItemsSnapshot().isEmpty())
        assertTrue(dao.getItemByIdIncludingDeleted("sample_task_1")!!.isDeleted)

        // Template soft delete + Undo
        val tpl = DayTemplate(
            id = "tpl-1",
            name = "Morning",
            createdAtEpochMs = t0,
            lastModifiedEpochMs = t0
        )
        templateDao.upsertTemplate(tpl.toEntity())
        templateDao.softDeleteTemplateById("tpl-1", tDelete)
        assertTrue(templateDao.observeAllTemplates().first().isEmpty())
        assertTrue(templateDao.getTemplateByIdIncludingDeleted("tpl-1")!!.isDeleted)
        templateDao.restoreTemplateById("tpl-1", tRestore)
        assertEquals(1, templateDao.getAllTemplatesSnapshot().size)
        assertEquals(tRestore, templateDao.getAllTemplatesSnapshot().first().lastModifiedEpochMs)
    }

    @Test
    fun `30-day soft-delete purge removes only expired deleted rows and keeps recent and active rows`() = runTest {
        val dao = InMemoryPlannerDao()
        val templateDao = InMemoryTemplateDao()
        val now = 1_750_000_000_000L
        val thirtyOneDaysAgo = now - (31L * 24L * 60L * 60L * 1000L)
        val tenDaysAgo = now - (10L * 24L * 60L * 60L * 1000L)
        val cutoff = now - TrueDayDatabase.SOFT_DELETE_RETENTION_MS

        dao.upsertItems(
            listOf(
                PlannerItem(id = "active", title = "Active old", createdAtEpochMs = thirtyOneDaysAgo, lastModifiedEpochMs = thirtyOneDaysAgo, isDeleted = false).toEntity(),
                PlannerItem(id = "deleted-recent", title = "Recent delete", createdAtEpochMs = thirtyOneDaysAgo, lastModifiedEpochMs = tenDaysAgo, isDeleted = true).toEntity(),
                PlannerItem(id = "deleted-expired", title = "Expired delete", createdAtEpochMs = thirtyOneDaysAgo, lastModifiedEpochMs = thirtyOneDaysAgo, isDeleted = true).toEntity()
            )
        )
        templateDao.upsertTemplates(
            listOf(
                DayTemplate(id = "tpl-active", name = "Active", createdAtEpochMs = thirtyOneDaysAgo, lastModifiedEpochMs = thirtyOneDaysAgo, isDeleted = false).toEntity(),
                DayTemplate(id = "tpl-expired", name = "Expired", createdAtEpochMs = thirtyOneDaysAgo, lastModifiedEpochMs = thirtyOneDaysAgo, isDeleted = true).toEntity()
            )
        )

        val purgedItems = dao.purgeSoftDeletedOlderThan(cutoff)
        val purgedTemplates = templateDao.purgeSoftDeletedOlderThan(cutoff)

        assertEquals(1, purgedItems)
        assertEquals(1, purgedTemplates)
        assertNotNull(dao.getItemByIdIncludingDeleted("active"))
        assertNotNull(dao.getItemByIdIncludingDeleted("deleted-recent"))
        assertNull(dao.getItemByIdIncludingDeleted("deleted-expired"))
        assertNotNull(templateDao.getTemplateByIdIncludingDeleted("tpl-active"))
        assertNull(templateDao.getTemplateByIdIncludingDeleted("tpl-expired"))
    }

    @Test
    fun `exported Room v2 and v3 schema files exist and AppModule has no destructive migration fallback`() {
        val schemaDir = listOf(
            File("schemas/com.elisha.trueday.app.data.local.TrueDayDatabase"),
            File("app/schemas/com.elisha.trueday.app.data.local.TrueDayDatabase")
        ).firstOrNull { it.exists() && it.isDirectory }
        assertNotNull("Expected Room schema export directory to exist", schemaDir)

        val schema2 = File(schemaDir!!, "2.json")
        val schema3 = File(schemaDir, "3.json")
        assertTrue("Expected exported 2.json schema file", schema2.exists())
        assertTrue("Expected exported 3.json schema file", schema3.exists())

        val schema3Text = schema3.readText()
        listOf(
            "lastModifiedEpochMs",
            "isDeleted",
            "actualDurationMinutes",
            "estimateAtCompletionMinutes",
            "isEstimateUserSet"
        ).forEach { col ->
            assertTrue("Expected column $col in 3.json", schema3Text.contains(col))
        }

        // Verify MIGRATION_2_3 covers every required backfill and column
        assertEquals(2, TrueDayDatabase.MIGRATION_2_3.startVersion)
        assertEquals(3, TrueDayDatabase.MIGRATION_2_3.endVersion)
        val migrationSql = TrueDayDatabase.MIGRATION_2_3_STATEMENTS.joinToString("\n")
        assertTrue(migrationSql.contains("COALESCE(completedAtEpochMs, createdAtEpochMs)"))
        assertTrue(migrationSql.contains("isEstimateUserSet INTEGER NOT NULL DEFAULT 1"))
        assertTrue(migrationSql.contains("ALTER TABLE day_templates ADD COLUMN isDeleted"))

        // Verify AppModule never uses fallbackToDestructiveMigration
        val appModuleFile = listOf(
            File("src/main/java/com/elisha/trueday/app/di/AppModule.kt"),
            File("app/src/main/java/com/elisha/trueday/app/di/AppModule.kt")
        ).firstOrNull { it.exists() }
        assertNotNull(appModuleFile)
        val appModuleSource = appModuleFile!!.readText()
        assertFalse(
            "AppModule must not use fallbackToDestructiveMigration",
            appModuleSource.contains("fallbackToDestructiveMigration")
        )
        assertTrue(appModuleSource.contains("MIGRATION_1_2"))
        assertTrue(appModuleSource.contains("MIGRATION_2_3"))
    }

    // --- Lightweight in-memory DAO fakes matching Room DAO SQL semantics ---

    private class InMemoryPlannerDao : PlannerDao {
        private val store = MutableStateFlow<Map<String, PlannerItemEntity>>(emptyMap())

        override fun observeAllItems(): Flow<List<PlannerItemEntity>> =
            store.map { map ->
                map.values
                    .filter { !it.isDeleted }
                    .sortedWith(compareBy<PlannerItemEntity>({ it.isCompleted }, { it.createdAtEpochMs }))
            }

        override fun observeItemsInDateRange(startIso: String, endIso: String): Flow<List<PlannerItemEntity>> =
            store.map { map ->
                map.values
                    .filter { !it.isDeleted && it.dueDateIso != null && it.dueDateIso >= startIso && it.dueDateIso <= endIso }
                    .sortedWith(compareBy<PlannerItemEntity>({ it.dueDateIso }, { it.isCompleted }, { it.createdAtEpochMs }))
            }

        override fun observeUnscheduledInboxItems(): Flow<List<PlannerItemEntity>> =
            store.map { map ->
                map.values
                    .filter { !it.isDeleted && it.dueDateIso == null && !it.isCompleted && it.repeatRule == RepeatRule.NONE }
                    .sortedByDescending { it.createdAtEpochMs }
            }

        override suspend fun getAllItemsSnapshot(): List<PlannerItemEntity> =
            store.value.values.filter { !it.isDeleted }.sortedBy { it.createdAtEpochMs }

        override suspend fun getItemById(id: String): PlannerItemEntity? =
            store.value[id]?.takeIf { !it.isDeleted }

        override suspend fun getItemByIdIncludingDeleted(id: String): PlannerItemEntity? =
            store.value[id]

        override suspend fun getSoftDeletedItemsSnapshot(): List<PlannerItemEntity> =
            store.value.values.filter { it.isDeleted }.sortedByDescending { it.lastModifiedEpochMs }

        override suspend fun upsertItem(item: PlannerItemEntity) {
            store.value = store.value + (item.id to item)
        }

        override suspend fun upsertItems(items: List<PlannerItemEntity>) {
            store.value = store.value + items.associateBy { it.id }
        }

        override suspend fun softDeleteItemById(id: String, modifiedAtEpochMs: Long) {
            val current = store.value[id] ?: return
            store.value = store.value + (id to current.copy(isDeleted = true, lastModifiedEpochMs = modifiedAtEpochMs))
        }

        override suspend fun softDeleteItemsByIds(ids: List<String>, modifiedAtEpochMs: Long) {
            val updated = store.value.toMutableMap()
            ids.forEach { id ->
                updated[id]?.let { updated[id] = it.copy(isDeleted = true, lastModifiedEpochMs = modifiedAtEpochMs) }
            }
            store.value = updated
        }

        override suspend fun restoreItemById(id: String, modifiedAtEpochMs: Long) {
            val current = store.value[id] ?: return
            store.value = store.value + (id to current.copy(isDeleted = false, lastModifiedEpochMs = modifiedAtEpochMs))
        }

        override suspend fun restoreItemsByIds(ids: List<String>, modifiedAtEpochMs: Long) {
            val updated = store.value.toMutableMap()
            ids.forEach { id ->
                updated[id]?.let { updated[id] = it.copy(isDeleted = false, lastModifiedEpochMs = modifiedAtEpochMs) }
            }
            store.value = updated
        }

        override suspend fun getSampleItemsSnapshot(): List<PlannerItemEntity> =
            store.value.values.filter { it.isSample && !it.isDeleted }.sortedBy { it.createdAtEpochMs }

        override suspend fun softDeleteSampleItems(modifiedAtEpochMs: Long) {
            store.value = store.value.mapValues { (_, v) ->
                if (v.isSample && !v.isDeleted) v.copy(isDeleted = true, lastModifiedEpochMs = modifiedAtEpochMs) else v
            }
        }

        override suspend fun purgeSoftDeletedOlderThan(cutoffEpochMs: Long): Int {
            val toRemove = store.value.values.filter { it.isDeleted && it.lastModifiedEpochMs < cutoffEpochMs }.map { it.id }
            store.value = store.value - toRemove.toSet()
            return toRemove.size
        }

        override suspend fun clearAll() {
            store.value = emptyMap()
        }
    }

    private class InMemoryTemplateDao : TemplateDao {
        private val store = MutableStateFlow<Map<String, DayTemplateEntity>>(emptyMap())

        override fun observeAllTemplates(): Flow<List<DayTemplateEntity>> =
            store.map { map -> map.values.filter { !it.isDeleted }.sortedByDescending { it.createdAtEpochMs } }

        override suspend fun getAllTemplatesSnapshot(): List<DayTemplateEntity> =
            store.value.values.filter { !it.isDeleted }.sortedByDescending { it.createdAtEpochMs }

        override suspend fun getTemplateByIdIncludingDeleted(id: String): DayTemplateEntity? =
            store.value[id]

        override suspend fun getSoftDeletedTemplatesSnapshot(): List<DayTemplateEntity> =
            store.value.values.filter { it.isDeleted }.sortedByDescending { it.lastModifiedEpochMs }

        override suspend fun upsertTemplate(template: DayTemplateEntity) {
            store.value = store.value + (template.id to template)
        }

        override suspend fun upsertTemplates(templates: List<DayTemplateEntity>) {
            store.value = store.value + templates.associateBy { it.id }
        }

        override suspend fun softDeleteTemplateById(id: String, modifiedAtEpochMs: Long) {
            val current = store.value[id] ?: return
            store.value = store.value + (id to current.copy(isDeleted = true, lastModifiedEpochMs = modifiedAtEpochMs))
        }

        override suspend fun restoreTemplateById(id: String, modifiedAtEpochMs: Long) {
            val current = store.value[id] ?: return
            store.value = store.value + (id to current.copy(isDeleted = false, lastModifiedEpochMs = modifiedAtEpochMs))
        }

        override suspend fun purgeSoftDeletedOlderThan(cutoffEpochMs: Long): Int {
            val toRemove = store.value.values.filter { it.isDeleted && it.lastModifiedEpochMs < cutoffEpochMs }.map { it.id }
            store.value = store.value - toRemove.toSet()
            return toRemove.size
        }

        override suspend fun clearAll() {
            store.value = emptyMap()
        }
    }
}
