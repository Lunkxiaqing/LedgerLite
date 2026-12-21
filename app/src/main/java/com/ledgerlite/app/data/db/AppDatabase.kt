package com.ledgerlite.app.data.db

import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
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
    version = 1,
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
        const val SCHEMA_VERSION = 1
    }
}
