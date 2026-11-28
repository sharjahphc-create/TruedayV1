package com.example.data.local

import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.TypeConverters

@Database(
    entities = [
        PlannerItemEntity::class,
        DayTemplateEntity::class
    ],
    version = 1,
    exportSchema = false
)
@TypeConverters(Converters::class)
abstract class TrueDayDatabase : RoomDatabase() {
    abstract fun plannerDao(): PlannerDao
    abstract fun templateDao(): TemplateDao

    companion object {
        const val DATABASE_NAME = "trueday_offline.db"
    }
}
