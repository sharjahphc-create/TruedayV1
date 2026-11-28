package com.elisha.trueday.app.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import kotlinx.coroutines.flow.Flow

@Dao
interface PlannerDao {

    @Query("SELECT * FROM planner_items WHERE isDeleted = 0 ORDER BY isCompleted ASC, createdAtEpochMs ASC")
    fun observeAllItems(): Flow<List<PlannerItemEntity>>

    @Query(
        "SELECT * FROM planner_items " +
            "WHERE isDeleted = 0 AND dueDateIso IS NOT NULL AND dueDateIso >= :startIso AND dueDateIso <= :endIso " +
            "ORDER BY dueDateIso ASC, isCompleted ASC, createdAtEpochMs ASC"
    )
    fun observeItemsInDateRange(startIso: String, endIso: String): Flow<List<PlannerItemEntity>>

    @Query(
        "SELECT * FROM planner_items " +
            "WHERE isDeleted = 0 AND dueDateIso IS NULL AND isCompleted = 0 AND repeatRule = 'NONE' " +
            "ORDER BY createdAtEpochMs DESC"
    )
    fun observeUnscheduledInboxItems(): Flow<List<PlannerItemEntity>>

    @Query("SELECT * FROM planner_items WHERE isDeleted = 0 ORDER BY createdAtEpochMs ASC")
    suspend fun getAllItemsSnapshot(): List<PlannerItemEntity>

    @Query("SELECT * FROM planner_items WHERE id = :id AND isDeleted = 0 LIMIT 1")
    suspend fun getItemById(id: String): PlannerItemEntity?

    @Query("SELECT * FROM planner_items WHERE id = :id LIMIT 1")
    suspend fun getItemByIdIncludingDeleted(id: String): PlannerItemEntity?

    @Query("SELECT * FROM planner_items WHERE isDeleted = 1 ORDER BY lastModifiedEpochMs DESC")
    suspend fun getSoftDeletedItemsSnapshot(): List<PlannerItemEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertItem(item: PlannerItemEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertItems(items: List<PlannerItemEntity>)

    @Query("UPDATE planner_items SET isDeleted = 1, lastModifiedEpochMs = :modifiedAtEpochMs WHERE id = :id")
    suspend fun softDeleteItemById(id: String, modifiedAtEpochMs: Long)

    @Query("UPDATE planner_items SET isDeleted = 1, lastModifiedEpochMs = :modifiedAtEpochMs WHERE id IN (:ids)")
    suspend fun softDeleteItemsByIds(ids: List<String>, modifiedAtEpochMs: Long)

    @Query("UPDATE planner_items SET isDeleted = 0, lastModifiedEpochMs = :modifiedAtEpochMs WHERE id = :id")
    suspend fun restoreItemById(id: String, modifiedAtEpochMs: Long)

    @Query("UPDATE planner_items SET isDeleted = 0, lastModifiedEpochMs = :modifiedAtEpochMs WHERE id IN (:ids)")
    suspend fun restoreItemsByIds(ids: List<String>, modifiedAtEpochMs: Long)

    @Query("SELECT * FROM planner_items WHERE isSample = 1 AND isDeleted = 0 ORDER BY createdAtEpochMs ASC")
    suspend fun getSampleItemsSnapshot(): List<PlannerItemEntity>

    @Query("UPDATE planner_items SET isDeleted = 1, lastModifiedEpochMs = :modifiedAtEpochMs WHERE isSample = 1 AND isDeleted = 0")
    suspend fun softDeleteSampleItems(modifiedAtEpochMs: Long)

    @Query("DELETE FROM planner_items WHERE isDeleted = 1 AND lastModifiedEpochMs < :cutoffEpochMs")
    suspend fun purgeSoftDeletedOlderThan(cutoffEpochMs: Long): Int

    @Query("DELETE FROM planner_items")
    suspend fun clearAll()

    @Transaction
    suspend fun replaceAll(items: List<PlannerItemEntity>) {
        clearAll()
        if (items.isNotEmpty()) {
            upsertItems(items)
        }
    }
}
