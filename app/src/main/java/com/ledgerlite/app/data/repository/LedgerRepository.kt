package com.ledgerlite.app.data.repository

import androidx.room.withTransaction
import com.ledgerlite.app.data.db.AppDatabase
import com.ledgerlite.app.data.model.Category
import com.ledgerlite.app.data.model.FilterSummary
import com.ledgerlite.app.data.model.Item
import com.ledgerlite.app.data.model.PendingEntry
import com.ledgerlite.app.data.model.PendingStatus
import com.ledgerlite.app.data.model.TransactionEntity
import com.ledgerlite.app.data.model.TransactionWithDetails
import com.ledgerlite.app.domain.parser.NotificationParser
import com.ledgerlite.app.domain.parser.ParsedAmount
import com.ledgerlite.app.domain.parser.ParseConfidence
import com.ledgerlite.app.domain.parser.ParseRule
import com.ledgerlite.app.domain.parser.PaymentNotificationFilter
import com.ledgerlite.app.domain.recent.RecentPager
import java.security.MessageDigest
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first

data class CreatedCategory(
    val categoryId: Long,
    val fallbackItemId: Long,
)

sealed interface RecordResult {
    data class Success(val transactionId: Long) : RecordResult
    data class Failure(val message: String) : RecordResult
}

/**
 * Single write boundary for notification output, pending queue and formal ledger.
 * PaymentNotificationListener never inserts a formal transaction itself.
 */
