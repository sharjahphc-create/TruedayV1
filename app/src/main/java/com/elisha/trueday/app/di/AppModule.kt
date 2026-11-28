package com.elisha.trueday.app.di

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.preferencesDataStore
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.work.WorkManager
import com.elisha.trueday.app.data.local.PlannerDao
import com.elisha.trueday.app.data.local.TemplateDao
import com.elisha.trueday.app.data.local.TrueDayDatabase
import com.elisha.trueday.app.domain.time.SystemTrueDayClock
import com.elisha.trueday.app.domain.time.TrueDayClock
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import kotlinx.serialization.json.Json
import javax.inject.Singleton

private val Context.trueDayPreferencesDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "trueday_settings"
)

@Module
@InstallIn(SingletonComponent::class)
object AppModule {

    @Provides
    @Singleton
    fun provideTrueDayDatabase(@ApplicationContext context: Context): TrueDayDatabase {
        return Room.databaseBuilder(
            context,
            TrueDayDatabase::class.java,
            TrueDayDatabase.DATABASE_NAME
        )
            // Keep all committed rows inside the single trueday_offline.db file (no -wal sidecar)
            // so Android Auto Backup always backs up and restores a complete, consistent database.
            .setJournalMode(RoomDatabase.JournalMode.TRUNCATE)
            .addMigrations(
                TrueDayDatabase.MIGRATION_1_2,
                TrueDayDatabase.MIGRATION_2_3
            )
            .build()
    }

    @Provides
    fun providePlannerDao(database: TrueDayDatabase): PlannerDao = database.plannerDao()

    @Provides
    fun provideTemplateDao(database: TrueDayDatabase): TemplateDao = database.templateDao()

    @Provides
    @Singleton
    fun providePreferencesDataStore(@ApplicationContext context: Context): DataStore<Preferences> {
        return context.trueDayPreferencesDataStore
    }

    @Provides
    @Singleton
    fun provideWorkManager(@ApplicationContext context: Context): WorkManager {
        return WorkManager.getInstance(context)
    }

    @Provides
    @Singleton
    fun provideJson(): Json {
        return Json {
            prettyPrint = true
            ignoreUnknownKeys = true
            encodeDefaults = true
        }
    }

    @Provides
    @Singleton
    fun provideTrueDayClock(): TrueDayClock = SystemTrueDayClock()
}
