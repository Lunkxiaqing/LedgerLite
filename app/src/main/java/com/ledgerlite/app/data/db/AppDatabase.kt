package com.ledgerlite.app.data.db

import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.ledgerlite.app.data.model.Category
import com.ledgerlite.app.data.model.Item
import com.ledgerlite.app.data.model.PendingEntry
import com.ledgerlite.app.data.model.TransactionEntity

@Database(
    entities = [
        Category::class,
        Item::class,
        PendingEntry::class,
        TransactionEntity::class,
    ],
    version = 2,
    exportSchema = true,
)
@TypeConverters(Converters::class)
abstract class AppDatabase : RoomDatabase() {
    abstract fun categoryDao(): CategoryDao
    abstract fun itemDao(): ItemDao
    abstract fun transactionDao(): TransactionDao
    abstract fun pendingEntryDao(): PendingEntryDao
    abstract fun statsDao(): StatsDao

    companion object {
        const val NAME = "ledgerlite.db"
        const val SCHEMA_VERSION = 2

        /**
         * v1 → v2: `transactions` gains `isArchived`. Purely additive — one column with
         * a default, no row rewritten, no index rebuilt — so an overwrite install from
         * 1.0.x / 1.1.0 keeps the whole ledger as it was.
         */
        val MIGRATION_1_2: Migration = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE transactions ADD COLUMN isArchived INTEGER NOT NULL DEFAULT 0")
            }
        }

        /** Every released migration, in order. Register new ones here, never destructive. */
        val ALL_MIGRATIONS: Array<Migration> = arrayOf(MIGRATION_1_2)
    }
}
