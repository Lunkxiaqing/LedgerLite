package com.ledgerlite.app.ui.home

import org.junit.Assert.assertEquals
import org.junit.Test

class RecentHeaderIndexTest {
    @Test
    fun recentHeaderFollowsHeroOptionalPermissionCardAndThePendingSection() {
        // hero, pending-header, one empty-state card
        assertEquals(3, recentHeaderIndex(listenerEnabled = true, pendingCount = 0))
        // hero, pending-header, three pending cards
        assertEquals(5, recentHeaderIndex(listenerEnabled = true, pendingCount = 3))
        // the "listening off" card adds exactly one item
        assertEquals(4, recentHeaderIndex(listenerEnabled = false, pendingCount = 0))
        // hero, permission-card, pending-header, two pending cards → header is item #5
        assertEquals(5, recentHeaderIndex(listenerEnabled = false, pendingCount = 2))
    }
}
