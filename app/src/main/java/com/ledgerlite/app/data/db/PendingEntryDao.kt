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

    /**
     * Catch-up identity: one notification instance (same key and text) at the exact
     * postTime it was first handled with, in any status. postTime changes whenever the
     * app re-posts, so a genuine later payment with identical text does not match.
     */
    @Query("SELECT COUNT(*) FROM pending_entries WHERE dedupeKey = :dedupeKey AND receivedAt = :postTime")
    suspend fun countByDedupeKeyAtTime(dedupeKey: String, postTime: Long): Int

    @Query(
        """
        SELECT COUNT(*) FROM pending_entries
        WHERE (:pendingOnly = 0 OR status = 'PENDING')
          AND sourcePackage = :sourcePackage
          AND parsedAmountCents = :amountCents
          AND dedupeKey != :excludingKey
          AND receivedAt >= :fromInclusive AND receivedAt <= :toInclusive
        """,
    )
    suspend fun countNearbySameAmount(
        sourcePackage: String,
        amountCents: Long,
        fromInclusive: Long,
        toInclusive: Long,
        excludingKey: String,
        pendingOnly: Boolean,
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
