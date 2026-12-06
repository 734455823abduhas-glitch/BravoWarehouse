package com.bravo.warehouse.data.entity

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "stock_movements",
    indices = [
        Index(value = ["documentId"]),
        Index(value = ["documentNumber"]),
        Index(value = ["itemId"]),
        Index(value = ["warehouseId"]),
        Index(value = ["movementType"]),
        Index(value = ["movementDate"])
    ],
    foreignKeys = [
        ForeignKey(
            entity = DocumentEntity::class,
            parentColumns = ["id"],
            childColumns = ["documentId"],
            onDelete = ForeignKey.RESTRICT
        ),
        ForeignKey(
            entity = ItemEntity::class,
            parentColumns = ["id"],
            childColumns = ["itemId"],
            onDelete = ForeignKey.RESTRICT
        ),
        ForeignKey(
            entity = WarehouseEntity::class,
            parentColumns = ["id"],
            childColumns = ["warehouseId"],
            onDelete = ForeignKey.RESTRICT
        )
    ]
)
data class StockMovementEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,
    val documentId: Long,
    val documentNumber: String,
    val movementType: String,
    val itemId: Long,
    val warehouseId: Long,
    val quantity: Double,
    val unitCost: Double? = null,
    val totalCost: Double? = null,
    val movementDate: Long = System.currentTimeMillis(),
    val createdBy: String = "مدير النظام",
    val notes: String = ""
)
