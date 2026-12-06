package com.bravo.warehouse.data.repository

import androidx.room.withTransaction
import com.bravo.warehouse.data.AppDatabase
import com.bravo.warehouse.data.entity.AuditLogEntity
import com.bravo.warehouse.data.entity.WarehouseEntity
import com.bravo.warehouse.data.model.AuditAction
import kotlinx.coroutines.flow.Flow
import kotlin.math.abs

class WarehouseRepository(private val database: AppDatabase) {

    private val warehouseDao = database.warehouseDao()
    private val movementDao = database.stockMovementDao()
    private val auditLogDao = database.auditLogDao()

    fun observeActiveWarehouses(): Flow<List<WarehouseEntity>> = warehouseDao.observeActiveWarehouses()

    fun observeAllWarehouses(): Flow<List<WarehouseEntity>> = warehouseDao.observeAllWarehouses()

    suspend fun getById(id: Long): WarehouseEntity? = warehouseDao.getById(id)

    suspend fun saveWarehouse(
        id: Long = 0L,
        code: String,
        name: String,
        location: String,
        description: String,
        isDefault: Boolean,
        performedBy: String
    ): Long {
        val cleanCode = code.trim()
        val cleanName = name.trim()
        val cleanLocation = location.trim()
        val cleanDesc = description.trim()

        require(cleanCode.isNotBlank()) { "يرجى إدخال كود المخزن" }
        require(cleanName.isNotBlank()) { "يرجى إدخال اسم المخزن" }

        return database.withTransaction {
            val duplicates = warehouseDao.countByCodeExcluding(cleanCode, id)
            require(duplicates == 0) { "كود المخزن «$cleanCode» مستخدم بالفعل" }

            val now = System.currentTimeMillis()
            if (isDefault) {
                warehouseDao.clearDefaultFlag()
            }

            if (id == 0L) {
                val hasDefault = warehouseDao.getDefaultWarehouse() != null
                val finalDefault = isDefault || !hasDefault
                val newId = warehouseDao.insert(
                    WarehouseEntity(
                        code = cleanCode,
                        name = cleanName,
                        location = cleanLocation,
                        description = cleanDesc,
                        isDefault = finalDefault,
                        isActive = true,
                        createdAt = now,
                        updatedAt = now
                    )
                )
                auditLogDao.insert(
                    AuditLogEntity(
                        action = AuditAction.CREATE_WAREHOUSE,
                        entityType = "WAREHOUSE",
                        entityId = newId,
                        performedBy = performedBy,
                        details = "إضافة مخزن: $cleanCode - $cleanName",
                        timestamp = now
                    )
                )
                newId
            } else {
                val existing = warehouseDao.getById(id) ?: throw IllegalStateException("المخزن غير موجود")
                val finalDefault = if (existing.isActive) isDefault else false
                warehouseDao.update(
                    existing.copy(
                        code = cleanCode,
                        name = cleanName,
                        location = cleanLocation,
                        description = cleanDesc,
                        isDefault = finalDefault,
                        updatedAt = now
                    )
                )
                auditLogDao.insert(
                    AuditLogEntity(
                        action = AuditAction.UPDATE_WAREHOUSE,
                        entityType = "WAREHOUSE",
                        entityId = id,
                        performedBy = performedBy,
                        details = "تعديل مخزن: $cleanCode - $cleanName",
                        timestamp = now
                    )
                )
                id
            }
        }
    }

    suspend fun setDefaultWarehouse(warehouseId: Long, performedBy: String) {
        database.withTransaction {
            val warehouse = warehouseDao.getById(warehouseId)
                ?: throw IllegalStateException("المخزن غير موجود")
            check(warehouse.isActive) { "لا يمكن تعيين مخزن معطل كمخزن افتراضي" }

            val now = System.currentTimeMillis()
            warehouseDao.clearDefaultFlag()
            warehouseDao.setDefaultFlag(warehouseId, now)
            auditLogDao.insert(
                AuditLogEntity(
                    action = AuditAction.SET_DEFAULT_WAREHOUSE,
                    entityType = "WAREHOUSE",
                    entityId = warehouseId,
                    performedBy = performedBy,
                    details = "تعيين المخزن الافتراضي: ${warehouse.name}",
                    timestamp = now
                )
            )
        }
    }

    suspend fun setWarehouseActive(
        warehouseId: Long,
        active: Boolean,
        performedBy: String
    ) {
        database.withTransaction {
            val warehouse = warehouseDao.getById(warehouseId)
                ?: throw IllegalStateException("المخزن غير موجود")
            if (!active) {
                val totalBalance = movementDao.getTotalBalanceForWarehouse(warehouseId)
                check(abs(totalBalance) <= 0.000001) {
                    "لا يمكن تعطيل المخزن لوجود أرصدة مخزنية حالية ($totalBalance)"
                }
                if (warehouse.isDefault) {
                    val otherActiveExists = warehouseDao.countOtherActive(warehouseId) > 0
                    check(!otherActiveExists) {
                        "لا يمكن تعطيل المخزن الافتراضي قبل تعيين مخزن نشط آخر كافتراضي"
                    }
                    warehouseDao.clearDefaultFlag()
                }
            }
            val now = System.currentTimeMillis()
            warehouseDao.setActive(warehouseId, active, now)
            auditLogDao.insert(
                AuditLogEntity(
                    action = AuditAction.TOGGLE_WAREHOUSE,
                    entityType = "WAREHOUSE",
                    entityId = warehouseId,
                    performedBy = performedBy,
                    details = if (active) "إعادة تفعيل المخزن: ${warehouse.name}" else "تعطيل المخزن: ${warehouse.name}",
                    timestamp = now
                )
            )
        }
    }

    suspend fun deleteWarehouse(warehouseId: Long, performedBy: String) {
        database.withTransaction {
            val warehouse = warehouseDao.getById(warehouseId)
                ?: throw IllegalStateException("المخزن غير موجود")

            val movementCount = warehouseDao.countMovements(warehouseId)
            check(movementCount == 0) {
                "لا يمكن حذف المخزن لوجود حركات مخزنية مسجلة عليه ($movementCount حركة). يمكنك تعطيله إذا كان رصيده صفراً."
            }

            val documentCount = warehouseDao.countDocuments(warehouseId)
            check(documentCount == 0) {
                "لا يمكن حذف المخزن لوجود مستندات مرتبطة به ($documentCount مستند)."
            }

            warehouseDao.deleteById(warehouseId)
            auditLogDao.insert(
                AuditLogEntity(
                    action = AuditAction.DELETE_WAREHOUSE,
                    entityType = "WAREHOUSE",
                    entityId = warehouseId,
                    performedBy = performedBy,
                    details = "حذف المخزن: ${warehouse.code} - ${warehouse.name}",
                    timestamp = System.currentTimeMillis()
                )
            )
        }
    }
}
