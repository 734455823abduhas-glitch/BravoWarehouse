package com.bravo.warehouse.data.entity

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "documents",
    indices = [
        Index(value = ["documentNumber"], unique = true),
        Index(value = ["documentType"]),
        Index(value = ["status"]),
        Index(value = ["warehouseId"]),
        Index(value = ["destinationWarehouseId"]),
        Index(value = ["referenceDocumentId"]),
        Index(value = ["documentDate"])
    ],
    foreignKeys = [
        ForeignKey(
            entity = WarehouseEntity::class,
            parentColumns = ["id"],
            childColumns = ["warehouseId"],
            onDelete = ForeignKey.RESTRICT
        ),
        ForeignKey(
            entity = WarehouseEntity::class,
            parentColumns = ["id"],
            childColumns = ["destinationWarehouseId"],
            onDelete = ForeignKey.RESTRICT
        ),
        ForeignKey(
            entity = DocumentEntity::class,
            parentColumns = ["id"],
            childColumns = ["referenceDocumentId"],
            onDelete = ForeignKey.RESTRICT
        )
    ]
)
data class DocumentEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,
    val documentNumber: String,
    val documentType: String,
    val status: String,
    val warehouseId: Long,
    val destinationWarehouseId: Long? = null,
    val referenceDocumentId: Long? = null,
    val partyName: String = "",
    val department: String = "",
    val invoiceNumber: String = "",
    val notes: String = "",
    val documentDate: Long = System.currentTimeMillis(),
    val createdBy: String = "مدير النظام",
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis(),
    val approvedAt: Long? = null,
    val cancelledAt: Long? = null,
    val cancelReason: String = ""
)
