package com.ledgerlite.app.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import com.ledgerlite.app.data.model.FilterSummary
import com.ledgerlite.app.data.model.TransactionEntity
import com.ledgerlite.app.data.model.TransactionWithDetails
import kotlinx.coroutines.flow.Flow

@Dao
interface TransactionDao {
    @Insert
    suspend fun insert(transaction: TransactionEntity): Long

    @Query(
        """
        SELECT t.*, c.name AS categoryName, i.name AS itemName
        FROM transactions AS t
        INNER JOIN categories AS c ON c.id = t.categoryId
        INNER JOIN items AS i ON i.id = t.itemId
        ORDER BY t.occurredAt DESC, t.id DESC
        LIMIT :limit
        """,
    )
    fun observeRecent(limit: Int): Flow<List<TransactionWithDetails>>

    @Query(
        """
        SELECT COALESCE(SUM(amountCents), 0) AS totalCents, COUNT(*) AS count
        FROM transactions
        WHERE occurredAt >= :startInclusive AND occurredAt < :endExclusive
        """,
    )
    fun observeRangeSummary(startInclusive: Long, endExclusive: Long): Flow<FilterSummary>
}
