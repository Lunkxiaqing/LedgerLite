package com.ledgerlite.app.domain.recent

/**
 * Paging rules of the home 最近流水 list: fixed page size, no cap on pages.
 * Pages are 0-based here; the UI displays them starting at 1.
 */
object RecentPager {
    const val PAGE_SIZE = 20

    fun pageCount(activeCount: Int): Int =
        if (activeCount <= 0) 0 else (activeCount + PAGE_SIZE - 1) / PAGE_SIZE

    /** Last valid page index for [activeCount]; 0 when the list is empty. */
    fun lastPage(activeCount: Int): Int = (pageCount(activeCount) - 1).coerceAtLeast(0)

    /** Keeps a page inside the current range, e.g. after the last row of a page is archived. */
    fun coercePage(page: Int, activeCount: Int): Int = page.coerceIn(0, lastPage(activeCount))

    fun offset(page: Int): Int = page.coerceAtLeast(0) * PAGE_SIZE
}
