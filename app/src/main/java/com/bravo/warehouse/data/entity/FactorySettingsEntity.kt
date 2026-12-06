package com.bravo.warehouse.data.entity

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "factory_settings")
data class FactorySettingsEntity(
    @PrimaryKey
    val id: Long = 1L,
    val factoryName: String = "مصنع براڤو برو للصناعات البلاستيكية",
    val logoPath: String = "",
    val dateFormat: String = "dd/MM/yyyy",
    val timeFormat: String = "24",
    val currencySymbol: String = "ج.م",
    val stagnantDaysThreshold: Int = 30,
    val activeUserId: Long = 1L
)
