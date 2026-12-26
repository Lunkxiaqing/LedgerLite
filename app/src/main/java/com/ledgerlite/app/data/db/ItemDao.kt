package com.ledgerlite.app.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Update
import com.ledgerlite.app.data.model.Item
import kotlinx.coroutines.flow.Flow

@Dao
interface ItemDao {
    @Query("SELECT * FROM items ORDER BY categoryId ASC, isArchived ASC, sortOrder ASC, id ASC")
    fun observeAll(): Flow<List<Item>>

    @Query("SELECT * FROM items WHERE categoryId = :categoryId ORDER BY sortOrder ASC, id ASC")
    fun observeByCategory(categoryId: Long): Flow<List<Item>>

    @Query("SELECT * FROM items WHERE isArchived = 0 ORDER BY categoryId ASC, sortOrder ASC, id ASC")
    fun observeActive(): Flow<List<Item>>

    @Query("SELECT * FROM items WHERE categoryId = :categoryId AND isArchived = 0 ORDER BY sortOrder ASC, id ASC")
    suspend fun getActiveByCategory(categoryId: Long): List<Item>

    @Query("SELECT * FROM items WHERE id = :id LIMIT 1")
    suspend fun getById(id: Long): Item?

    @Query("SELECT * FROM items WHERE id = :id AND isArchived = 0 LIMIT 1")
    suspend fun getActiveById(id: Long): Item?

    @Query("SELECT COALESCE(MAX(sortOrder), -1) FROM items WHERE categoryId = :categoryId")
    suspend fun maxSortOrder(categoryId: Long): Int

    @Query(
        """
        SELECT COALESCE(MAX(sortOrder), -1) FROM items
        WHERE categoryId = :categoryId AND isFallback = 0
        """,
    )
    suspend fun maxRegularSortOrder(categoryId: Long): Int

    @Query(
        """
        SELECT COUNT(*) FROM items
        WHERE categoryId = :categoryId AND isArchived = 0
          AND id != :excludingId AND name = :name
        """,
    )
    suspend fun countActiveWithName(
        categoryId: Long,
        name: String,
        excludingId: Long = -1L,
    ): Int

    @Query("SELECT * FROM items WHERE categoryId = :categoryId AND isFallback = 1 LIMIT 1")
    suspend fun getFallback(categoryId: Long): Item?

    @Insert
    suspend fun insert(item: Item): Long

    @Update
    suspend fun update(item: Item)

    @Query("UPDATE items SET isArchived = :archived WHERE id = :id")
    suspend fun setArchived(id: Long, archived: Boolean): Int

    /** Only called right before the owning category is deleted for good. */
    @Query("DELETE FROM items WHERE categoryId = :categoryId")
    suspend fun deleteByCategory(categoryId: Long): Int
}
