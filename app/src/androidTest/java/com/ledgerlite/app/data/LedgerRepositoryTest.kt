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
