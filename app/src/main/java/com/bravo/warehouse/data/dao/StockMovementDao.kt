package com.bravo.warehouse.data.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.bravo.warehouse.data.entity.StockMovementEntity
import kotlinx.coroutines.flow.Flow

data class ItemWarehouseBalanceTuple(
    val itemId: Long,
    val warehouseId: Long,
    val incomingQty: Double,
    val outgoingQty: Double,
    val balance: Double,
    val lastMovementDate: Long
)

@Dao
interface StockMovementDao {

    @Query("SELECT * FROM stock_movements ORDER BY movementDate DESC, id DESC")
    fun observeAllMovements(): Flow<List<StockMovementEntity>>

    @Query("SELECT * FROM stock_movements WHERE documentId = :documentId ORDER BY id ASC")
    suspend fun getByDocumentId(documentId: Long): List<StockMovementEntity>

    @Query(
        """
        SELECT COALESCE(SUM(
            CASE
                WHEN movementType IN ('IN', 'TRANSFER_IN', 'RETURN_IN', 'ADJUSTMENT_IN', 'REVERSAL_IN') THEN quantity
                WHEN movementType IN ('OUT', 'TRANSFER_OUT', 'RETURN_OUT', 'ADJUSTMENT_OUT', 'REVERSAL_OUT') THEN -quantity
                ELSE 0
            END
        ), 0.0)
        FROM stock_movements
        WHERE itemId = :itemId AND warehouseId = :warehouseId
        """
    )
    suspend fun getBalance(itemId: Long, warehouseId: Long): Double

    @Query(
        """
        SELECT COALESCE(SUM(
            CASE
                WHEN movementType IN ('IN', 'TRANSFER_IN', 'RETURN_IN', 'ADJUSTMENT_IN', 'REVERSAL_IN') THEN quantity
                WHEN movementType IN ('OUT', 'TRANSFER_OUT', 'RETURN_OUT', 'ADJUSTMENT_OUT', 'REVERSAL_OUT') THEN -quantity
                ELSE 0
            END
        ), 0.0)
        FROM stock_movements
        WHERE itemId = :itemId
        """
    )
    suspend fun getTotalBalanceForItem(itemId: Long): Double

    @Query(
        """
        SELECT COALESCE(SUM(
            CASE
                WHEN movementType IN ('IN', 'TRANSFER_IN', 'RETURN_IN', 'ADJUSTMENT_IN', 'REVERSAL_IN') THEN quantity
                WHEN movementType IN ('OUT', 'TRANSFER_OUT', 'RETURN_OUT', 'ADJUSTMENT_OUT', 'REVERSAL_OUT') THEN -quantity
                ELSE 0
            END
        ), 0.0)
        FROM stock_movements
        WHERE warehouseId = :warehouseId
        """
    )
    suspend fun getTotalBalanceForWarehouse(warehouseId: Long): Double

    @Query(
        """
        SELECT
            itemId AS itemId,
            warehouseId AS warehouseId,
            COALESCE(SUM(CASE WHEN movementType IN ('IN', 'TRANSFER_IN', 'RETURN_IN', 'ADJUSTMENT_IN', 'REVERSAL_IN') THEN quantity ELSE 0 END), 0.0) AS incomingQty,
            COALESCE(SUM(CASE WHEN movementType IN ('OUT', 'TRANSFER_OUT', 'RETURN_OUT', 'ADJUSTMENT_OUT', 'REVERSAL_OUT') THEN quantity ELSE 0 END), 0.0) AS outgoingQty,
            COALESCE(SUM(CASE WHEN movementType IN ('IN', 'TRANSFER_IN', 'RETURN_IN', 'ADJUSTMENT_IN', 'REVERSAL_IN') THEN quantity ELSE -quantity END), 0.0) AS balance,
            MAX(movementDate) AS lastMovementDate
        FROM stock_movements
        GROUP BY itemId, warehouseId
        """
    )
    fun observeAllItemWarehouseBalances(): Flow<List<ItemWarehouseBalanceTuple>>

    @Query("SELECT DISTINCT itemId FROM stock_movements WHERE warehouseId = :warehouseId")
    suspend fun getItemIdsWithMovementsInWarehouse(warehouseId: Long): List<Long>

    @Query("SELECT DISTINCT itemId FROM stock_movements")
    suspend fun getAllItemIdsWithAnyMovement(): List<Long>

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertAll(movements: List<StockMovementEntity>)
}
