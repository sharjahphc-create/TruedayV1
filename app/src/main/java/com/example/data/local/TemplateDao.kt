package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import kotlinx.coroutines.flow.Flow

@Dao
interface TemplateDao {

    @Query("SELECT * FROM day_templates ORDER BY createdAtEpochMs DESC")
    fun observeAllTemplates(): Flow<List<DayTemplateEntity>>

    @Query("SELECT * FROM day_templates ORDER BY createdAtEpochMs DESC")
    suspend fun getAllTemplatesSnapshot(): List<DayTemplateEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertTemplate(template: DayTemplateEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertTemplates(templates: List<DayTemplateEntity>)

    @Query("DELETE FROM day_templates WHERE id = :id")
    suspend fun deleteTemplateById(id: String)

    @Query("DELETE FROM day_templates")
    suspend fun clearAll()

    @Transaction
    suspend fun replaceAll(templates: List<DayTemplateEntity>) {
        clearAll()
        if (templates.isNotEmpty()) {
            upsertTemplates(templates)
        }
    }
}
