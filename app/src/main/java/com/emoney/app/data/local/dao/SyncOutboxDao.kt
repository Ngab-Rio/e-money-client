package com.emoney.app.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.emoney.app.data.local.entity.SyncOutboxEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface SyncOutboxDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(entry: SyncOutboxEntity)

    @Query("SELECT * FROM sync_outbox WHERE status = 'pending' ORDER BY created_at ASC")
    suspend fun pending(): List<SyncOutboxEntity>

    @Query("DELETE FROM sync_outbox WHERE id = :id")
    suspend fun delete(id: String)

    @Query("UPDATE sync_outbox SET status = 'failed', attempt_count = attempt_count + 1, updated_at = :updatedAt WHERE id = :id")
    suspend fun markFailed(id: String, updatedAt: Long)

    @Query("SELECT COUNT(*) FROM sync_outbox WHERE status = 'pending'")
    suspend fun pendingCount(): Int

    @Query("SELECT COUNT(*) FROM sync_outbox WHERE status = 'pending'")
    fun observePendingCount(): Flow<Int>

    @Query("SELECT COUNT(*) FROM sync_outbox WHERE status = 'failed'")
    fun observeFailedCount(): Flow<Int>

    @Query("UPDATE sync_outbox SET status = 'pending', updated_at = :updatedAt WHERE status = 'failed'")
    suspend fun retryFailed(updatedAt: Long)
}

