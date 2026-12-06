package com.bravo.warehouse.data.entity

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "document_lines",
    indices = [
        Index(value = ["documentId"]),
        Index(value = ["itemId"])
    ],
    foreignKeys = [
        ForeignKey(
            entity = DocumentEntity::class,
            parentColumns = ["id"],
            childColumns = ["documentId"],
            onDelete = ForeignKey.CASCADE
        ),
        ForeignKey(
            entity = ItemEntity::class,
            parentColumns = ["id"],
            childColumns = ["itemId"],
            onDelete = ForeignKey.RESTRICT
        )
    ]
)
data class DocumentLineEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,
    val documentId: Long,
    val itemId: Long,
    val quantity: Double,
    val unitPrice: Double? = null,
    val lineTotal: Double? = null,
    val systemQuantity: Double? = null,
    val actualQuantity: Double? = null,
    val notes: String = ""
)
