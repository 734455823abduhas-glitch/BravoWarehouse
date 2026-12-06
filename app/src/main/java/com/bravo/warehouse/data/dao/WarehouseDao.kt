package com.bravo.warehouse.data.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import com.bravo.warehouse.data.entity.WarehouseEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface WarehouseDao {

    @Query("SELECT * FROM warehouses WHERE isActive = 1 ORDER BY isDefault DESC, name ASC")
    fun observeActiveWarehouses(): Flow<List<WarehouseEntity>>

    @Query("SELECT * FROM warehouses ORDER BY isActive DESC, isDefault DESC, name ASC")
    fun observeAllWarehouses(): Flow<List<WarehouseEntity>>

    @Query("SELECT * FROM warehouses WHERE id = :warehouseId LIMIT 1")
    suspend fun getById(warehouseId: Long): WarehouseEntity?

    @Query("SELECT * FROM warehouses WHERE isDefault = 1 LIMIT 1")
    suspend fun getDefaultWarehouse(): WarehouseEntity?

    @Query("SELECT COUNT(*) FROM warehouses WHERE isActive = 1 AND id != :excludeId")
    suspend fun countOtherActive(excludeId: Long): Int

    @Query("SELECT COUNT(*) FROM warehouses WHERE LOWER(TRIM(code)) = LOWER(TRIM(:code)) AND id != :excludeId")
    suspend fun countByCodeExcluding(code: String, excludeId: Long = 0L): Int

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(warehouse: WarehouseEntity): Long

    @Update
    suspend fun update(warehouse: WarehouseEntity)

    @Query("UPDATE warehouses SET isDefault = 0")
    suspend fun clearDefaultFlag()

    @Query("UPDATE warehouses SET isDefault = 1, isActive = 1, updatedAt = :updatedAt WHERE id = :warehouseId")
    suspend fun setDefaultFlag(warehouseId: Long, updatedAt: Long = System.currentTimeMillis()): Int

    @Query("UPDATE warehouses SET isActive = :isActive, isDefault = CASE WHEN :isActive = 0 THEN 0 ELSE isDefault END, updatedAt = :updatedAt WHERE id = :warehouseId")
    suspend fun setActive(warehouseId: Long, isActive: Boolean, updatedAt: Long = System.currentTimeMillis()): Int

    @Query("SELECT COUNT(*) FROM stock_movements WHERE warehouseId = :warehouseId")
    suspend fun countMovements(warehouseId: Long): Int

    @Query("SELECT COUNT(*) FROM documents WHERE warehouseId = :warehouseId OR destinationWarehouseId = :warehouseId")
    suspend fun countDocuments(warehouseId: Long): Int

    @Query("DELETE FROM warehouses WHERE id = :warehouseId")
    suspend fun deleteById(warehouseId: Long): Int
}
