package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import kotlinx.coroutines.flow.Flow

@Dao
interface PlannerDao {

    @Query("SELECT * FROM planner_items ORDER BY isCompleted ASC, createdAtEpochMs ASC")
    fun observeAllItems(): Flow<List<PlannerItemEntity>>

    @Query(
        "SELECT * FROM planner_items " +
            "WHERE dueDateIso IS NOT NULL AND dueDateIso >= :startIso AND dueDateIso <= :endIso " +
            "ORDER BY dueDateIso ASC, isCompleted ASC, createdAtEpochMs ASC"
    )
    fun observeItemsInDateRange(startIso: String, endIso: String): Flow<List<PlannerItemEntity>>

    @Query(
        "SELECT * FROM planner_items " +
            "WHERE dueDateIso IS NULL AND isCompleted = 0 AND repeatRule = 'NONE' " +
            "ORDER BY createdAtEpochMs DESC"
    )
    fun observeUnscheduledInboxItems(): Flow<List<PlannerItemEntity>>

    @Query("SELECT * FROM planner_items ORDER BY createdAtEpochMs ASC")
    suspend fun getAllItemsSnapshot(): List<PlannerItemEntity>

    @Query("SELECT * FROM planner_items WHERE id = :id LIMIT 1")
    suspend fun getItemById(id: String): PlannerItemEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertItem(item: PlannerItemEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertItems(items: List<PlannerItemEntity>)

    @Query("DELETE FROM planner_items WHERE id = :id")
    suspend fun deleteItemById(id: String)

    @Query("DELETE FROM planner_items WHERE id IN (:ids)")
    suspend fun deleteItemsByIds(ids: List<String>)

    @Query("SELECT * FROM planner_items WHERE isSample = 1 ORDER BY createdAtEpochMs ASC")
    suspend fun getSampleItemsSnapshot(): List<PlannerItemEntity>

    @Query("DELETE FROM planner_items WHERE isSample = 1")
    suspend fun deleteSampleItems()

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