class LedgerRepository(
    private val db: AppDatabase,
    private val clock: () -> Long = System::currentTimeMillis,
) {
    private val categoryDao = db.categoryDao()
    private val itemDao = db.itemDao()
    private val pendingDao = db.pendingEntryDao()
    private val transactionDao = db.transactionDao()

    fun observeActiveCategories(): Flow<List<Category>> = categoryDao.observeActive()
    fun observeAllCategories(): Flow<List<Category>> = categoryDao.observeAll()
    fun observeActiveItems(): Flow<List<Item>> = itemDao.observeActive()
    fun observeAllItems(): Flow<List<Item>> = itemDao.observeAll()
    fun observePending(): Flow<List<PendingEntry>> = pendingDao.observePending()
    fun observePendingCount(): Flow<Int> = pendingDao.observePendingCount()
    fun observeRecentTransactions(limit: Int = 20): Flow<List<TransactionWithDetails>> =
        transactionDao.observeRecent(limit)
    fun observeRangeSummary(startInclusive: Long, endExclusive: Long) =
        transactionDao.observeRangeSummary(startInclusive, endExclusive)

    /** Page [page] (0-based) of active rows, newest first; see [RecentPager] for the rules. */
    fun observeRecentPage(page: Int): Flow<List<TransactionWithDetails>> =
        transactionDao.observePage(RecentPager.PAGE_SIZE, RecentPager.offset(page))

    fun observeActiveTransactionCount(): Flow<Int> = transactionDao.observeActiveCount()
    fun observeArchivedCount(): Flow<Int> = transactionDao.observeArchivedCount()
    fun observeArchivedTransactions(): Flow<List<TransactionWithDetails>> = transactionDao.observeArchived()

    suspend fun getActiveCategories(): List<Category> = categoryDao.getActive()
    suspend fun getActiveItems(categoryId: Long): List<Item> = itemDao.getActiveByCategory(categoryId)
    suspend fun getItem(id: Long): Item? = itemDao.getById(id)
    suspend fun getPending(id: Long): PendingEntry? = pendingDao.getById(id)
    suspend fun getTransaction(id: Long): TransactionWithDetails? = transactionDao.getWithDetails(id)

    /** Page-turn safety net: keeps the requested page inside the rows that still exist. */
    suspend fun coercePage(page: Int): Int = RecentPager.coercePage(page, transactionDao.observeActiveCount().first())

    /**
     * Soft removal of one formal transaction: it leaves 最近流水 and every statistic
     * immediately, and stays in the database until [setTransactionArchived] is called
     * with `archived = false` again. `occurredAt` and every other field are untouched.
     *
     * @return false when the row does not exist or was already in the requested state.
     */
    suspend fun setTransactionArchived(id: Long, archived: Boolean): Boolean =
        transactionDao.setArchived(id, archived) == 1

    /**
     * Content edit of an active transaction from 最近流水. Same validation as a new
     * entry; only amount, category, item and note change. When the payment happened
     * (`occurredAt`), when it was first recorded (`createdAt`) and the notification it
     * came from (`pendingEntryId`) are deliberately not editable.
     */
    suspend fun updateTransaction(
        transactionId: Long,
        amountCents: Long,
        categoryId: Long,
        itemId: Long,
        note: String,
    ): RecordResult {
        inputProblem(amountCents, note)?.let { return RecordResult.Failure(it) }
        return db.withTransaction {
            val existing = transactionDao.getById(transactionId)
                ?: return@withTransaction RecordResult.Failure("这笔流水不存在，请返回首页")
            if (existing.isArchived) {
                return@withTransaction RecordResult.Failure("已归档的流水不能修改，请先在统计页恢复")
            }
            targetProblem(categoryId, itemId)?.let { return@withTransaction RecordResult.Failure(it) }
            transactionDao.updateActive(transactionId, amountCents, categoryId, itemId, note.trim())
            RecordResult.Success(transactionId)
        }
    }

    /**
     * Entry point used by the notification listener. It re-checks the package and
     * keyword gate (defence in depth), runs the pure parser, and inserts only a
     * PENDING row. Duplicate deliveries of the same notification are ignored.
     *
     * @param catchUp true when the notification was re-read from the shade instead of
     * delivered live. Such a notification may have been handled minutes or hours ago
     * and already confirmed/ignored, so the exact same instance (same key, text and
     * postTime) is never queued twice regardless of the earlier row's status.
     * @return new pending id, or null when rejected as out-of-scope/duplicate.
     */
    suspend fun enqueueNotification(
        packageName: String,
        title: String,
        content: String,
        notificationKey: String,
        postTime: Long,
        catchUp: Boolean = false,
    ): Long? {
        if (!PaymentNotificationFilter.shouldProcess(packageName, title, content)) return null
        val rawText = buildString {
            if (title.isNotBlank()) append(title.trim())
            if (title.isNotBlank() && content.isNotBlank()) append('\n')
            if (content.isNotBlank()) append(content.trim())
        }
        val parsed: ParsedAmount = NotificationParser.parse(rawText)
        val now = clock()
        val receivedAt = if (postTime > 0L) postTime else now
        // Stable identity for one notification slot + text. Notification updates often
        // replace `Notification.when`/postTime while keeping the same key, so postTime
        // must not be part of the pending-dedupe identity. After the user resolves the
        // earlier queue row, an identical later notification is allowed to enqueue again.
        val dedupeKey = sha256("$packageName|$notificationKey|$rawText")
        val entry = PendingEntry(
            rawNotificationText = rawText,
            parsedAmountCents = parsed.amountCents,
            sourcePackage = packageName,
            receivedAt = receivedAt,
            status = PendingStatus.PENDING,
            parseConfidence = parsed.confidence,
            parseRule = parsed.rule.name,
            dedupeKey = dedupeKey,
        )
        return db.withTransaction {
            if (pendingDao.countPendingByDedupeKey(dedupeKey) > 0) {
                return@withTransaction null
            }
            if (catchUp && pendingDao.countByDedupeKeyAtTime(dedupeKey, receivedAt) > 0) {
                // Same notification instance, handled before. Its slot is still in the
                // shade but it must not come back after being confirmed or ignored.
                return@withTransaction null
            }
            // A grouped notification may produce both a child and a summary carrying the
            // same paid amount (different notification keys). Suppress that near-simultaneous
            // sibling while the first row is still PENDING. The bounded window means two
            // genuinely separate equal-amount payments a little later are still both queued.
            if (parsed.amountCents != null) {
                val fromInclusive = maxOf(0L, receivedAt - NEAR_DUPLICATE_WINDOW_MS)
                val toInclusive = receivedAt + NEAR_DUPLICATE_WINDOW_MS
                if (
                    pendingDao.countNearbySameAmount(
                        sourcePackage = packageName,
                        amountCents = parsed.amountCents,
                        fromInclusive = fromInclusive,
                        toInclusive = toInclusive,
                        excludingKey = dedupeKey,
                        pendingOnly = true,
                    ) > 0
                ) {
                    return@withTransaction null
                }
                // On a re-scan the sibling may have been resolved already; its group
                // summary is still the same payment and must stay merged.
                if (
                    catchUp &&
                    pendingDao.countNearbySameAmount(
                        sourcePackage = packageName,
                        amountCents = parsed.amountCents,
                        fromInclusive = fromInclusive,
                        toInclusive = toInclusive,
                        excludingKey = dedupeKey,
                        pendingOnly = false,
                    ) > 0
                ) {
                    return@withTransaction null
                }
            }
            pendingDao.insertIgnore(entry).takeIf { it != -1L }
        }
    }

    /** Left-swipe ignore. Only a PENDING row can transition to DISMISSED. */
    suspend fun dismissPending(id: Long): Boolean =
        pendingDao.dismiss(id, clock()) == 1

    suspend fun createCategory(rawName: String): CreatedCategory {
        val name = validateName(rawName)
        return db.withTransaction {
            if (categoryDao.countActiveWithName(name) > 0) {
                throw IllegalArgumentException("已有同名分区")
            }
            val categoryId = categoryDao.insert(
                Category(
                    name = name,
                    sortOrder = categoryDao.maxSortOrder() + 1,
                    createdAt = clock(),
                ),
            )
            // Soft fallback so a formal transaction can never have an empty item.
            // “其他” is protected from rename/archive/delete.
            val fallbackItemId = itemDao.insert(
                Item(
                    categoryId = categoryId,
                    name = FALLBACK_ITEM_NAME,
                    sortOrder = FALLBACK_SORT_ORDER,
                    isFallback = true,
                    createdAt = clock(),
                ),
            )
            CreatedCategory(categoryId, fallbackItemId)
        }
    }

    suspend fun renameCategory(id: Long, rawName: String) {
        val name = validateName(rawName)
        val category = categoryDao.getById(id) ?: throw IllegalArgumentException("分区不存在")
        if (category.isArchived) throw IllegalArgumentException("已归档的分区不能重命名")
        if (categoryDao.countActiveWithName(name, excludingId = id) > 0) {
            throw IllegalArgumentException("已有同名分区")
        }
        categoryDao.update(category.copy(name = name))
    }

    suspend fun archiveCategory(id: Long) {
        val category = categoryDao.getById(id) ?: throw IllegalArgumentException("分区不存在")
        if (!category.isArchived) categoryDao.setArchived(id, true)
    }

    /** @return the restored category, so a caller can select it right away. */
    suspend fun restoreCategory(id: Long): Category {
        val category = categoryDao.getById(id) ?: throw IllegalArgumentException("分区不存在")
        if (!category.isArchived) return category
        if (categoryDao.countActiveWithName(category.name, excludingId = id) > 0) {
            throw IllegalArgumentException("已有同名分区，无法恢复")
        }
        categoryDao.setArchived(id, false)
        return category.copy(isArchived = false)
    }

    /** Creating a category that only collides with archived ones is allowed (see below). */
    suspend fun activeCategoryExists(name: String): Boolean = categoryDao.countActiveWithName(name) > 0

    /** Archived categories carrying exactly [name], newest first. */
    suspend fun findArchivedCategoriesWithName(name: String): List<Category> =
        categoryDao.getArchivedWithName(name)

    suspend fun summaryForCategory(categoryId: Long): FilterSummary =
        transactionDao.summaryForCategory(categoryId)

    /**
     * The one physical delete in the app, for an archived category that has been
     * superseded by a same-named active one and therefore can never be restored.
     *
     * The ledger is never thrown away: every transaction of the old category is moved
     * to the active same-named category's protected 「其他」 item first (amount, note
     * and time unchanged), then the old items and the category row are deleted. All
     * of it is one SQLite transaction, so a failure leaves the old category intact.
     *
     * @return how many transactions were moved.
     */
    suspend fun permanentlyDeleteArchivedCategory(categoryId: Long): Int {
        return db.withTransaction {
            val category = categoryDao.getById(categoryId)
                ?: throw IllegalArgumentException("分区不存在")
            if (!category.isArchived) throw IllegalArgumentException("只能彻底删除已归档的分区")
            val active = categoryDao.getActive().firstOrNull { it.name == category.name }
                ?: throw IllegalArgumentException("没有正在使用的同名分区，无法转移历史流水")
            val fallback = itemDao.getFallback(active.id)
                ?: throw IllegalArgumentException("同名分区缺少兜底条目")
            val moved = transactionDao.moveAllTo(category.id, active.id, fallback.id)
            itemDao.deleteByCategory(category.id)
            check(categoryDao.deleteArchivedById(category.id) == 1) { "分区删除失败" }
            moved
        }
    }

    suspend fun createItem(categoryId: Long, rawName: String): Long {
        val name = validateName(rawName)
        return db.withTransaction {
            val category = categoryDao.getById(categoryId)
            if (category == null || category.isArchived) {
                throw IllegalArgumentException("分区不存在或已归档")
            }
            if (itemDao.countActiveWithName(categoryId, name) > 0) {
                throw IllegalArgumentException("该分区下已有同名条目")
            }
            itemDao.insert(
                Item(
                    categoryId = categoryId,
                    name = name,
                    // Regular items always sort before the protected “其他” fallback.
                    sortOrder = itemDao.maxRegularSortOrder(categoryId) + 1,
                    createdAt = clock(),
                ),
            )
        }
    }

    suspend fun renameItem(id: Long, rawName: String) {
        val name = validateName(rawName)
        val item = itemDao.getById(id) ?: throw IllegalArgumentException("条目不存在")
        if (item.isFallback) throw IllegalArgumentException("「其他」是兜底条目，不能修改")
        if (item.isArchived) throw IllegalArgumentException("已归档的条目不能重命名")
        if (itemDao.countActiveWithName(item.categoryId, name, excludingId = id) > 0) {
            throw IllegalArgumentException("该分区下已有同名条目")
        }
        itemDao.update(item.copy(name = name))
    }

    suspend fun archiveItem(id: Long) {
        val item = itemDao.getById(id) ?: throw IllegalArgumentException("条目不存在")
        if (item.isFallback) throw IllegalArgumentException("「其他」是兜底条目，不能归档")
        if (!item.isArchived) itemDao.setArchived(id, true)
    }

    suspend fun restoreItem(id: Long) {
        val item = itemDao.getById(id) ?: throw IllegalArgumentException("条目不存在")
        if (itemDao.countActiveWithName(item.categoryId, item.name, excludingId = id) > 0) {
            throw IllegalArgumentException("该分区下已有同名条目，无法恢复")
        }
        itemDao.setArchived(id, false)
    }

    /**
     * Atomically turns a validated form into a formal transaction. When pendingId is
     * non-null the queue row must still be PENDING and is marked RESOLVED in the same
     * SQLite transaction. The notification's receivedAt becomes occurredAt so the
     * statistics reflect when the payment notification arrived, not when it was filed.
     */
    suspend fun recordTransaction(
        amountCents: Long,
        categoryId: Long,
        itemId: Long,
        note: String,
        occurredAt: Long = clock(),
        pendingId: Long? = null,
    ): RecordResult {
        inputProblem(amountCents, note)?.let { return RecordResult.Failure(it) }
        val now = clock()
        return db.withTransaction {
            targetProblem(categoryId, itemId)?.let { return@withTransaction RecordResult.Failure(it) }

            if (pendingId != null) {
                val pending = pendingDao.getById(pendingId)
                    ?: return@withTransaction RecordResult.Failure("待记账条目不存在")
                if (pending.status != PendingStatus.PENDING) {
                    return@withTransaction RecordResult.Failure("该待记账条目已处理")
                }
                if (pendingDao.markResolved(pendingId, now) != 1) {
                    return@withTransaction RecordResult.Failure("该待记账条目已处理")
                }
                val txId = transactionDao.insert(
                    TransactionEntity(
                        amountCents = amountCents,
                        categoryId = categoryId,
                        itemId = itemId,
                        note = note.trim(),
                        occurredAt = pending.receivedAt,
                        createdAt = now,
                        pendingEntryId = pendingId,
                    ),
                )
                RecordResult.Success(txId)
            } else {
                val txId = transactionDao.insert(
                    TransactionEntity(
                        amountCents = amountCents,
                        categoryId = categoryId,
                        itemId = itemId,
                        note = note.trim(),
                        occurredAt = occurredAt,
                        createdAt = now,
                    ),
                )
                RecordResult.Success(txId)
            }
        }
    }

    /** Shared by new entries and edits: null when the amount / note pair is acceptable. */
    private fun inputProblem(amountCents: Long, note: String): String? = when {
        amountCents == 0L -> "金额必须大于 0"
        note.length > MAX_NOTE_LENGTH -> "细则不能超过 $MAX_NOTE_LENGTH 个字"
        else -> null
    }

    /** Shared by new entries and edits: null when the category / item pair can be filed. */
    private suspend fun targetProblem(categoryId: Long, itemId: Long): String? {
        val category = categoryDao.getById(categoryId)
        val item = itemDao.getById(itemId)
        return when {
            category == null || category.isArchived -> "分区不存在或已归档，请重新选择"
            item == null || item.isArchived -> "条目不存在或已归档，请重新选择"
            item.categoryId != categoryId -> "条目与分区不匹配，请重新选择"
            else -> null
        }
    }

    private fun validateName(rawName: String): String {
        val name = rawName.trim()
        require(name.isNotEmpty()) { "名称不能为空" }
        require(name.length <= MAX_NAME_LENGTH) { "名称不能超过 $MAX_NAME_LENGTH 个字" }
        return name
    }

    private fun sha256(value: String): String =
        MessageDigest.getInstance("SHA-256")
            .digest(value.toByteArray(Charsets.UTF_8))
            .joinToString("") { "%02x".format(it) }

    companion object {
        const val MAX_NAME_LENGTH = 16
        const val MAX_NOTE_LENGTH = 100
        const val FALLBACK_ITEM_NAME = "其他"
        const val FALLBACK_SORT_ORDER = 1_000
        const val NEAR_DUPLICATE_WINDOW_MS = 15_000L
    }
}
