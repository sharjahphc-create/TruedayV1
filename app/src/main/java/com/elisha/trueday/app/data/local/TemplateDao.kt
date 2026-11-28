package com.elisha.trueday.app.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import kotlinx.coroutines.flow.Flow

@Dao
interface TemplateDao {

    @Query("SELECT * FROM day_templates WHERE isDeleted = 0 ORDER BY createdAtEpochMs DESC")
    fun observeAllTemplates(): Flow<List<DayTemplateEntity>>

    @Query("SELECT * FROM day_templates WHERE isDeleted = 0 ORDER BY createdAtEpochMs DESC")
    suspend fun getAllTemplatesSnapshot(): List<DayTemplateEntity>

    @Query("SELECT * FROM day_templates WHERE id = :id LIMIT 1")
    suspend fun getTemplateByIdIncludingDeleted(id: String): DayTemplateEntity?

    @Query("SELECT * FROM day_templates WHERE isDeleted = 1 ORDER BY lastModifiedEpochMs DESC")
    suspend fun getSoftDeletedTemplatesSnapshot(): List<DayTemplateEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertTemplate(template: DayTemplateEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertTemplates(templates: List<DayTemplateEntity>)

    @Query("UPDATE day_templates SET isDeleted = 1, lastModifiedEpochMs = :modifiedAtEpochMs WHERE id = :id")
    suspend fun softDeleteTemplateById(id: String, modifiedAtEpochMs: Long)

    @Query("UPDATE day_templates SET isDeleted = 0, lastModifiedEpochMs = :modifiedAtEpochMs WHERE id = :id")
    suspend fun restoreTemplateById(id: String, modifiedAtEpochMs: Long)

    @Query("DELETE FROM day_templates WHERE isDeleted = 1 AND lastModifiedEpochMs < :cutoffEpochMs")
    suspend fun purgeSoftDeletedOlderThan(cutoffEpochMs: Long): Int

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
