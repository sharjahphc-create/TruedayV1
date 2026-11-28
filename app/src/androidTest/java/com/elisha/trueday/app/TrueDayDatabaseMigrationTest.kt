package com.elisha.trueday.app

import android.content.ContentValues
import android.database.sqlite.SQLiteDatabase
import androidx.room.Room
import androidx.room.testing.MigrationTestHelper
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.elisha.trueday.app.data.local.TrueDayDatabase
import com.elisha.trueday.app.data.local.toDomain
import com.elisha.trueday.app.data.local.toEntity
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Real Room migration and soft-delete instrumented tests using Room's MigrationTestHelper.
 * Runs on an Android device or emulator via:
 *   ./gradlew :app:connectedDebugAndroidTest --tests "com.elisha.trueday.app.TrueDayDatabaseMigrationTest"
 */
@RunWith(AndroidJUnit4::class)
class TrueDayDatabaseMigrationTest {

    private val testDbName = "trueday_migration_test.db"

    @get:Rule
    val helper: MigrationTestHelper = MigrationTestHelper(
        InstrumentationRegistry.getInstrumentation(),
        TrueDayDatabase::class.java
    )

    @Test
    fun migrate2To3_preservesAllRowsAndBackfillsNewColumns() {
        val createdCompleted = 1_700_000_000_000L
        val completedTime = 1_700_005_000_000L
        val createdActive = 1_700_001_000_000L
        val createdSample = 1_700_002_000_000L
        val createdTemplate = 1_700_003_000_000L

        // 1. Build a real version 2 SQLite database from exported schema 2.json
        helper.createDatabase(testDbName, 2).apply {
            insert(
                "planner_items",
                SQLiteDatabase.CONFLICT_ABORT,
                ContentValues().apply {
                    put("id", "item-completed")
                    put("title", "Finished report")
                    put("notes", "Sent to team")
                    put("type", "TASK")
                    put("dueDateIso", "2026-11-27")
                    putNull("scheduledTimeIso")
                    put("priority", "HIGH")
                    put("durationMinutes", 60)
                    put("subtasks", "[]")
                    put("repeatRule", "NONE")
                    put("isPinnedTop3", 1)
                    put("isCompleted", 1)
                    put("deferredCount", 0)
                    put("createdAtEpochMs", createdCompleted)
                    put("completedAtEpochMs", completedTime)
                    put("isSample", 0)
                }
            )
            insert(
                "planner_items",
                SQLiteDatabase.CONFLICT_ABORT,
                ContentValues().apply {
                    put("id", "item-active")
                    put("title", "Call dentist")
                    put("notes", "")
                    put("type", "TASK")
                    put("dueDateIso", "2026-11-27")
                    put("scheduledTimeIso", "14:00")
                    put("priority", "MEDIUM")
                    put("durationMinutes", 30)
                    put("subtasks", "[]")
                    put("repeatRule", "WEEKLY")
                    put("isPinnedTop3", 0)
                    put("isCompleted", 0)
                    put("deferredCount", 2)
                    put("createdAtEpochMs", createdActive)
                    putNull("completedAtEpochMs")
                    put("isSample", 0)
                }
            )
            insert(
                "planner_items",
                SQLiteDatabase.CONFLICT_ABORT,
                ContentValues().apply {
                    put("id", "sample_task_1")
                    put("title", "Draft weekly priorities")
                    put("notes", "Sample")
                    put("type", "TASK")
                    put("dueDateIso", "2026-11-27")
                    putNull("scheduledTimeIso")
                    put("priority", "HIGH")
                    put("durationMinutes", 60)
                    put("subtasks", "[]")
                    put("repeatRule", "NONE")
                    put("isPinnedTop3", 1)
                    put("isCompleted", 0)
                    put("deferredCount", 0)
                    put("createdAtEpochMs", createdSample)
                    putNull("completedAtEpochMs")
                    put("isSample", 1)
                }
            )
            insert(
                "day_templates",
                SQLiteDatabase.CONFLICT_ABORT,
                ContentValues().apply {
                    put("id", "tpl-morning")
                    put("name", "Deep Work Morning")
                    put("items", "[]")
                    put("createdAtEpochMs", createdTemplate)
                }
            )
            close()
        }

        // 2. Run MIGRATION_2_3 and validate exact schema compatibility against exported 3.json
        helper.runMigrationsAndValidate(
            testDbName,
            3,
            true,
            TrueDayDatabase.MIGRATION_2_3
        ).close()

        // 3. Open via real RoomDatabase (matching production TRUNCATE journal mode for Auto Backup)
        // and verify every row & backfilled column via DAOs
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val migratedDb = Room.databaseBuilder(context, TrueDayDatabase::class.java, testDbName)
            .setJournalMode(androidx.room.RoomDatabase.JournalMode.TRUNCATE)
            .addMigrations(TrueDayDatabase.MIGRATION_1_2, TrueDayDatabase.MIGRATION_2_3)
            .build()

        try {
            runBlocking {
                val items = migratedDb.plannerDao().getAllItemsSnapshot().map { it.toDomain() }
                assertEquals(3, items.size)

                val completed = items.first { it.id == "item-completed" }
                assertEquals("Finished report", completed.title)
                assertEquals(completedTime, completed.lastModifiedEpochMs)
                assertFalse(completed.isDeleted)
                assertNull(completed.actualDurationMinutes)
                assertNull(completed.estimateAtCompletionMinutes)
                assertTrue(completed.isEstimateUserSet)
                assertFalse(completed.isSample)

                val active = items.first { it.id == "item-active" }
                assertEquals("Call dentist", active.title)
                assertEquals(createdActive, active.lastModifiedEpochMs)
                assertEquals(2, active.deferredCount)
                assertFalse(active.isDeleted)
                assertNull(active.actualDurationMinutes)
                assertNull(active.estimateAtCompletionMinutes)
                assertTrue(active.isEstimateUserSet)

                val sample = items.first { it.id == "sample_task_1" }
                assertTrue(sample.isSample)
                assertEquals(createdSample, sample.lastModifiedEpochMs)
                assertFalse(sample.isDeleted)
                assertTrue(sample.isEstimateUserSet)

                val templates = migratedDb.templateDao().getAllTemplatesSnapshot().map { it.toDomain() }
                assertEquals(1, templates.size)
                assertEquals("Deep Work Morning", templates.first().name)
                assertEquals(createdTemplate, templates.first().lastModifiedEpochMs)
                assertFalse(templates.first().isDeleted)
            }
        } finally {
            migratedDb.close()
        }
    }

