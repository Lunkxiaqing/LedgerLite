package com.ledgerlite.app.ui.home

import com.ledgerlite.app.data.model.TransactionEntity
import com.ledgerlite.app.data.model.TransactionWithDetails
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class RecentListGroupsTest {
    private val zone = ZoneId.of("Asia/Shanghai")
    private val today = LocalDate.of(2026, 12, 26)

    private fun row(
        id: Long,
        date: LocalDate,
        hour: Int,
        minute: Int,
        amount: Long = 100L,
    ): TransactionWithDetails = TransactionWithDetails(
        transaction = TransactionEntity(
            id = id,
            amountCents = amount,
            categoryId = 1,
            itemId = 1,
            note = "",
            occurredAt = LocalDateTime.of(date, java.time.LocalTime.of(hour, minute))
                .atZone(zone)
                .toInstant()
                .toEpochMilli(),
            createdAt = 0L,
        ),
        categoryName = "饮食",
        itemName = "午饭",
    )

    @Test
    fun emptyInputProducesNoSeparators() {
        assertTrue(RecentListGroups.build(emptyList(), zone, today).isEmpty())
    }

    @Test
    fun rowsAreSplitByDateNewestFirstAndKeepTheirOwnOrder() {
        val yesterday1 = row(1, today.minusDays(1), 9, 30, 1200L)
        val yesterday2 = row(2, today.minusDays(1), 20, 15, 3050L)
        val today1 = row(3, today, 8, 5, 600L)
        val today2 = row(4, today, 12, 40, 2500L)
        val today3 = row(5, today, 19, 0, 1800L)
        val older = row(6, today.minusDays(3), 22, 0, 9900L)
        // The repository emits newest first; the grouping must not reorder rows.
        val groups = RecentListGroups.build(listOf(today3, today2, today1, yesterday2, yesterday1, older), zone, today)

        assertEquals(1, groups.size)
        assertEquals(2026, groups.single().year)
        assertEquals("2026年", groups.single().label)
        val days = groups.single().days
        assertEquals(
            listOf(today, today.minusDays(1), today.minusDays(3)),
            days.map { it.date },
        )
        assertEquals(listOf("12.26", "12.25", "12.23"), days.map { it.label })
        assertEquals(listOf("今天", "昨天", null), days.map { it.hint })
        assertEquals(listOf(5L, 4L, 3L), days[0].transactions.map { it.transaction.id })
        assertEquals(listOf(2L, 1L), days[1].transactions.map { it.transaction.id })
    }

    @Test
    fun yearIsTheOnlySeparatorAboveDates() {
        val newYear = row(1, today, 10, 0)
        val lastDayOfLastYear = row(2, LocalDate.of(2025, 12, 31), 23, 59)
        val midLastYear = row(3, LocalDate.of(2025, 6, 15), 12, 0)
        val groups = RecentListGroups.build(listOf(newYear, lastDayOfLastYear, midLastYear), zone, today)

        assertEquals(listOf(2026, 2025), groups.map { it.year })
        assertEquals(listOf("2026年", "2025年"), groups.map { it.label })
        // No month separator inside 2025: June and December are plain day groups.
        assertEquals(listOf("12.31", "06.15"), groups[1].days.map { it.label })
        // The relative hint is independent of the year grouping.
        assertEquals(listOf("今天", null, null), groups.flatMap { it.days }.map { it.hint })
    }

    @Test
    fun datesAreResolvedInTheGivenZone() {
        // 00:30 on 2026-12-26 in Shanghai is 16:30 on 2026-12-25 in UTC.
        val atLocalMidnightPlus30 = row(1, today, 0, 30)
        val shanghai = RecentListGroups.build(listOf(atLocalMidnightPlus30), zone, today)
        val utc = RecentListGroups.build(listOf(atLocalMidnightPlus30), ZoneId.of("UTC"), today)
        assertEquals("12.26", shanghai.single().days.single().label)
        assertEquals("12.25", utc.single().days.single().label)
        assertEquals("今天", shanghai.single().days.single().hint)
        // The same instant is already "yesterday" when its UTC date is compared to today.
        assertEquals("昨天", utc.single().days.single().hint)
    }

    @Test
    fun anUnsortedInputStillYieldsDescendingDates() {
        val later = row(1, today, 18, 0)
        val earlier = row(2, today.minusDays(2), 8, 0)
        val middle = row(3, today.minusDays(1), 8, 0)
        val groups = RecentListGroups.build(listOf(earlier, later, middle), zone, today)
        assertEquals(
            listOf(today, today.minusDays(1), today.minusDays(2)),
            groups.single().days.map { it.date },
        )
    }
}
