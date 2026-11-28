package com.example.data.local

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
    version = 2,
    exportSchema = false
)
@TypeConverters(Converters::class)
abstract class TrueDayDatabase : RoomDatabase() {
    abstract fun plannerDao(): PlannerDao
    abstract fun templateDao(): TemplateDao

    companion object {
        const val DATABASE_NAME = "trueday_offline.db"

        const val MIGRATION_1_2_SQL =
            "ALTER TABLE planner_items ADD COLUMN isSample INTEGER NOT NULL DEFAULT 0"

        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(MIGRATION_1_2_SQL)
            }
        }
    }
}
