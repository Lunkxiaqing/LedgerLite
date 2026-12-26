package com.ledgerlite.app.data

import androidx.room.testing.MigrationTestHelper
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.ledgerlite.app.data.db.AppDatabase
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Opens a real database at an old schema version (from the exported JSON in
 * app/schemas), fills it with rows, runs the released migrations and validates the
 * result against the current schema. This is the upgrade path every overwrite
 * install takes, so it must prove that no existing row is lost or rewritten.
 */
@RunWith(AndroidJUnit4::class)
class MigrationTest {
    @get:Rule
    val helper = MigrationTestHelper(
        InstrumentationRegistry.getInstrumentation(),
        AppDatabase::class.java,
    )

    @After
    fun tearDown() {
        InstrumentationRegistry.getInstrumentation().targetContext.deleteDatabase(TEST_DB)
    }

    @Test
    fun migrateFromV1KeepsEveryLedgerRowActiveAndUntouched() {
        helper.createDatabase(TEST_DB, 1).apply {
            execSQL("INSERT INTO categories (name, sortOrder, isArchived, createdAt) VALUES ('饮食', 0, 0, 1)")
            execSQL("INSERT INTO categories (name, sortOrder, isArchived, createdAt) VALUES ('旧分区', 1, 1, 2)")
            execSQL(
                "INSERT INTO items (categoryId, name, sortOrder, isArchived, isFallback, createdAt) " +
                    "VALUES (1, '其他', 1000, 0, 1, 3), (1, '午饭', 0, 0, 0, 4), (2, '旧条目', 1, 1, 0, 5)",
            )
            execSQL(
                "INSERT INTO transactions (amountCents, categoryId, itemId, note, occurredAt, createdAt, pendingEntryId) " +
                    "VALUES (1250, 1, 2, '午饭', 1000, 1000, NULL), " +
                    "(-200, 1, 1, '退款', 2000, 2000, NULL), " +
                    "(900, 2, 3, '', 3000, 3000, NULL)",
            )
            execSQL(
                "INSERT INTO pending_entries (rawNotificationText, parsedAmountCents, sourcePackage, receivedAt, status, " +
                    "parseConfidence, parseRule, dedupeKey, resolvedAt) " +
                    "VALUES ('已支付¥1.00', 100, 'com.tencent.mm', 500, 'PENDING', 'HIGH', 'CURRENCY_PREFIX', 'k1', NULL)",
            )
            close()
        }

        // The whole released chain, validated against the v2 schema by Room itself.
        val db = helper.runMigrationsAndValidate(TEST_DB, 2, true, *AppDatabase.ALL_MIGRATIONS)

        db.query("SELECT id, amountCents, note, occurredAt, isArchived FROM transactions ORDER BY id").use { cursor ->
            assertTrue(cursor.moveToFirst())
            assertEquals(1250L, cursor.getLong(1))
            assertEquals("午饭", cursor.getString(2))
            assertEquals(1000L, cursor.getLong(3))
            assertEquals(0, cursor.getInt(4))
            assertTrue(cursor.moveToNext())
            assertEquals(-200L, cursor.getLong(1))
            assertEquals(0, cursor.getInt(4))
            assertTrue(cursor.moveToNext())
            assertEquals(900L, cursor.getLong(1))
            assertEquals(0, cursor.getInt(4))
            assertFalse(cursor.moveToNext())
        }
        db.query("SELECT COUNT(*) FROM categories").use { cursor ->
            cursor.moveToFirst()
            assertEquals(2, cursor.getInt(0))
        }
        db.query("SELECT COUNT(*) FROM items").use { cursor ->
            cursor.moveToFirst()
            assertEquals(3, cursor.getInt(0))
        }
        db.query("SELECT status, dedupeKey FROM pending_entries").use { cursor ->
            assertTrue(cursor.moveToFirst())
            assertEquals("PENDING", cursor.getString(0))
            assertEquals("k1", cursor.getString(1))
        }
        db.query("PRAGMA table_info(transactions)").use { cursor ->
            var notNull = -1
            while (cursor.moveToNext()) {
                if (cursor.getString(cursor.getColumnIndexOrThrow("name")) == "isArchived") {
                    notNull = cursor.getInt(cursor.getColumnIndexOrThrow("notnull"))
                }
            }
            // The new column is NOT NULL, so rows inserted by an older build are all active.
            assertEquals(1, notNull)
        }
    }

    private companion object {
        const val TEST_DB = "migration-test.db"
    }
}
