package com.ledgerlite.app.data.repository

import androidx.sqlite.db.SimpleSQLiteQuery
import androidx.sqlite.db.SupportSQLiteQuery
import com.ledgerlite.app.data.db.StatsDao
import com.ledgerlite.app.data.model.CategorySum
import com.ledgerlite.app.data.model.DailyCategorySum
import com.ledgerlite.app.data.model.FilterSummary
import com.ledgerlite.app.data.model.ItemSum
import com.ledgerlite.app.data.model.TimeBucketSum
import com.ledgerlite.app.domain.stats.StatsQuery
import com.ledgerlite.app.domain.stats.TimeBucket
import kotlinx.coroutines.flow.Flow

class StatsRepository(private val dao: StatsDao) {
    fun observeSummary(query: StatsQuery): Flow<FilterSummary> =
        dao.observeSummary(
            query.startInclusive,
            query.endExclusive,
            query.allCategories,
            query.categoryIds.sorted().ifEmpty { NONE_ID },
            query.allItems,
            query.itemIds.sorted().ifEmpty { NONE_ID },
        )

    fun observeDailyCategorySums(query: StatsQuery): Flow<List<DailyCategorySum>> =
        dao.observeDailyCategorySums(
            query.startInclusive,
            query.endExclusive,
            query.allCategories,
            query.categoryIds.sorted().ifEmpty { NONE_ID },
            query.allItems,
            query.itemIds.sorted().ifEmpty { NONE_ID },
        )

    fun observeCategorySums(query: StatsQuery): Flow<List<CategorySum>> =
        dao.observeCategorySums(
            query.startInclusive,
            query.endExclusive,
            query.allCategories,
            query.categoryIds.sorted().ifEmpty { NONE_ID },
            query.allItems,
            query.itemIds.sorted().ifEmpty { NONE_ID },
        )

    /** Positive-expense-only totals for pie shares. */
    fun observeCategoryExpenseSums(query: StatsQuery): Flow<List<CategorySum>> =
        dao.observeCategoryExpenseSums(
            query.startInclusive,
            query.endExclusive,
            query.allCategories,
            query.categoryIds.sorted().ifEmpty { NONE_ID },
            query.allItems,
            query.itemIds.sorted().ifEmpty { NONE_ID },
        )

    fun observeItemExpenseSums(query: StatsQuery): Flow<List<ItemSum>> =
        dao.observeItemExpenseSums(
            query.startInclusive,
            query.endExclusive,
            query.allCategories,
            query.categoryIds.sorted().ifEmpty { NONE_ID },
            query.allItems,
            query.itemIds.sorted().ifEmpty { NONE_ID },
        )

    fun observeTimeBucketSums(query: StatsQuery, bucket: TimeBucket): Flow<List<TimeBucketSum>> =
        dao.observeTimeBucketSums(buildTimeBucketQuery(query, bucket))

    /**
     * SQLite buckets:
     *  day   -> local YYYY-MM-DD
     *  week  -> local Monday YYYY-MM-DD (weekday 0 = next Sunday, then minus 6 days)
     *  month -> local YYYY-MM-01
     * Expression comes only from [TimeBucket]; all dates/ids are bind arguments.
     */
    private fun buildTimeBucketQuery(query: StatsQuery, bucket: TimeBucket): SupportSQLiteQuery {
        val expression = when (bucket) {
            TimeBucket.DAY -> "date(occurredAt / 1000, 'unixepoch', 'localtime')"
            TimeBucket.WEEK ->
                "date(occurredAt / 1000, 'unixepoch', 'localtime', 'weekday 0', '-6 days')"
            TimeBucket.MONTH ->
                "strftime('%Y-%m-01', occurredAt / 1000, 'unixepoch', 'localtime')"
        }
        val args = mutableListOf<Any>()
        val conditions = mutableListOf(
            "occurredAt >= ?",
            "occurredAt < ?",
            // Same rule as every @Query in StatsDao: archived transactions do not count.
            "isArchived = 0",
        )
        args += query.startInclusive
        args += query.endExclusive
        if (!query.allCategories) {
            val ids = query.categoryIds.sorted()
            conditions += "categoryId IN (${ids.joinToString(",") { "?" }})"
            args.addAll(ids)
        }
        if (!query.allItems) {
            val ids = query.itemIds.sorted()
            conditions += "itemId IN (${ids.joinToString(",") { "?" }})"
            args.addAll(ids)
        }
        val sql = buildString {
            append("SELECT ")
            append(expression)
            append(" AS bucket, COALESCE(SUM(amountCents), 0) AS totalCents ")
            append("FROM transactions WHERE ")
            append(conditions.joinToString(" AND "))
            append(" GROUP BY ")
            append(expression)
            append(" ORDER BY bucket ASC")
        }
        return SimpleSQLiteQuery(sql, args.toTypedArray())
    }

    companion object {
        private val NONE_ID = listOf(-1L)
    }
}
