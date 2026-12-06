package com.bravo.warehouse.data

import androidx.room.Database
import androidx.room.RoomDatabase
import com.bravo.warehouse.data.dao.AuditLogDao
import com.bravo.warehouse.data.dao.DocumentDao
import com.bravo.warehouse.data.dao.ItemDao
import com.bravo.warehouse.data.dao.SettingsDao
import com.bravo.warehouse.data.dao.StockMovementDao
import com.bravo.warehouse.data.dao.UserDao
import com.bravo.warehouse.data.dao.WarehouseDao
import com.bravo.warehouse.data.entity.AuditLogEntity
import com.bravo.warehouse.data.entity.DocumentEntity
import com.bravo.warehouse.data.entity.DocumentLineEntity
import com.bravo.warehouse.data.entity.FactorySettingsEntity
import com.bravo.warehouse.data.entity.ItemEntity
import com.bravo.warehouse.data.entity.StockMovementEntity
import com.bravo.warehouse.data.entity.UserEntity
import com.bravo.warehouse.data.entity.WarehouseEntity

@Database(
    entities = [
        ItemEntity::class,
        WarehouseEntity::class,
        DocumentEntity::class,
        DocumentLineEntity::class,
        StockMovementEntity::class,
        UserEntity::class,
        AuditLogEntity::class,
        FactorySettingsEntity::class
    ],
    version = 2,
    exportSchema = false
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun itemDao(): ItemDao
    abstract fun warehouseDao(): WarehouseDao
    abstract fun documentDao(): DocumentDao
    abstract fun stockMovementDao(): StockMovementDao
    abstract fun userDao(): UserDao
    abstract fun auditLogDao(): AuditLogDao
    abstract fun settingsDao(): SettingsDao

    companion object {
        const val DATABASE_NAME = "bravo_warehouse_v2.db"
        const val DATABASE_VERSION = 2
    }
}
