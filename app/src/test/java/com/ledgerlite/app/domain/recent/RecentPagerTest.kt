package com.ledgerlite.app.domain.recent

import org.junit.Assert.assertEquals
import org.junit.Test

class RecentPagerTest {
    @Test
    fun pageSizeIsTwentyRows() {
        assertEquals(20, RecentPager.PAGE_SIZE)
    }

    @Test
    fun pageCountFollowsTheRowCountWithNoUpperLimit() {
        assertEquals(0, RecentPager.pageCount(0))
        assertEquals(0, RecentPager.pageCount(-3))
        assertEquals(1, RecentPager.pageCount(1))
        assertEquals(1, RecentPager.pageCount(20))
        assertEquals(2, RecentPager.pageCount(21))
        assertEquals(2, RecentPager.pageCount(40))
        assertEquals(3, RecentPager.pageCount(41))
        // "页数不设上限": a very large ledger simply gets very many pages.
        assertEquals(500, RecentPager.pageCount(10_000))
    }

    @Test
    fun lastPageIsZeroBasedAndNeverNegative() {
        assertEquals(0, RecentPager.lastPage(0))
        assertEquals(0, RecentPager.lastPage(20))
        assertEquals(1, RecentPager.lastPage(21))
        assertEquals(499, RecentPager.lastPage(10_000))
    }

    @Test
    fun coercePagePullsAnOutOfRangePageBackIntoTheRowsThatExist() {
        // Archiving the last row of the last page leaves that page empty.
        assertEquals(1, RecentPager.coercePage(2, 21))
        assertEquals(0, RecentPager.coercePage(7, 0))
        assertEquals(0, RecentPager.coercePage(-3, 45))
        assertEquals(2, RecentPager.coercePage(2, 45))
    }

    @Test
    fun offsetIsThePageIndexTimesThePageSize() {
        assertEquals(0, RecentPager.offset(0))
        assertEquals(20, RecentPager.offset(1))
        assertEquals(140, RecentPager.offset(7))
        assertEquals(0, RecentPager.offset(-1))
    }
}
