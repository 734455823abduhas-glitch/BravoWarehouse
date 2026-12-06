package com.bravo.warehouse.data.entity

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "audit_logs",
    indices = [
        Index(value = ["timestamp"]),
        Index(value = ["action"])
    ]
)
data class AuditLogEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,
    val action: String,
    val entityType: String,
    val entityId: Long? = null,
    val documentNumber: String? = null,
    val performedBy: String,
    val details: String,
    val timestamp: Long = System.currentTimeMillis()
)
