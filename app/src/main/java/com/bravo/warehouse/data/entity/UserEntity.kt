package com.bravo.warehouse.data.entity

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "users",
    indices = [
        Index(value = ["username"], unique = true)
    ]
)
data class UserEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,
    val username: String,
    val fullName: String,
    val role: String,
    val pinCode: String = "",
    val canManageMasterData: Boolean = false,
    val canApproveDocuments: Boolean = false,
    val canCancelDocuments: Boolean = false,
    val canExportReports: Boolean = true,
    val canManageBackupAndSettings: Boolean = false,
    val isActive: Boolean = true,
    val createdAt: Long = System.currentTimeMillis()
)
