package com.bravo.warehouse.ui.viewmodel

import android.content.Context
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.bravo.warehouse.AppContainer
import com.bravo.warehouse.data.BackupManager
import com.bravo.warehouse.data.dao.DocumentWithLines
import com.bravo.warehouse.data.dao.ItemWarehouseBalanceTuple
import com.bravo.warehouse.data.entity.AuditLogEntity
import com.bravo.warehouse.data.entity.DocumentEntity
import com.bravo.warehouse.data.entity.FactorySettingsEntity
import com.bravo.warehouse.data.entity.ItemEntity
import com.bravo.warehouse.data.entity.StockMovementEntity
import com.bravo.warehouse.data.entity.UserEntity
import com.bravo.warehouse.data.entity.WarehouseEntity
import com.bravo.warehouse.data.model.MovementType
import com.bravo.warehouse.data.model.UserRole
import com.bravo.warehouse.data.repository.DraftLineInput
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn

data class LowStockAlert(
    val item: ItemEntity,
    val totalBalance: Double
)

data class DashboardStats(
    val activeItemsCount: Int = 0,
    val activeWarehousesCount: Int = 0,
    val totalStockQuantity: Double = 0.0,
    val totalStockValue: Double = 0.0,
    val valuedItemsCount: Int = 0,
    val lowStockAlerts: List<LowStockAlert> = emptyList(),
    val totalSupplyQty: Double = 0.0,
    val totalDispatchQty: Double = 0.0,
    val totalTransferQty: Double = 0.0,
    val recentMovements: List<StockMovementEntity> = emptyList()
)