    @Test
    fun softDelete_hidesFromQueries_supportsUndo_andPurgesAfter30Days() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val db = Room.inMemoryDatabaseBuilder(context, TrueDayDatabase::class.java).build()

        try {
            runBlocking {
                val plannerDao = db.plannerDao()
                val now = 1_750_000_000_000L
                val itemOld = com.elisha.trueday.app.domain.model.PlannerItem(
                    id = "old-del",
                    title = "Old task",
                    dueDateIso = "2026-11-27",
                    createdAtEpochMs = now - 40L * 86_400_000L,
                    lastModifiedEpochMs = now - 40L * 86_400_000L
                )
                val itemRecent = com.elisha.trueday.app.domain.model.PlannerItem(
                    id = "recent-del",
                    title = "Recent task",
                    dueDateIso = "2026-11-27",
                    createdAtEpochMs = now - 5L * 86_400_000L,
                    lastModifiedEpochMs = now - 5L * 86_400_000L
                )

                plannerDao.upsertItems(listOf(itemOld.toEntity(), itemRecent.toEntity()))
                assertEquals(2, plannerDao.getAllItemsSnapshot().size)

                // Soft delete both at different timestamps
                plannerDao.softDeleteItemById("old-del", now - 31L * 86_400_000L)
                plannerDao.softDeleteItemById("recent-del", now - 2L * 86_400_000L)

                // Both hidden from active queries, both still exist in DB
                assertTrue(plannerDao.getAllItemsSnapshot().isEmpty())
                assertNull(plannerDao.getItemById("recent-del"))
                val storedRecent = plannerDao.getItemByIdIncludingDeleted("recent-del")
                assertNotNull(storedRecent)
                assertTrue(storedRecent!!.isDeleted)

                // Undo restores recent-del
                plannerDao.restoreItemById("recent-del", now)
                assertEquals(1, plannerDao.getAllItemsSnapshot().size)
                assertEquals("recent-del", plannerDao.getAllItemsSnapshot().first().id)

                // Soft delete recent-del again (2 days ago) and purge items older than 30 days
                plannerDao.softDeleteItemById("recent-del", now - 2L * 86_400_000L)
                val purged = plannerDao.purgeSoftDeletedOlderThan(now - TrueDayDatabase.SOFT_DELETE_RETENTION_MS)
                assertEquals(1, purged)
                assertNull(plannerDao.getItemByIdIncludingDeleted("old-del"))
                assertNotNull(plannerDao.getItemByIdIncludingDeleted("recent-del"))
            }
        } finally {
            db.close()
        }
    }
}
