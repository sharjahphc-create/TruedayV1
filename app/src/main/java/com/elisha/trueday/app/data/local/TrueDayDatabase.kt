package com.elisha.trueday.app.data.local

import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        PlannerItemEntity::class,
        DayTemplateEntity::class
    ],
    version = 3,
    exportSchema = true
)
@TypeConverters(Converters::class)
abstract class TrueDayDatabase : RoomDatabase() {
    abstract fun plannerDao(): PlannerDao
    abstract fun templateDao(): TemplateDao

    companion object {
        const val DATABASE_NAME = "trueday_offline.db"
        const val SOFT_DELETE_RETENTION_DAYS = 30L
        const val SOFT_DELETE_RETENTION_MS = SOFT_DELETE_RETENTION_DAYS * 24L * 60L * 60L * 1000L

        const val MIGRATION_1_2_SQL =
            "ALTER TABLE planner_items ADD COLUMN isSample INTEGER NOT NULL DEFAULT 0"

        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(MIGRATION_1_2_SQL)
            }
        }

        val MIGRATION_2_3_STATEMENTS: List<String> = listOf(
            "ALTER TABLE planner_items ADD COLUMN lastModifiedEpochMs INTEGER NOT NULL DEFAULT 0",
            "UPDATE planner_items SET lastModifiedEpochMs = COALESCE(completedAtEpochMs, createdAtEpochMs)",
            "ALTER TABLE planner_items ADD COLUMN isDeleted INTEGER NOT NULL DEFAULT 0",
            "ALTER TABLE planner_items ADD COLUMN actualDurationMinutes INTEGER",
            "ALTER TABLE planner_items ADD COLUMN estimateAtCompletionMinutes INTEGER",
            "ALTER TABLE planner_items ADD COLUMN isEstimateUserSet INTEGER NOT NULL DEFAULT 1",
            "ALTER TABLE day_templates ADD COLUMN lastModifiedEpochMs INTEGER NOT NULL DEFAULT 0",
            "UPDATE day_templates SET lastModifiedEpochMs = createdAtEpochMs",
            "ALTER TABLE day_templates ADD COLUMN isDeleted INTEGER NOT NULL DEFAULT 0"
        )

        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                MIGRATION_2_3_STATEMENTS.forEach { sql ->
                    db.execSQL(sql)
                }
            }
        }
    }
}
