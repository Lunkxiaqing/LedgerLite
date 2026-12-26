package com.ledgerlite.app.data

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.ledgerlite.app.data.db.AppDatabase
import com.ledgerlite.app.data.model.PendingStatus
import com.ledgerlite.app.data.model.TransactionEntity
import com.ledgerlite.app.data.repository.LedgerRepository
import com.ledgerlite.app.data.repository.RecordResult
import com.ledgerlite.app.data.repository.StatsRepository
import com.ledgerlite.app.domain.parser.ParseConfidence
import com.ledgerlite.app.domain.parser.PaymentNotificationFilter
import com.ledgerlite.app.domain.recent.RecentPager
import com.ledgerlite.app.domain.stats.StatsQuery
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class LedgerRepositoryTest {
    private lateinit var db: AppDatabase
    private lateinit var repository: LedgerRepository
    private lateinit var stats: StatsRepository
    private val wechat = PaymentNotificationFilter.WECHAT_PACKAGE
    private val postTime = 1_766_000_000_000L

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        repository = LedgerRepository(db, clock = { 1_766_000_100_000L })
        stats = StatsRepository(db.statsDao())
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun notificationOnlyCreatesPendingThenConfirmationIsAtomic() = runBlocking {
        assertNull(
            repository.enqueueNotification("com.example.other", "支付", "已支付¥35.50", "k0", postTime),
        )
        assertNull(
            repository.enqueueNotification(wechat, "微信", "晚上一起吃饭吗", "k1", postTime),
        )

        val pendingId = repository.enqueueNotification(
            wechat,
            "微信支付",
            "已支付¥35.50",
            "notification-key-1",
            postTime,
        )
        assertNotNull(pendingId)
        // Same notification update/delivery must not create a second queue row.
        assertNull(
            repository.enqueueNotification(
                wechat,
                "微信支付",
                "已支付¥35.50",
                "notification-key-1",
                postTime,
            ),
        )
        // A notification update may keep the same key/text but assign a new postTime.
        // While the original row is still PENDING it must not create a duplicate.
        assertNull(
            repository.enqueueNotification(
                wechat,
                "微信支付",
                "已支付¥35.50",
                "notification-key-1",
                postTime + 1_000L,
            ),
        )
        // A grouped child/summary pair has different keys but the same amount. While the
        // first row is still PENDING, the near-simultaneous sibling is suppressed.
        assertNull(
            repository.enqueueNotification(
                wechat,
                "微信",
                "微信支付: 已支付¥35.50",
                "group-summary-key",
                postTime + 2_000L,
            ),
        )
        assertEquals(1, repository.observePendingCount().first())
        assertEquals(0, repository.observeRecentTransactions(10).first().size)

        val pending = repository.getPending(pendingId!!)!!
        assertEquals(PendingStatus.PENDING, pending.status)
        assertEquals(3_550L, pending.parsedAmountCents)
        assertEquals(ParseConfidence.HIGH, pending.parseConfidence)
        assertEquals(postTime, pending.receivedAt)

        val created = repository.createCategory("饮食")
        val fallback = repository.getActiveItems(created.categoryId).single()
        assertEquals("其他", fallback.name)
        assertTrue(fallback.isFallback)
        assertEquals(created.fallbackItemId, fallback.id)

        val first = repository.recordTransaction(
            amountCents = 3_550L,
            categoryId = created.categoryId,
            itemId = created.fallbackItemId,
            note = "午饭",
            pendingId = pendingId,
        )
        assertTrue(first is RecordResult.Success)

        val recent = repository.observeRecentTransactions(10).first()
        assertEquals(1, recent.size)
        assertEquals(3_550L, recent.single().transaction.amountCents)
        assertEquals(postTime, recent.single().transaction.occurredAt) // receivedAt becomes occurredAt
        assertEquals(pendingId, recent.single().transaction.pendingEntryId)
        assertEquals("饮食", recent.single().categoryName)
        assertEquals(PendingStatus.RESOLVED, repository.getPending(pendingId)?.status)
        assertEquals(0, repository.observePendingCount().first())

        // The pending row can only be turned into a formal flow once.
        val second = repository.recordTransaction(
            amountCents = 9_900L,
            categoryId = created.categoryId,
            itemId = created.fallbackItemId,
            note = "duplicate",
            pendingId = pendingId,
        )
        assertTrue(second is RecordResult.Failure)
        assertEquals(1, repository.observeRecentTransactions(10).first().size)

        // Once resolved, a genuinely new notification with the same key/text is allowed.
        val reEnqueued = repository.enqueueNotification(
            wechat,
            "微信支付",
            "已支付¥35.50",
            "notification-key-1",
            postTime + 5_000L,
        )
        assertNotNull(reEnqueued)
        assertEquals(1, repository.observePendingCount().first())
    }

    @Test
    fun nearbySameAmountWindowIsBoundedForGenuinelySeparatePayments() = runBlocking {
        val first = repository.enqueueNotification(
            wechat,
            "微信支付",
            "已支付 4.00元",
            "pay-a",
            postTime,
        )
        assertNotNull(first)
        // Same source + amount ten seconds later (different key): likely child/summary sibling.
        assertNull(
            repository.enqueueNotification(
                wechat,
                "微信支付",
                "已支付 4.00元",
                "pay-b",
                postTime + 10_000L,
            ),
        )
        // Outside the 15-second sibling window: a second equal-amount payment is allowed.
        val later = repository.enqueueNotification(
            wechat,
            "微信支付",
            "已支付 4.00元",
            "pay-c",
            postTime + 20_000L,
        )
        assertNotNull(later)
        assertEquals(2, repository.observePendingCount().first())
    }

    @Test
    fun catchUpReScanNeverRequeuesNotificationsThatWereHandledBefore() = runBlocking {
        // A live delivery creates the queue row.
        val pendingId = repository.enqueueNotification(
            wechat,
            "微信支付",
            "已支付 4.00元",
            "pay-a",
            postTime,
        )!!
        // A re-scan of the same notification is ignored while it is still PENDING...
        assertNull(
            repository.enqueueNotification(wechat, "微信支付", "已支付 4.00元", "pay-a", postTime, catchUp = true),
        )

        // ...and also after the user confirmed it, even though the notification is
        // still in the shade.
        val created = repository.createCategory("饮食")
        assertTrue(
            repository.recordTransaction(400L, created.categoryId, created.fallbackItemId, "", pendingId = pendingId)
                is RecordResult.Success,
        )
        assertNull(
            repository.enqueueNotification(wechat, "微信支付", "已支付 4.00元", "pay-a", postTime, catchUp = true),
        )
        assertEquals(0, repository.observePendingCount().first())
        // A re-post (new postTime) is a genuinely new payment and is still accepted.
        val again = repository.enqueueNotification(wechat, "微信支付", "已支付 4.00元", "pay-a", postTime + 60_000L)
        assertNotNull(again)

        // Dismissed rows behave the same as resolved ones.
        assertTrue(repository.dismissPending(again!!))
        assertNull(
            repository.enqueueNotification(
                wechat,
                "微信支付",
                "已支付 4.00元",
                "pay-a",
                postTime + 60_000L,
                catchUp = true,
            ),
        )

        // A group summary that was never delivered live is merged into its already
        // handled child on a re-scan instead of resurrecting the same payment...
        assertNull(
            repository.enqueueNotification(
                wechat,
                "微信",
                "微信支付: 已支付 4.00元",
                "summary-key",
                postTime + 2_000L,
                catchUp = true,
            ),
        )
        // ...while the live path keeps its PENDING-only window.
        assertNotNull(
            repository.enqueueNotification(
                wechat,
                "微信",
                "微信支付: 已支付 4.00元",
                "summary-key-live",
                postTime + 3_000L,
            ),
        )
        assertEquals(1, repository.observePendingCount().first())
    }

    @Test
    fun editChangesContentButKeepsWhenThePaymentHappened() = runBlocking {
        val created = repository.createCategory("饮食")
        val lunch = repository.createItem(created.categoryId, "午饭")
        val occurredAt = 1_766_000_000_000L
        repository.recordTransaction(1_250L, created.categoryId, lunch, "午饭", occurredAt = occurredAt)
        val id = repository.observeRecentTransactions(10).first().single().transaction.id

        assertTrue(
            repository.updateTransaction(id, 1_800L, created.categoryId, created.fallbackItemId, "和同事的午饭")
                is RecordResult.Success,
        )
        val edited = repository.getTransaction(id)!!.transaction
        assertEquals(1_800L, edited.amountCents)
        assertEquals(created.fallbackItemId, edited.itemId)
        assertEquals("和同事的午饭", edited.note)
        assertEquals(occurredAt, edited.occurredAt)
        assertEquals(1_766_000_100_000L, edited.createdAt) // first recorded at the fixed test clock
        assertFalse(edited.isArchived)
        assertEquals(1, repository.observeActiveTransactionCount().first())

        // Same validation as a new entry, and a rejected edit writes nothing.
        assertEquals(
            RecordResult.Failure("金额必须大于 0"),
            repository.updateTransaction(id, 0L, created.categoryId, lunch, ""),
        )
        val other = repository.createCategory("生活")
        assertTrue(
            repository.updateTransaction(id, 100L, other.categoryId, lunch, "") is RecordResult.Failure,
        )
        assertTrue(
            repository.updateTransaction(id, 100L, other.categoryId, created.fallbackItemId, "") is RecordResult.Failure,
        )
        assertTrue(
            repository.updateTransaction(999_999L, 100L, created.categoryId, lunch, "") is RecordResult.Failure,
        )
        assertEquals(1_800L, repository.getTransaction(id)!!.transaction.amountCents)
    }

    @Test
    fun archivedTransactionsLeaveRecentAndEveryStatisticUntilRestored() = runBlocking {
        val created = repository.createCategory("饮食")
        val at = 1_766_000_000_000L
        val first = (repository.recordTransaction(1_000L, created.categoryId, created.fallbackItemId, "a", occurredAt = at)
            as RecordResult.Success).transactionId
        repository.recordTransaction(2_000L, created.categoryId, created.fallbackItemId, "b", occurredAt = at + 1_000L)
        val range = StatsQuery(at - 1L, at + 10_000L)
        assertEquals(3_000L, repository.observeRangeSummary(at - 1L, at + 10_000L).first().totalCents)
        assertEquals(2, repository.observeActiveTransactionCount().first())
        assertEquals(0, repository.observeArchivedCount().first())

        assertTrue(repository.setTransactionArchived(first, archived = true))
        assertFalse(repository.setTransactionArchived(first, archived = true)) // already archived
        assertFalse(repository.setTransactionArchived(999_999L, archived = true))
        assertEquals(listOf("b"), repository.observeRecentTransactions(10).first().map { it.transaction.note })
        assertEquals(listOf("a"), repository.observeArchivedTransactions().first().map { it.transaction.note })
        assertEquals(1, repository.observeActiveTransactionCount().first())
        assertEquals(1, repository.observeArchivedCount().first())
        // Home hero and the statistics page both drop it.
        assertEquals(2_000L, repository.observeRangeSummary(at - 1L, at + 10_000L).first().totalCents)
        assertEquals(2_000L, stats.observeSummary(range).first().totalCents)
        assertEquals(1, stats.observeSummary(range).first().count)
        assertTrue(
            repository.updateTransaction(first, 1L, created.categoryId, created.fallbackItemId, "")
                is RecordResult.Failure,
        )

        assertTrue(repository.setTransactionArchived(first, archived = false))
        assertEquals(2, repository.observeActiveTransactionCount().first())
        assertEquals(0, repository.observeArchivedCount().first())
        assertEquals(3_000L, stats.observeSummary(range).first().totalCents)
        assertEquals(3_000L, repository.observeRangeSummary(at - 1L, at + 10_000L).first().totalCents)
    }

    @Test
    fun recentPagesHoldTwentyRowsNewestFirstWithNoCap() = runBlocking {
        val created = repository.createCategory("饮食")
        val base = 1_766_000_000_000L
        for (n in 1..45) {
            repository.recordTransaction(
                (n * 100).toLong(),
                created.categoryId,
                created.fallbackItemId,
                "t$n",
                occurredAt = base + n,
            )
        }
        val page0 = repository.observeRecentPage(0).first()
        val page1 = repository.observeRecentPage(1).first()
        val page2 = repository.observeRecentPage(2).first()
        assertEquals(20, page0.size)
        assertEquals(20, page1.size)
        assertEquals(5, page2.size)
        val notes = (page0 + page1 + page2).map { it.transaction.note }
        // Newest first, each row exactly once, no overlap between pages.
        assertEquals((45 downTo 1).map { "t$it" }, notes)
        assertEquals(45, notes.toSet().size)
        assertEquals(3, RecentPager.pageCount(repository.observeActiveTransactionCount().first()))
        assertEquals(RecentPager.PAGE_SIZE, repository.observeRecentTransactions().first().size)
        // Beyond the last page: an empty page, never an error.
        assertTrue(repository.observeRecentPage(3).first().isEmpty())
        // A negative page is clamped to the first one.
        assertEquals("t45", repository.observeRecentPage(-1).first().first().transaction.note)
    }

    @Test
    fun archivedSameNameCategoryIsRestoredWhenItsNameIsFreeAgain() = runBlocking {
        val first = repository.createCategory("饮食")
        repository.archiveCategory(first.categoryId)
        assertTrue(repository.activeCategoryExists("饮食").not())
        assertEquals(listOf(first.categoryId), repository.findArchivedCategoriesWithName("饮食").map { it.id })

        val restored = repository.restoreCategory(first.categoryId)
        assertEquals("饮食", restored.name)
        assertFalse(restored.isArchived)
        assertTrue(repository.activeCategoryExists("饮食"))
        assertTrue(repository.findArchivedCategoriesWithName("饮食").isEmpty())
    }

    @Test
    fun supersededArchivedCategoryMovesItsHistoryWhenDeletedForGood() = runBlocking {
        val old = repository.createCategory("饮食")
        val oldLunch = repository.createItem(old.categoryId, "午饭")
        repository.recordTransaction(1_200L, old.categoryId, oldLunch, "old lunch", occurredAt = 1L)
        repository.archiveCategory(old.categoryId)

        // The user insists on a second category with the same name.
        val active = repository.createCategory("饮食")
        assertTrue(repository.activeCategoryExists("饮食"))
        assertEquals(listOf(old.categoryId), repository.findArchivedCategoriesWithName("饮食").map { it.id })
        // Creating a third one collides with the active one, archived or not.
        assertTrue(runCatching { repository.createCategory("饮食") }.exceptionOrNull() is IllegalArgumentException)
        // The old category can no longer be restored…
        assertTrue(
            runCatching { repository.restoreCategory(old.categoryId) }.exceptionOrNull() is IllegalArgumentException,
        )

        // …so it is deleted for good, and its history moves to the new one's 「其他」.
        val summary = repository.summaryForCategory(old.categoryId)
        assertEquals(1, summary.count)
        assertEquals(1_200L, summary.totalCents)
        assertEquals(1, repository.permanentlyDeleteArchivedCategory(old.categoryId))
        assertTrue(repository.observeAllCategories().first().none { it.id == old.categoryId })
        assertTrue(repository.observeAllItems().first().none { it.categoryId == old.categoryId })

        val moved = repository.observeRecentTransactions(10).first().single()
        assertEquals(1_200L, moved.transaction.amountCents)
        assertEquals("old lunch", moved.transaction.note)
        assertEquals(1L, moved.transaction.occurredAt)
        assertEquals(active.categoryId, moved.transaction.categoryId)
        assertEquals(active.fallbackItemId, moved.transaction.itemId)
        assertEquals("饮食 · 其他", "${moved.categoryName} · ${moved.itemName}")

        // An active category is never part of the real delete.
        assertTrue(
            runCatching { repository.permanentlyDeleteArchivedCategory(active.categoryId) }
                .exceptionOrNull() is IllegalArgumentException,
        )
    }

    @Test
    fun dismissIsSoftAndDismissedItemsCannotBecomeTransactions() = runBlocking {
        val pendingId = repository.enqueueNotification(
            wechat,
            "支付宝",
            "支付订单号2026122012345",
            "low-confidence",
            postTime,
        )!!
        val pending = repository.getPending(pendingId)!!
        assertNull(pending.parsedAmountCents)
        assertEquals(ParseConfidence.LOW, pending.parseConfidence)

        assertTrue(repository.dismissPending(pendingId))
        assertFalse(repository.dismissPending(pendingId)) // already ignored
        assertEquals(PendingStatus.DISMISSED, repository.getPending(pendingId)?.status)
        assertEquals(0, repository.observePendingCount().first())

        val created = repository.createCategory("饮食")
        val result = repository.recordTransaction(
            amountCents = 1_000L,
            categoryId = created.categoryId,
            itemId = created.fallbackItemId,
            note = "",
            pendingId = pendingId,
        )
        assertTrue(result is RecordResult.Failure)
        assertTrue(repository.observeRecentTransactions(10).first().isEmpty())
    }

    @Test
    fun archiveIsSoftAndHistoricalRowsRemainLinkedAndCounted() = runBlocking {
        val created = repository.createCategory("生活")
        val itemId = repository.createItem(created.categoryId, "日用品")
        val occurredAt = 1_766_000_000_000L
        assertTrue(
            repository.recordTransaction(
                amountCents = 500L,
                categoryId = created.categoryId,
                itemId = itemId,
                note = "纸巾",
                occurredAt = occurredAt,
            ) is RecordResult.Success,
        )

        repository.archiveItem(itemId)
        val item = repository.getItem(itemId)!!
        assertTrue(item.isArchived) // row is still there
        assertEquals(1, repository.observeRecentTransactions(10).first().size)

        // Archived item cannot be used for a new transaction, but its history stays in stats.
        val archivedItemResult = repository.recordTransaction(
            amountCents = 600L,
            categoryId = created.categoryId,
            itemId = itemId,
            note = "",
            occurredAt = occurredAt + 1_000L,
        )
        assertTrue(archivedItemResult is RecordResult.Failure)

        repository.archiveCategory(created.categoryId)
        val category = repository.observeAllCategories().first().single { it.id == created.categoryId }
        assertTrue(category.isArchived)
        assertTrue(repository.observeActiveCategories().first().none { it.id == created.categoryId })
        assertEquals(1, repository.observeRecentTransactions(10).first().size)
        val statsQuery = StatsQuery(occurredAt - 1_000L, occurredAt + 2_000L)
        assertEquals(500L, stats.observeSummary(statsQuery).first().totalCents)
        assertEquals(
            500L,
            stats.observeCategorySums(statsQuery).first().single().totalCents,
        )

        // The “其他” fallback is protected from archiving/renaming.
        val forbiddenArchive = runCatching { repository.archiveItem(created.fallbackItemId) }.exceptionOrNull()
        assertTrue(forbiddenArchive is IllegalArgumentException)
        val forbiddenRename = runCatching { repository.renameItem(created.fallbackItemId, "杂项") }.exceptionOrNull()
        assertTrue(forbiddenRename is IllegalArgumentException)
    }

    @Test
    fun validationRejectsBlankDuplicateOverlongAndMismatchedInputs() = runBlocking {
        val food = repository.createCategory("饮食")
        val life = repository.createCategory("生活")
        val lunch = repository.createItem(food.categoryId, "午饭")
        val lifeItem = repository.getActiveItems(life.categoryId).single()

        assertTrue(runCatching { repository.createCategory("  ") }.isFailure)
        assertTrue(runCatching { repository.createCategory("饮食") }.isFailure)
        assertTrue(runCatching { repository.createCategory("字".repeat(17)) }.isFailure)
        assertTrue(runCatching { repository.createItem(food.categoryId, "午饭") }.isFailure)

        assertEquals(
            RecordResult.Failure("金额必须大于 0"),
            repository.recordTransaction(0L, food.categoryId, lunch, ""),
        )
        val mismatch = repository.recordTransaction(100L, life.categoryId, lunch, "")
        assertTrue(mismatch is RecordResult.Failure)
        val tooLongNote = repository.recordTransaction(100L, food.categoryId, lunch, "字".repeat(101))
        assertTrue(tooLongNote is RecordResult.Failure)
        assertEquals(0, repository.observeRecentTransactions(10).first().size)

        // Items from another category must never leave an invalid formal transaction.
        assertTrue(
            repository.recordTransaction(100L, life.categoryId, lifeItem.id, "ok") is RecordResult.Success,
        )
        assertEquals(1, repository.observeRecentTransactions(10).first().size)
    }
}
