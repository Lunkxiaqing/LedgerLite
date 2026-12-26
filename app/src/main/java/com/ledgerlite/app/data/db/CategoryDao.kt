package com.ledgerlite.app.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Update
import com.ledgerlite.app.data.model.Category
import kotlinx.coroutines.flow.Flow

@Dao
interface CategoryDao {
    @Query("SELECT * FROM categories WHERE isArchived = 0 ORDER BY sortOrder ASC, id ASC")
    fun observeActive(): Flow<List<Category>>

    @Query("SELECT * FROM categories ORDER BY isArchived ASC, sortOrder ASC, id ASC")
    fun observeAll(): Flow<List<Category>>

    @Query("SELECT * FROM categories WHERE id = :id LIMIT 1")
    suspend fun getById(id: Long): Category?

    @Query("SELECT * FROM categories WHERE isArchived = 0")
    suspend fun getActive(): List<Category>

    @Query("SELECT COALESCE(MAX(sortOrder), -1) FROM categories")
    suspend fun maxSortOrder(): Int

    @Query(
        """
        SELECT COUNT(*) FROM categories
        WHERE isArchived = 0 AND id != :excludingId AND name = :name
        """,
    )
    suspend fun countActiveWithName(name: String, excludingId: Long = -1L): Int

    /** Archived categories carrying [name], newest first. */
    @Query("SELECT * FROM categories WHERE isArchived = 1 AND name = :name ORDER BY id DESC")
    suspend fun getArchivedWithName(name: String): List<Category>

    /**
     * Physical delete, reserved for an archived category that has been superseded by a
     * same-named active one. The repository moves its transactions away and deletes
     * its items first; nothing calls this for a category that is still in use.
     */
    @Query("DELETE FROM categories WHERE id = :id AND isArchived = 1")
    suspend fun deleteArchivedById(id: Long): Int

    @Insert
    suspend fun insert(category: Category): Long

    @Update
    suspend fun update(category: Category)

    @Query("UPDATE categories SET isArchived = :archived WHERE id = :id")
    suspend fun setArchived(id: Long, archived: Boolean): Int
}
