package com.ledgerlite.app.data.model

import androidx.room.ColumnInfo
import androidx.room.Embedded
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import com.ledgerlite.app.domain.parser.ParseConfidence
import com.ledgerlite.app.domain.parser.ParseRule

enum class PendingStatus { PENDING, RESOLVED, DISMISSED }

@Entity(tableName = "categories")
data class Category(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val sortOrder: Int,
    val isArchived: Boolean = false,
    val createdAt: Long = System.currentTimeMillis(),
)

@Entity(
    tableName = "items",
    foreignKeys = [
        ForeignKey(
            entity = Category::class,
            parentColumns = ["id"],
            childColumns = ["categoryId"],
            onDelete = ForeignKey.NO_ACTION,
        ),
    ],
    indices = [Index("categoryId")],
)
data class Item(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val categoryId: Long,
    val name: String,
    val sortOrder: Int,
    val isArchived: Boolean = false,
    val isFallback: Boolean = false,
    val createdAt: Long = System.currentTimeMillis(),
)

@Entity(
    tableName = "pending_entries",
    indices = [
        // Dedupe is enforced in LedgerRepository for PENDING rows only: a genuinely
        // new notification with the same key/text may arrive after the user resolved
        // the earlier one, so the same stable key must be allowed for history rows.
        Index("dedupeKey"),
        Index("status"),
        Index("receivedAt"),
    ],
)
data class PendingEntry(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val rawNotificationText: String,
    val parsedAmountCents: Long?,
    val sourcePackage: String,
    val receivedAt: Long,
    val status: PendingStatus = PendingStatus.PENDING,
    val parseConfidence: ParseConfidence = ParseConfidence.LOW,
    val parseRule: String = ParseRule.NONE.name,
    val dedupeKey: String,
    val resolvedAt: Long? = null,
)

@Entity(
    tableName = "transactions",
    foreignKeys = [
        ForeignKey(
            entity = Category::class,
            parentColumns = ["id"],
            childColumns = ["categoryId"],
            onDelete = ForeignKey.NO_ACTION,
        ),
        ForeignKey(
            entity = Item::class,
            parentColumns = ["id"],
            childColumns = ["itemId"],
            onDelete = ForeignKey.NO_ACTION,
        ),
        ForeignKey(
            entity = PendingEntry::class,
            parentColumns = ["id"],
            childColumns = ["pendingEntryId"],
            onDelete = ForeignKey.NO_ACTION,
        ),
    ],
    indices = [
        Index("categoryId"),
        Index("itemId"),
        Index("occurredAt"),
        Index(value = ["pendingEntryId"], unique = true),
    ],
)
data class TransactionEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val amountCents: Long,
    val categoryId: Long,
    val itemId: Long,
    val note: String,
    val occurredAt: Long,
    val createdAt: Long,
    val pendingEntryId: Long? = null,
    /**
     * An archived row leaves 最近流水 and every statistic but is never deleted; the
     * user restores it from 统计 → 已归档的流水记录. Added in schema v2; every row
     * created before then is active, which is also the column's migration default.
     */
    val isArchived: Boolean = false,
)

data class TransactionWithDetails(
    @Embedded val transaction: TransactionEntity,
    val categoryName: String,
    val itemName: String,
)
