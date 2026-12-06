package com.bravo.warehouse.data.repository

import androidx.room.withTransaction
import com.bravo.warehouse.data.AppDatabase
import com.bravo.warehouse.data.entity.AuditLogEntity
import com.bravo.warehouse.data.entity.ItemEntity
import com.bravo.warehouse.data.model.AuditAction
import kotlinx.coroutines.flow.Flow
import kotlin.math.abs

class ItemRepository(private val database: AppDatabase) {

    private val itemDao = database.itemDao()
    private val movementDao = database.stockMovementDao()
    private val auditLogDao = database.auditLogDao()

    fun observeActiveItems(): Flow<List<ItemEntity>> = itemDao.observeActiveItems()

    suspend fun getActiveItems(): List<ItemEntity> = itemDao.getActiveItems()

    fun observeAllItems(): Flow<List<ItemEntity>> = itemDao.observeAllItems()

    suspend fun getById(id: Long): ItemEntity? = itemDao.getById(id)

    suspend fun saveItem(
        id: Long = 0L,
        code: String,
        name: String,
        category: String,
        unit: String,
        reorderLevel: Double,
        costPrice: Double?,
        description: String,
        performedBy: String
    ): Long {
        val cleanCode = code.trim()
        val cleanName = name.trim()
        val cleanCategory = category.trim()
        val cleanUnit = unit.trim()
        val cleanDesc = description.trim()

        require(cleanCode.isNotBlank()) { "يرجى إدخال كود الصنف" }
        require(cleanName.isNotBlank()) { "يرجى إدخال اسم الصنف" }
        require(cleanUnit.isNotBlank()) { "يرجى إدخال وحدة القياس" }
        require(reorderLevel.isFinite() && reorderLevel >= 0.0) { "حد إعادة الطلب يجب أن يكون صفراً أو أكبر" }
        require(costPrice == null || (costPrice.isFinite() && costPrice >= 0.0)) { "سعر التكلفة غير صالح" }

        return database.withTransaction {
            val duplicates = itemDao.countByCodeExcluding(cleanCode, id)
            require(duplicates == 0) { "كود الصنف «$cleanCode» مستخدم بالفعل" }

            val now = System.currentTimeMillis()
            if (id == 0L) {
                val newId = itemDao.insert(
                    ItemEntity(
                        code = cleanCode,
                        name = cleanName,
                        category = cleanCategory,
                        unit = cleanUnit,
                        reorderLevel = reorderLevel,
                        costPrice = costPrice,
                        description = cleanDesc,
                        isActive = true,
                        createdAt = now,
                        updatedAt = now
                    )
                )
                auditLogDao.insert(
                    AuditLogEntity(
                        action = AuditAction.CREATE_ITEM,
                        entityType = "ITEM",
                        entityId = newId,
                        performedBy = performedBy,
                        details = "إضافة صنف: $cleanCode - $cleanName",
                        timestamp = now
                    )
                )
                newId
            } else {
                val existing = itemDao.getById(id) ?: throw IllegalStateException("الصنف غير موجود")
                itemDao.update(
                    existing.copy(
                        code = cleanCode,
                        name = cleanName,
                        category = cleanCategory,
                        unit = cleanUnit,
                        reorderLevel = reorderLevel,
                        costPrice = costPrice,
                        description = cleanDesc,
                        updatedAt = now
                    )
                )
                auditLogDao.insert(
                    AuditLogEntity(
                        action = AuditAction.UPDATE_ITEM,
                        entityType = "ITEM",
                        entityId = id,
                        performedBy = performedBy,
                        details = "تعديل صنف: $cleanCode - $cleanName",
                        timestamp = now
                    )
                )
                id
            }
        }
    }

    suspend fun setItemActive(
        itemId: Long,
        active: Boolean,
        performedBy: String
    ) {
        database.withTransaction {
            val item = itemDao.getById(itemId) ?: throw IllegalStateException("الصنف غير موجود")
            if (!active) {
                val draftCount = itemDao.countDraftLinesForItem(itemId)
                check(draftCount == 0) { "لا يمكن تعطيل الصنف لوجود مسودات مستندات مرتبطة به" }

                val totalBalance = movementDao.getTotalBalanceForItem(itemId)
                check(abs(totalBalance) <= 0.000001) {
                    "لا يمكن تعطيل الصنف لوجود رصيد حالي (${totalBalance}) في المخازن"
                }
            }
            val now = System.currentTimeMillis()
            itemDao.setActive(itemId, active, now)
            auditLogDao.insert(
                AuditLogEntity(
                    action = AuditAction.TOGGLE_ITEM,
                    entityType = "ITEM",
                    entityId = itemId,
                    performedBy = performedBy,
                    details = if (active) "إعادة تفعيل الصنف: ${item.name}" else "تعطيل الصنف: ${item.name}",
                    timestamp = now
                )
            )
        }
    }
}
