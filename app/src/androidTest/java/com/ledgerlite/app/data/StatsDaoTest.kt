package com.ledgerlite.app.data

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.ledgerlite.app.data.db.AppDatabase
import com.ledgerlite.app.data.model.Category
import com.ledgerlite.app.data.model.Item
import com.ledgerlite.app.data.model.TransactionEntity
import com.ledgerlite.app.data.repository.StatsRepository
import com.ledgerlite.app.domain.stats.StatsQuery
import com.ledgerlite.app.domain.stats.TimeBucket
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Real Room/SQLite aggregation tests (not Kotlin-side summing):
 * a fixed local-time ledger is queried through StatsRepository and compared
 * with hand-calculated Long-cent results.
 */
@RunWith(AndroidJUnit4::class)
class StatsDaoTest {
    private lateinit var db: AppDatabase
    private lateinit var stats: StatsRepository
    private var foodCategoryId = 0L
    private var lifeCategoryId = 0L
    private var oldCategoryId = 0L
    private var breakfastItemId = 0L
    private var lunchItemId = 0L
    private var lifeItemId = 0L
    private var oldItemId = 0L
    private var oldRowId = 0L
    private var periodStart = 0L
    private var periodEnd = 0L

    @Before
    fun setUp() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        stats = StatsRepository(db.statsDao())

        foodCategoryId = db.categoryDao().insert(Category(name = "饮食", sortOrder = 0, createdAt = 1))
        lifeCategoryId = db.categoryDao().insert(Category(name = "生活", sortOrder = 1, createdAt = 1))
        oldCategoryId = db.categoryDao().insert(Category(name = "旧分区", sortOrder = 2, createdAt = 1))
        breakfastItemId = db.itemDao().insert(
            Item(categoryId = foodCategoryId, name = "早饭", sortOrder = 1, createdAt = 1),
        )
        lunchItemId = db.itemDao().insert(
            Item(categoryId = foodCategoryId, name = "午饭", sortOrder = 2, createdAt = 1),
        )
        lifeItemId = db.itemDao().insert(
            Item(categoryId = lifeCategoryId, name = "日用品", sortOrder = 1, createdAt = 1),
        )
        oldItemId = db.itemDao().insert(
            Item(categoryId = oldCategoryId, name = "旧条目", sortOrder = 1, createdAt = 1),
        )

        periodStart = localMillis(2026, 12, 1, 0, 0)
        periodEnd = localMillis(2027, 1, 1, 0, 0)

