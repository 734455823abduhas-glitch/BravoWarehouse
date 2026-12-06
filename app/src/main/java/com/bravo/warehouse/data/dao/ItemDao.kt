package com.bravo.warehouse.data.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import com.bravo.warehouse.data.entity.ItemEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface ItemDao {

    @Query("SELECT * FROM items WHERE isActive = 1 ORDER BY name ASC")
    fun observeActiveItems(): Flow<List<ItemEntity>>

    @Query("SELECT * FROM items WHERE isActive = 1 ORDER BY name ASC")
    suspend fun getActiveItems(): List<ItemEntity>

    @Query("SELECT * FROM items ORDER BY isActive DESC, name ASC")
    fun observeAllItems(): Flow<List<ItemEntity>>

    @Query("SELECT * FROM items WHERE id = :itemId LIMIT 1")
    suspend fun getById(itemId: Long): ItemEntity?

    @Query("SELECT COUNT(*) FROM items WHERE LOWER(TRIM(code)) = LOWER(TRIM(:code)) AND id != :excludeId")
    suspend fun countByCodeExcluding(code: String, excludeId: Long = 0L): Int

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(item: ItemEntity): Long

    @Update
    suspend fun update(item: ItemEntity)

    @Query("UPDATE items SET isActive = :isActive, updatedAt = :updatedAt WHERE id = :itemId")
    suspend fun setActive(itemId: Long, isActive: Boolean, updatedAt: Long = System.currentTimeMillis()): Int

    @Query(
        """
        SELECT COUNT(*) FROM document_lines dl
        INNER JOIN documents d ON d.id = dl.documentId
        WHERE dl.itemId = :itemId AND d.status = 'DRAFT'
        """
    )
    suspend fun countDraftLinesForItem(itemId: Long): Int
}