class BravoWarehouseViewModel(
    private val container: AppContainer
) : ViewModel() {

    val isDarkMode: StateFlow<Boolean> = container.isDarkMode

    fun setDarkMode(enabled: Boolean) {
        container.setDarkMode(enabled)
    }

    val items: StateFlow<List<ItemEntity>> =
        container.itemRepository.observeAllItems()
            .stateIn(
                viewModelScope,
                SharingStarted.WhileSubscribed(5000),
                emptyList()
            )

    val activeItems: StateFlow<List<ItemEntity>> =
        container.itemRepository.observeActiveItems()
            .stateIn(
                viewModelScope,
                SharingStarted.WhileSubscribed(5000),
                emptyList()
            )

    val warehouses: StateFlow<List<WarehouseEntity>> =
        container.warehouseRepository.observeAllWarehouses()
            .stateIn(
                viewModelScope,
                SharingStarted.WhileSubscribed(5000),
                emptyList()
            )

    val activeWarehouses: StateFlow<List<WarehouseEntity>> =
        container.warehouseRepository.observeActiveWarehouses()
            .stateIn(
                viewModelScope,
                SharingStarted.WhileSubscribed(5000),
                emptyList()
            )

    val documents: StateFlow<List<DocumentWithLines>> =
        container.documentRepository.observeAllDocumentsWithLines()
            .stateIn(
                viewModelScope,
                SharingStarted.WhileSubscribed(5000),
                emptyList()
            )

    val movements: StateFlow<List<StockMovementEntity>> =
        container.stockMovementRepository.observeAllMovements()
            .stateIn(
                viewModelScope,
                SharingStarted.WhileSubscribed(5000),
                emptyList()
            )

    val balances: StateFlow<List<ItemWarehouseBalanceTuple>> =
        container.stockMovementRepository.observeAllItemWarehouseBalances()
            .stateIn(
                viewModelScope,
                SharingStarted.WhileSubscribed(5000),
                emptyList()
            )

    val users: StateFlow<List<UserEntity>> =
        container.settingsRepository.observeAllUsers()
            .stateIn(
                viewModelScope,
                SharingStarted.WhileSubscribed(5000),
                emptyList()
            )

    val settings: StateFlow<FactorySettingsEntity> =
        container.settingsRepository.observeSettings()
            .stateIn(
                viewModelScope,
                SharingStarted.WhileSubscribed(5000),
                FactorySettingsEntity()
            )

    val auditLogs: StateFlow<List<AuditLogEntity>> =
        container.settingsRepository.observeRecentAuditLogs()
            .stateIn(
                viewModelScope,
                SharingStarted.WhileSubscribed(5000),
                emptyList()
            )

    private val lockedUser = UserEntity(
        id = -1L,
        username = "",
        fullName = "جارٍ تحميل المستخدم",
        role = UserRole.ADMIN,
        canManageMasterData = false,
        canApproveDocuments = false,
        canCancelDocuments = false,
        canExportReports = false,
        canManageBackupAndSettings = false
    )

    val activeUser: StateFlow<UserEntity> =
        combine(users, settings) { userList, s ->
            userList.firstOrNull {
                it.id == s.activeUserId && it.isActive
            } ?: lockedUser
        }.stateIn(
            viewModelScope,
            SharingStarted.WhileSubscribed(5000),
            lockedUser
        )

    val dashboardStats: StateFlow<DashboardStats> =
        combine(
            items,
            warehouses,
            balances,
            movements
        ) { itemList, warehouseList, balanceList, movementList ->

            val activeItemsOnly = itemList.filter { it.isActive }
            val activeWarehousesOnly = warehouseList.filter { it.isActive }

            val balanceByItem = balanceList.groupBy { it.itemId }
                .mapValues { (_, list) -> list.sumOf { it.balance } }

            val totalQty = balanceList.sumOf { it.balance }

            var totalValue = 0.0
            var valuedCount = 0

            for (item in itemList) {
                val qty = balanceByItem[item.id] ?: 0.0
                val cost = item.costPrice

                if (cost != null && cost > 0.0 && qty > 0.0) {
                    totalValue += qty * cost
                    valuedCount++
                }
            }

            val alerts = activeItemsOnly
                .filter { it.reorderLevel > 0.0 }
                .mapNotNull { item ->
                    val bal = balanceByItem[item.id] ?: 0.0
                    if (bal <= item.reorderLevel) {
                        LowStockAlert(item, bal)
                    } else {
                        null
                    }
                }
                .sortedBy { it.totalBalance - it.item.reorderLevel }

            val supplyQty = movementList
                .filter { it.movementType == MovementType.IN }
                .sumOf { it.quantity }

            val dispatchQty = movementList
                .filter { it.movementType == MovementType.OUT }
                .sumOf { it.quantity }

            val transferQty = movementList
                .filter { it.movementType == MovementType.TRANSFER_OUT }
                .sumOf { it.quantity }

            DashboardStats(
                activeItemsCount = activeItemsOnly.size,
                activeWarehousesCount = activeWarehousesOnly.size,
                totalStockQuantity = totalQty,
                totalStockValue = totalValue,
                valuedItemsCount = valuedCount,
                lowStockAlerts = alerts,
                totalSupplyQty = supplyQty,
                totalDispatchQty = dispatchQty,
                totalTransferQty = transferQty,
                recentMovements = movementList.take(8)
            )
        }.stateIn(
            viewModelScope,
            SharingStarted.WhileSubscribed(5000),
            DashboardStats()
        )

    private fun actor(): String =
        activeUser.value.fullName

    // --- Items ---

    suspend fun saveItem(
        id: Long = 0L,
        code: String,
        name: String,
        category: String,
        unit: String,
        reorderLevel: Double,
        costPrice: Double?,
        description: String
    ): Long {
        check(activeUser.value.canManageMasterData) {
            "ليس لديك صلاحية إدارة الأصناف"
        }

        return container.itemRepository.saveItem(
            id = id,
            code = code,
            name = name,
            category = category,
            unit = unit,
            reorderLevel = reorderLevel,
            costPrice = costPrice,
            description = description,
            performedBy = actor()
        )
    }

    suspend fun toggleItemActive(
        itemId: Long,
        active: Boolean
    ) {
        check(activeUser.value.canManageMasterData) {
            "ليس لديك صلاحية إدارة الأصناف"
        }

        container.itemRepository.setItemActive(
            itemId,
            active,
            actor()
        )
    }

    // --- Warehouses ---

    suspend fun saveWarehouse(
        id: Long = 0L,
        code: String,
        name: String,
        location: String,
        description: String,
        isDefault: Boolean
    ): Long {
        check(activeUser.value.canManageMasterData) {
            "ليس لديك صلاحية إدارة المخازن"
        }

        return container.warehouseRepository.saveWarehouse(
            id = id,
            code = code,
            name = name,
            location = location,
            description = description,
            isDefault = isDefault,
            performedBy = actor()
        )
    }

    suspend fun setDefaultWarehouse(warehouseId: Long) {
        check(activeUser.value.canManageMasterData) {
            "ليس لديك صلاحية إدارة المخازن"
        }

        container.warehouseRepository.setDefaultWarehouse(
            warehouseId,
            actor()
        )
    }

    suspend fun toggleWarehouseActive(
        warehouseId: Long,
        active: Boolean
    ) {
        check(activeUser.value.canManageMasterData) {
            "ليس لديك صلاحية إدارة المخازن"
        }

        container.warehouseRepository.setWarehouseActive(
            warehouseId,
            active,
            actor()
        )
    }

    suspend fun deleteWarehouse(warehouseId: Long) {
        check(activeUser.value.canManageMasterData) {
            "ليس لديك صلاحية إدارة المخازن"
        }

        container.warehouseRepository.deleteWarehouse(
            warehouseId,
            actor()
        )
    }

    // --- Documents & Operations ---

    suspend fun generateDocumentNumber(type: String): String =
        container.documentRepository.generateDocumentNumber(type)

    suspend fun getDocumentWithLines(
        documentId: Long
    ): DocumentWithLines? =
        container.documentRepository.getDocumentWithLines(documentId)

    suspend fun getItemById(itemId: Long): ItemEntity? =
        container.itemRepository.getById(itemId)

    suspend fun getWarehouseById(
        warehouseId: Long
    ): WarehouseEntity? =
        container.warehouseRepository.getById(warehouseId)

    suspend fun getBalance(
        itemId: Long,
        warehouseId: Long
    ): Double =
        container.stockMovementRepository.getBalance(
            itemId,
            warehouseId
        )

    suspend fun getStocktakingItemsForWarehouse(
        warehouseId: Long
    ): List<Pair<ItemEntity, Double>> {

        val active = container.itemRepository.getActiveItems()

        val itemIdsInWarehouse = container.stockMovementRepository
            .getItemIdsWithMovementsInWarehouse(warehouseId)
            .toSet()

        return active
            .filter { it.id in itemIdsInWarehouse }
            .map { item ->
                item to container.stockMovementRepository.getBalance(
                    item.id,
                    warehouseId
                )
            }
    }

    suspend fun getManualStocktakingCandidatesForWarehouse(
        warehouseId: Long
    ): List<ItemEntity> {

        val active = container.itemRepository.getActiveItems()

        val itemIdsInWarehouse = container.stockMovementRepository
            .getItemIdsWithMovementsInWarehouse(warehouseId)
            .toSet()

        val allMovedItemIds = container.stockMovementRepository
            .getAllItemIdsWithAnyMovement()
            .toSet()

        return active.filter { item ->
            item.id in itemIdsInWarehouse ||
                item.id !in allMovedItemIds
        }
    }

    suspend fun getMovementsForDocument(
        documentId: Long
    ): List<StockMovementEntity> =
        container.stockMovementRepository.getMovementsForDocument(documentId)

    suspend fun getReturnableRemainingMap(
        referenceDocumentId: Long
    ): Map<Long, Double> =
        container.documentRepository.getReturnableRemainingMap(referenceDocumentId)

    fun observeApprovedDocumentsByType(type: String) =
        container.documentRepository.observeApprovedByType(type)

    suspend fun saveDraft(
        documentId: Long = 0L,
        documentNumber: String,
        documentType: String,
        warehouseId: Long,
        destinationWarehouseId: Long? = null,
        referenceDocumentId: Long? = null,
        partyName: String = "",
        department: String = "",
        invoiceNumber: String = "",
        notes: String = "",
        documentDate: Long = System.currentTimeMillis(),
        lines: List<DraftLineInput>
    ): Long =
        container.documentRepository.saveDraft(
            documentId = documentId,
            documentNumber = documentNumber,
            documentType = documentType,
            warehouseId = warehouseId,
            destinationWarehouseId = destinationWarehouseId,
            referenceDocumentId = referenceDocumentId,
            partyName = partyName,
            department = department,
            invoiceNumber = invoiceNumber,
            notes = notes,
            documentDate = documentDate,
            lines = lines,
            performedBy = actor()
        )

    suspend fun saveAndApprove(
        documentId: Long = 0L,
        documentNumber: String,
        documentType: String,
        warehouseId: Long,
        destinationWarehouseId: Long? = null,
        referenceDocumentId: Long? = null,
        partyName: String = "",
        department: String = "",
        invoiceNumber: String = "",
        notes: String = "",
        documentDate: Long = System.currentTimeMillis(),
        lines: List<DraftLineInput>
    ): Long {

        check(activeUser.value.canApproveDocuments) {
            "ليس لديك صلاحية اعتماد المستندات"
        }

        val savedId = saveDraft(
            documentId = documentId,
            documentNumber = documentNumber,
            documentType = documentType,
            warehouseId = warehouseId,
            destinationWarehouseId = destinationWarehouseId,
            referenceDocumentId = referenceDocumentId,
            partyName = partyName,
            department = department,
            invoiceNumber = invoiceNumber,
            notes = notes,
            documentDate = documentDate,
            lines = lines
        )

        container.documentRepository.approveDocument(
            savedId,
            actor()
        )

        return savedId
    }

    suspend fun approveExistingDraft(documentId: Long) {
        check(activeUser.value.canApproveDocuments) {
            "ليس لديك صلاحية اعتماد المستندات"
        }

        container.documentRepository.approveDocument(
            documentId,
            actor()
        )
    }

    suspend fun deleteDraft(documentId: Long) {
        check(activeUser.value.canApproveDocuments) {
            "ليس لديك صلاحية حذف المسودات"
        }

        container.documentRepository.deleteDraft(
            documentId,
            actor()
        )
    }

    suspend fun cancelApprovedDocument(
        documentId: Long,
        reason: String
    ) {
        check(activeUser.value.canCancelDocuments) {
            "ليس لديك صلاحية إلغاء المستندات المعتمدة"
        }

        container.documentRepository.cancelApprovedDocument(
            documentId,
            reason,
            actor()
        )
    }

    // --- Settings, Users, Backup ---

    suspend fun updateSettings(
        factoryName: String,
        dateFormat: String,
        timeFormat: String,
        currencySymbol: String,
        stagnantDaysThreshold: Int
    ) {
        check(activeUser.value.canManageBackupAndSettings) {
            "ليس لديك صلاحية تعديل الإعدادات"
        }

        container.settingsRepository.updateSettings(
            factoryName = factoryName,
            dateFormat = dateFormat,
            timeFormat = timeFormat,
            currencySymbol = currencySymbol,
            stagnantDaysThreshold = stagnantDaysThreshold,
            performedBy = actor()
        )
    }

    suspend fun saveCustomLogo(
        context: Context,
        uri: Uri
    ) {
        check(activeUser.value.canManageBackupAndSettings) {
            "ليس لديك صلاحية تعديل الشعار"
        }

        container.settingsRepository.saveCustomLogoFromUri(
            context,
            uri,
            actor()
        )
    }

    suspend fun clearCustomLogo(context: Context) {
        check(activeUser.value.canManageBackupAndSettings) {
            "ليس لديك صلاحية تعديل الشعار"
        }

        container.settingsRepository.clearCustomLogo(
            context,
            actor()
        )
    }

    // إعداد PIN لأول مرة للمستخدم النشط الذي لا يملك PIN.
    suspend fun initializeActiveUserPin(pin: String) {
        val user = activeUser.value

        check(user.id > 0L && user.isActive) {
            "تعذر تحديد المستخدم الحالي"
        }

        check(user.pinCode.isBlank()) {
            "تم إعداد PIN لهذا المستخدم مسبقاً"
        }

        check(pin.matches(Regex("\\d{4,12}"))) {
            "يجب أن يتكون PIN من 4 إلى 12 رقماً"
        }

        container.settingsRepository.saveUser(
            id = user.id,
            username = user.username,
            fullName = user.fullName,
            role = user.role,
            pinCode = pin,
            canManageMasterData = user.canManageMasterData,
            canApproveDocuments = user.canApproveDocuments,
            canCancelDocuments = user.canCancelDocuments,
            canExportReports = user.canExportReports,
            canManageBackupAndSettings = user.canManageBackupAndSettings,
            isActive = user.isActive,
            performedBy = user.fullName
        )
    }

    // تبديل المستخدم مع تطبيق حماية PIN وتحديد المحاولات.
    suspend fun switchActiveUser(
        context: Context,
        userId: Long,
        pinInput: String
    ) = container.settingsRepository.switchActiveUser(
        context.applicationContext,
        userId,
        pinInput
    )

    suspend fun saveUser(
        id: Long = 0L,
        username: String,
        fullName: String,
        role: String,
        pinCode: String,
        canManageMasterData: Boolean,
        canApproveDocuments: Boolean,
        canCancelDocuments: Boolean,
        canExportReports: Boolean,
        canManageBackupAndSettings: Boolean,
        isActive: Boolean
    ): Long {

        check(
            activeUser.value.id > 0L &&
                activeUser.value.role == UserRole.ADMIN
        ) {
            "إدارة المستخدمين متاحة لمدير النظام فقط"
        }

        return container.settingsRepository.saveUser(
            id = id,
            username = username,
            fullName = fullName,
            role = role,
            pinCode = pinCode,
            canManageMasterData = canManageMasterData,
            canApproveDocuments = canApproveDocuments,
            canCancelDocuments = canCancelDocuments,
            canExportReports = canExportReports,
            canManageBackupAndSettings = canManageBackupAndSettings,
            isActive = isActive,
            performedBy = actor()
        )
    }

    suspend fun exportBackup(
        context: Context,
        uri: Uri
    ) {
        check(activeUser.value.canManageBackupAndSettings) {
            "ليس لديك صلاحية تصدير النسخ الاحتياطية"
        }

        BackupManager.exportBackup(
            context,
            uri,
            actor()
        )
    }

    suspend fun importBackup(
        context: Context,
        uri: Uri
    ) {
        check(activeUser.value.canManageBackupAndSettings) {
            "ليس لديك صلاحية استعادة النسخ الاحتياطية"
        }

        BackupManager.importBackup(
            context,
            uri,
            actor()
        )
    }

    class Factory(
        private val container: AppContainer
    ) : ViewModelProvider.Factory {

        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(
            modelClass: Class<T>
        ): T {
            return BravoWarehouseViewModel(container) as T
        }
    }
}
