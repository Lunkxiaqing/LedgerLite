package com.ledgerlite.app.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import com.ledgerlite.app.data.model.FilterSummary
import com.ledgerlite.app.data.model.TransactionEntity
import com.ledgerlite.app.data.model.TransactionWithDetails
import kotlinx.coroutines.flow.Flow

/**
 * Every list / aggregate on this DAO is split by `isArchived`: "recent" and the
 * home summary only ever see active rows, "archived" only archived ones. Archiving
 * is the only removal there is — rows are updated, never deleted.
 */
@Dao
interface TransactionDao {
    @Insert
    suspend fun insert(transaction: TransactionEntity): Long

    @Query("SELECT * FROM transactions WHERE id = :id LIMIT 1")
    suspend fun getById(id: Long): TransactionEntity?

    @Query(
        """
        SELECT t.*, c.name AS categoryName, i.name AS itemName
        FROM transactions AS t
        INNER JOIN categories AS c ON c.id = t.categoryId
        INNER JOIN items AS i ON i.id = t.itemId
        WHERE t.isArchived = 0
        ORDER BY t.occurredAt DESC, t.id DESC
        LIMIT :limit
        """,
    )
    fun observeRecent(limit: Int): Flow<List<TransactionWithDetails>>

    /** One page of active rows. [offset] is `page * limit`; there is no cap on pages. */
    @Query(
        """
        SELECT t.*, c.name AS categoryName, i.name AS itemName
        FROM transactions AS t
        INNER JOIN categories AS c ON c.id = t.categoryId
        INNER JOIN items AS i ON i.id = t.itemId
        WHERE t.isArchived = 0
        ORDER BY t.occurredAt DESC, t.id DESC
        LIMIT :limit OFFSET :offset
        """,
    )
    fun observePage(limit: Int, offset: Int): Flow<List<TransactionWithDetails>>

    @Query("SELECT COUNT(*) FROM transactions WHERE isArchived = 0")
    fun observeActiveCount(): Flow<Int>

    @Query("SELECT COUNT(*) FROM transactions WHERE isArchived = 1")
    fun observeArchivedCount(): Flow<Int>

    @Query(
        """
        SELECT t.*, c.name AS categoryName, i.name AS itemName
        FROM transactions AS t
        INNER JOIN categories AS c ON c.id = t.categoryId
        INNER JOIN items AS i ON i.id = t.itemId
        WHERE t.isArchived = 1
        ORDER BY t.occurredAt DESC, t.id DESC
        """,
    )
    fun observeArchived(): Flow<List<TransactionWithDetails>>

    @Query(
        """
        SELECT t.*, c.name AS categoryName, i.name AS itemName
        FROM transactions AS t
        INNER JOIN categories AS c ON c.id = t.categoryId
        INNER JOIN items AS i ON i.id = t.itemId
        WHERE t.id = :id
        LIMIT 1
        """,
    )
    suspend fun getWithDetails(id: Long): TransactionWithDetails?

    /** @return 1 when the flag changed, 0 when the row was already in that state. */
    @Query("UPDATE transactions SET isArchived = :archived WHERE id = :id AND isArchived != :archived")
    suspend fun setArchived(id: Long, archived: Boolean): Int

    /**
     * Content edit from 最近流水. occurredAt, createdAt and pendingEntryId are left
     * untouched: an edit never rewrites when a payment happened or where it came from.
     * Archived rows are refused here as well as in the repository.
     */
    @Query(
        """
        UPDATE transactions
        SET amountCents = :amountCents, categoryId = :categoryId, itemId = :itemId, note = :note
        WHERE id = :id AND isArchived = 0
        """,
    )
    suspend fun updateActive(
        id: Long,
        amountCents: Long,
        categoryId: Long,
        itemId: Long,
        note: String,
    ): Int

    /** Used when an archived category is deleted for good and its history moves. */
    @Query(
        """
        UPDATE transactions
        SET categoryId = :toCategoryId, itemId = :toItemId
        WHERE categoryId = :fromCategoryId
        """,
    )
    suspend fun moveAllTo(fromCategoryId: Long, toCategoryId: Long, toItemId: Long): Int

    @Query(
        """
        SELECT COALESCE(SUM(amountCents), 0) AS totalCents, COUNT(*) AS count
        FROM transactions WHERE categoryId = :categoryId
        """,
    )
    suspend fun summaryForCategory(categoryId: Long): FilterSummary

    @Query(
        """
        SELECT COALESCE(SUM(amountCents), 0) AS totalCents, COUNT(*) AS count
        FROM transactions
        WHERE occurredAt >= :startInclusive AND occurredAt < :endExclusive AND isArchived = 0
        """,
    )
    fun observeRangeSummary(startInclusive: Long, endExclusive: Long): Flow<FilterSummary>
}