        insertTxn(foodCategoryId, breakfastItemId, 1_200, 2026, 12, 1, 8, 0)
        insertTxn(foodCategoryId, lunchItemId, 800, 2026, 12, 1, 19, 0)
        insertTxn(lifeCategoryId, lifeItemId, 350, 2026, 12, 1, 12, 0)
        insertTxn(lifeCategoryId, lifeItemId, 500, 2026, 12, 2, 9, 0)
        insertTxn(foodCategoryId, lunchItemId, -200, 2026, 12, 2, 10, 0)
        oldRowId = insertTxn(oldCategoryId, oldItemId, 900, 2026, 12, 2, 12, 0)
        insertTxn(lifeCategoryId, lifeItemId, 1_100, 2026, 12, 8, 10, 0)
        // Outside the selected month in local time: must never be counted.
        insertTxn(foodCategoryId, breakfastItemId, 5_000, 2026, 11, 30, 23, 59)
        insertTxn(foodCategoryId, breakfastItemId, 7_000, 2027, 1, 1, 0, 0)
        // insertTxn returns the new id; @Before must stay void.
        Unit
    }

    @After
    fun tearDown() {
        db.close()
    }

    private fun localMillis(
        year: Int,
        month: Int,
        day: Int,
        hour: Int,
        minute: Int,
    ): Long = LocalDateTime.of(year, month, day, hour, minute)
        .atZone(ZoneId.systemDefault())
        .toInstant()
        .toEpochMilli()

    private suspend fun insertTxn(
        categoryId: Long,
        itemId: Long,
        amountCents: Long,
        year: Int,
        month: Int,
        day: Int,
        hour: Int,
        minute: Int,
    ): Long {
        val occurredAt = localMillis(year, month, day, hour, minute)
        return db.transactionDao().insert(
            TransactionEntity(
                amountCents = amountCents,
                categoryId = categoryId,
                itemId = itemId,
                note = "",
                occurredAt = occurredAt,
                createdAt = occurredAt,
            ),
        )
    }

    private fun query(
        categories: Set<Long> = emptySet(),
        items: Set<Long> = emptySet(),
    ) = StatsQuery(
        startInclusive = periodStart,
        endExclusive = periodEnd,
        categoryIds = categories,
        itemIds = items,
    )

    private fun day(day: Int): String = LocalDate.of(2026, 12, day).toString()

    @Test
    fun dailyCategorySumsMatchHandCalculatedLocalTimeBuckets() = runBlocking {
        val rows = stats.observeDailyCategorySums(query()).first()
        assertEquals(6, rows.size)
        val totals = rows.associate { (it.day to it.categoryId) to it.totalCents }

        assertEquals(2_000L, totals[day(1) to foodCategoryId]) // 12.00 + 8.00
        assertEquals(350L, totals[day(1) to lifeCategoryId])
        assertEquals(-200L, totals[day(2) to foodCategoryId]) // refund stays negative
        assertEquals(500L, totals[day(2) to lifeCategoryId])
        assertEquals(900L, totals[day(2) to oldCategoryId])
        assertEquals(1_100L, totals[day(8) to lifeCategoryId])

        // Outside-month rows are excluded, and per-day totals add up to the hand total.
        assertEquals(4_650L, rows.sumOf { it.totalCents })
        assertTrue(rows.none { it.day == "2026-11-30" || it.day == "2027-01-01" })
    }

    @Test
    fun summaryAndSignedCategoryTotalsKeepLongCentsAndRefunds() = runBlocking {
        val summary = stats.observeSummary(query()).first()
        assertEquals(4_650L, summary.totalCents)
        assertEquals(7, summary.count)

        val signed = stats.observeCategorySums(query()).first().associate { it.categoryId to it.totalCents }
        assertEquals(1_800L, signed[foodCategoryId]) // 2000 - 200 refund
        assertEquals(1_950L, signed[lifeCategoryId]) // 350 + 500 + 1100
        assertEquals(900L, signed[oldCategoryId])

        val expenseOnly = stats.observeCategoryExpenseSums(query()).first()
            .associate { it.categoryId to it.totalCents }
        assertEquals(2_000L, expenseOnly[foodCategoryId]) // pie ignores the -200 refund
        assertEquals(1_950L, expenseOnly[lifeCategoryId])
        assertEquals(900L, expenseOnly[oldCategoryId])
    }

    @Test
    fun itemExpenseSumsAreGroupedInSqlite() = runBlocking {
        val items = stats.observeItemExpenseSums(query()).first()
            .associate { it.itemId to it.totalCents }
        assertEquals(1_200L, items[breakfastItemId])
        assertEquals(800L, items[lunchItemId]) // refund excluded from positive-only pie input
        assertEquals(1_950L, items[lifeItemId])
        assertEquals(900L, items[oldItemId])
        assertEquals(4_850L, items.values.sum())
    }

    @Test
    fun categoryAndItemFiltersAreAppliedInsideTheSameSqlQuery() = runBlocking {
        val categories = setOf(foodCategoryId, lifeCategoryId)
        val secondCategory = stats.observeCategoryExpenseSums(query(categories = categories)).first()
            .associate { it.categoryId to it.totalCents }
        assertEquals(2_000L, secondCategory[foodCategoryId])
        assertEquals(1_950L, secondCategory[lifeCategoryId])
        assertTrue(oldCategoryId !in secondCategory)

        val categorySummary = stats.observeSummary(query(categories = categories)).first()
        assertEquals(3_750L, categorySummary.totalCents) // 4650 - old category 900
        assertEquals(6, categorySummary.count)

        // Item filter further narrows the same StatsQuery: only 午饭 (one +800, one -200).
        val lunch = stats.observeSummary(query(categories = categories, items = setOf(lunchItemId))).first()
        assertEquals(600L, lunch.totalCents)
        assertEquals(2, lunch.count)
        val lunchDaily = stats.observeDailyCategorySums(
            query(categories = categories, items = setOf(lunchItemId)),
        ).first()
        assertEquals(
            mapOf(day(1) to 800L, day(2) to -200L),
            lunchDaily.associate { it.day to it.totalCents },
        )
    }

    @Test
    fun timeBucketRawQueriesUseLocalDayMondayWeekAndCalendarMonth() = runBlocking {
        val daily = stats.observeTimeBucketSums(query(), TimeBucket.DAY).first()
            .associate { it.bucket to it.totalCents }
        assertEquals(mapOf(day(1) to 2_350L, day(2) to 1_200L, day(8) to 1_100L), daily)

        // 2026-12-01 (Tue) and 12-02 belong to the week starting Monday 2026-11-30.
        val weekly = stats.observeTimeBucketSums(query(), TimeBucket.WEEK).first()
            .associate { it.bucket to it.totalCents }
        assertEquals(
            mapOf("2026-11-30" to 3_550L, "2026-12-07" to 1_100L),
            weekly,
        )

        val monthly = stats.observeTimeBucketSums(query(), TimeBucket.MONTH).first()
            .associate { it.bucket to it.totalCents }
        assertEquals(mapOf("2026-12-01" to 4_650L), monthly)

        val filteredWeekly = stats.observeTimeBucketSums(
            query(categories = setOf(foodCategoryId, lifeCategoryId)),
            TimeBucket.WEEK,
        ).first().associate { it.bucket to it.totalCents }
        assertEquals(mapOf("2026-11-30" to 2_650L, "2026-12-07" to 1_100L), filteredWeekly)
    }

    @Test
    fun archivingCategoryDoesNotRemoveItOrItsHistoryFromStats() = runBlocking {
        db.categoryDao().setArchived(oldCategoryId, true)
        val archived = db.categoryDao().getById(oldCategoryId)
        assertTrue(archived?.isArchived == true)
        assertTrue(stats.observeCategorySums(query()).first().any { it.categoryId == oldCategoryId })
        assertEquals(4_650L, stats.observeSummary(query()).first().totalCents)
        assertEquals(0, db.categoryDao().getActive().count { it.id == oldCategoryId })
    }

    @Test
    fun archivedTransactionsDropOutOfEveryAggregateAndReturnWhenRestored() = runBlocking {
        // Archive the 900 row (旧分区 · 旧条目, 12-02 12:00). Every hand total loses exactly it.
        assertEquals(1, db.transactionDao().setArchived(oldRowId, archived = true))

        val summary = stats.observeSummary(query()).first()
        assertEquals(3_750L, summary.totalCents)
        assertEquals(6, summary.count)

        val signed = stats.observeCategorySums(query()).first().associate { it.categoryId to it.totalCents }
        assertEquals(mapOf(foodCategoryId to 1_800L, lifeCategoryId to 1_950L), signed)
        assertTrue(stats.observeCategoryExpenseSums(query()).first().none { it.categoryId == oldCategoryId })
        assertTrue(stats.observeItemExpenseSums(query()).first().none { it.itemId == oldItemId })

        val daily = stats.observeDailyCategorySums(query()).first()
        assertEquals(5, daily.size)
        assertEquals(3_750L, daily.sumOf { it.totalCents })
        // 12-02 loses 900: 1200 -> 300 (500 - 200 refund).
        assertEquals(300L, daily.filter { it.day == day(2) }.sumOf { it.totalCents })

        val weekly = stats.observeTimeBucketSums(query(), TimeBucket.WEEK).first()
            .associate { it.bucket to it.totalCents }
        assertEquals(mapOf("2026-11-30" to 2_650L, "2026-12-07" to 1_100L), weekly)
        val monthly = stats.observeTimeBucketSums(query(), TimeBucket.MONTH).first()
            .associate { it.bucket to it.totalCents }
        assertEquals(mapOf("2026-12-01" to 3_750L), monthly)

        // Restoring brings every figure back to the fixed ledger's hand-calculated values.
        assertEquals(1, db.transactionDao().setArchived(oldRowId, archived = false))
        assertEquals(4_650L, stats.observeSummary(query()).first().totalCents)
        assertEquals(mapOf("2026-11-30" to 3_550L, "2026-12-07" to 1_100L), stats.observeTimeBucketSums(query(), TimeBucket.WEEK).first().associate { it.bucket to it.totalCents })
    }
}
