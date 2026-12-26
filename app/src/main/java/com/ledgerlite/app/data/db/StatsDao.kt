package com.ledgerlite.app.data.db

import androidx.room.Dao
import androidx.room.Query
import androidx.room.RawQuery
import androidx.sqlite.db.SupportSQLiteQuery
import com.ledgerlite.app.data.model.CategorySum
import com.ledgerlite.app.data.model.DailyCategorySum
import com.ledgerlite.app.data.model.FilterSummary
import com.ledgerlite.app.data.model.ItemSum
import com.ledgerlite.app.data.model.TimeBucketSum
import com.ledgerlite.app.data.model.TransactionEntity
import kotlinx.coroutines.flow.Flow

/**
 * Every amount leaving this DAO is still Long cents. GROUP BY happens in SQLite;
 * the UI never receives raw transactions for chart aggregation. Every query here
 * filters `isArchived = 0`: an archived transaction is excluded from all statistics
 * until the user restores it.
 */
@Dao
interface StatsDao {
    @Query(
        """
        SELECT COALESCE(SUM(amountCents), 0) AS totalCents, COUNT(*) AS count
        FROM transactions
        WHERE occurredAt >= :startInclusive AND occurredAt < :endExclusive AND isArchived = 0
          AND (:allCategories = 1 OR categoryId IN (:categoryIds))
          AND (:allItems = 1 OR itemId IN (:itemIds))
        """,
    )
    fun observeSummary(
        startInclusive: Long,
        endExclusive: Long,
        allCategories: Boolean,
        categoryIds: List<Long>,
        allItems: Boolean,
        itemIds: List<Long>,
    ): Flow<FilterSummary>

    /**
     * Required day × category aggregate. `day` is a local-time YYYY-MM-DD bucket
     * produced inside SQLite; callers never sum raw rows in Kotlin.
     */
    @Query(
        """
        SELECT date(occurredAt / 1000, 'unixepoch', 'localtime') AS day,
               categoryId AS categoryId,
               COALESCE(SUM(amountCents), 0) AS totalCents
        FROM transactions
        WHERE occurredAt >= :startInclusive AND occurredAt < :endExclusive AND isArchived = 0
          AND (:allCategories = 1 OR categoryId IN (:categoryIds))
          AND (:allItems = 1 OR itemId IN (:itemIds))
        GROUP BY date(occurredAt / 1000, 'unixepoch', 'localtime'), categoryId
        ORDER BY day ASC, categoryId ASC
        """,
    )
    fun observeDailyCategorySums(
        startInclusive: Long,
        endExclusive: Long,
        allCategories: Boolean,
        categoryIds: List<Long>,
        allItems: Boolean,
        itemIds: List<Long>,
    ): Flow<List<DailyCategorySum>>

    /** Signed category totals; used by “按分区比较” bars (supports refunds/income). */
    @Query(
        """
        SELECT categoryId AS categoryId, COALESCE(SUM(amountCents), 0) AS totalCents
        FROM transactions
        WHERE occurredAt >= :startInclusive AND occurredAt < :endExclusive AND isArchived = 0
          AND (:allCategories = 1 OR categoryId IN (:categoryIds))
          AND (:allItems = 1 OR itemId IN (:itemIds))
        GROUP BY categoryId
        ORDER BY totalCents DESC, categoryId ASC
        """,
    )
    fun observeCategorySums(
        startInclusive: Long,
        endExclusive: Long,
        allCategories: Boolean,
        categoryIds: List<Long>,
        allItems: Boolean,
        itemIds: List<Long>,
    ): Flow<List<CategorySum>>

    /** Positive expense only, so negative refunds never corrupt pie shares. */
    @Query(
        """
        SELECT categoryId AS categoryId,
               COALESCE(SUM(CASE WHEN amountCents > 0 THEN amountCents ELSE 0 END), 0) AS totalCents
        FROM transactions
        WHERE occurredAt >= :startInclusive AND occurredAt < :endExclusive AND isArchived = 0
          AND (:allCategories = 1 OR categoryId IN (:categoryIds))
          AND (:allItems = 1 OR itemId IN (:itemIds))
        GROUP BY categoryId
        HAVING SUM(CASE WHEN amountCents > 0 THEN amountCents ELSE 0 END) > 0
        ORDER BY totalCents DESC, categoryId ASC
        """,
    )
    fun observeCategoryExpenseSums(
        startInclusive: Long,
        endExclusive: Long,
        allCategories: Boolean,
        categoryIds: List<Long>,
        allItems: Boolean,
        itemIds: List<Long>,
    ): Flow<List<CategorySum>>

    @Query(
        """
        SELECT itemId AS itemId,
               COALESCE(SUM(CASE WHEN amountCents > 0 THEN amountCents ELSE 0 END), 0) AS totalCents
        FROM transactions
        WHERE occurredAt >= :startInclusive AND occurredAt < :endExclusive AND isArchived = 0
          AND (:allCategories = 1 OR categoryId IN (:categoryIds))
          AND (:allItems = 1 OR itemId IN (:itemIds))
        GROUP BY itemId
        HAVING SUM(CASE WHEN amountCents > 0 THEN amountCents ELSE 0 END) > 0
        ORDER BY totalCents DESC, itemId ASC
        """,
    )
    fun observeItemExpenseSums(
        startInclusive: Long,
        endExclusive: Long,
        allCategories: Boolean,
        categoryIds: List<Long>,
        allItems: Boolean,
        itemIds: List<Long>,
    ): Flow<List<ItemSum>>

    /**
     * Time bucket expression is selected by [StatsRepository] from a closed enum and
     * all user values are bound as SQL arguments. The raw query exists only because
     * Room cannot parameterize a GROUP BY expression.
     */
    @RawQuery(observedEntities = [TransactionEntity::class])
    fun observeTimeBucketSums(query: SupportSQLiteQuery): Flow<List<TimeBucketSum>>
}
