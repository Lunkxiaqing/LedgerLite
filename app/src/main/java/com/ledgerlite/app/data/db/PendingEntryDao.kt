package com.ledgerlite.app.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.ledgerlite.app.data.model.PendingEntry
import kotlinx.coroutines.flow.Flow

@Dao
interface PendingEntryDao {
    @Query("SELECT * FROM pending_entries WHERE status = 'PENDING' ORDER BY receivedAt DESC, id DESC")
    fun observePending(): Flow<List<PendingEntry>>

    @Query("SELECT COUNT(*) FROM pending_entries WHERE status = 'PENDING'")
    fun observePendingCount(): Flow<Int>

    @Query("SELECT * FROM pending_entries WHERE id = :id LIMIT 1")
    suspend fun getById(id: Long): PendingEntry?

    @Query("SELECT COUNT(*) FROM pending_entries WHERE dedupeKey = :dedupeKey AND status = 'PENDING'")
    suspend fun countPendingByDedupeKey(dedupeKey: String): Int

    @Query(
        """
        SELECT COUNT(*) FROM pending_entries
        WHERE status = 'PENDING'
          AND sourcePackage = :sourcePackage
          AND parsedAmountCents = :amountCents
          AND dedupeKey != :excludingKey
          AND receivedAt >= :fromInclusive AND receivedAt <= :toInclusive
        """,
    )
    suspend fun countNearbyPendingSameAmount(
        sourcePackage: String,
        amountCents: Long,
        fromInclusive: Long,
        toInclusive: Long,
        excludingKey: String,
    ): Int

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertIgnore(entry: PendingEntry): Long

    @Query(
        """
        UPDATE pending_entries
        SET status = 'DISMISSED', resolvedAt = :resolvedAt
        WHERE id = :id AND status = 'PENDING'
        """,
    )
    suspend fun dismiss(id: Long, resolvedAt: Long): Int

    @Query(
        """
        UPDATE pending_entries
        SET status = 'RESOLVED', resolvedAt = :resolvedAt
        WHERE id = :id AND status = 'PENDING'
        """,
    )
    suspend fun markResolved(id: Long, resolvedAt: Long): Int
}
