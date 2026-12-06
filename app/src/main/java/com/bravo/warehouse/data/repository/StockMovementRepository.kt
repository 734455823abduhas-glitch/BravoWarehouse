package com.bravo.warehouse.data.repository

import com.bravo.warehouse.data.AppDatabase
import com.bravo.warehouse.data.dao.ItemWarehouseBalanceTuple
import com.bravo.warehouse.data.entity.StockMovementEntity
import kotlinx.coroutines.flow.Flow

class StockMovementRepository(private val database: AppDatabase) {

    private val movementDao = database.stockMovementDao()

    fun observeAllMovements(): Flow<List<StockMovementEntity>> = movementDao.observeAllMovements()

    fun observeAllItemWarehouseBalances(): Flow<List<ItemWarehouseBalanceTuple>> =
        movementDao.observeAllItemWarehouseBalances()

    suspend fun getBalance(itemId: Long, warehouseId: Long): Double =
        movementDao.getBalance(itemId, warehouseId)

    suspend fun getItemIdsWithMovementsInWarehouse(warehouseId: Long): List<Long> =
        movementDao.getItemIdsWithMovementsInWarehouse(warehouseId)

    suspend fun getAllItemIdsWithAnyMovement(): List<Long> =
        movementDao.getAllItemIdsWithAnyMovement()

    suspend fun getMovementsForDocument(documentId: Long): List<StockMovementEntity> =
        movementDao.getByDocumentId(documentId)
}
