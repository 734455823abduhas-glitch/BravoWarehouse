package com.bravo.warehouse

import android.content.Context
import android.net.Uri
import androidx.test.core.app.ApplicationProvider
import com.bravo.warehouse.data.AppDatabase
import com.bravo.warehouse.data.BackupManager
import com.bravo.warehouse.data.DatabaseProvider
import com.bravo.warehouse.data.model.DocumentType
import com.bravo.warehouse.data.model.MovementType
import com.bravo.warehouse.data.repository.DraftLineInput
import com.bravo.warehouse.ui.viewmodel.BravoWarehouseViewModel
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class StocktakingWarehouseIsolationTest {

    private lateinit var context: Context
    private lateinit var container: AppContainer
    private lateinit var viewModel: BravoWarehouseViewModel

    @Before
    fun setup() {
        context = ApplicationProvider.getApplicationContext()
        DatabaseProvider.closeDatabase()
        context.deleteDatabase(AppDatabase.DATABASE_NAME)
        container = AppContainer(context)
        viewModel = BravoWarehouseViewModel(container)
    }

    @After
    fun teardown() {
        DatabaseProvider.closeDatabase()
        context.deleteDatabase(AppDatabase.DATABASE_NAME)
    }

    @Test
    fun taghaleef6_inAuxiliaryWarehouse_neverAppearsInFinishedGoodsStocktaking() = runTest {
        val auxWarehouseId = viewModel.saveWarehouse(
            code = "AUX-WH",
            name = "مخزن المواد المساعدة",
            location = "عنبر أ",
            description = "تغليف ومستلزمات",
            isDefault = false
        )
        val finishedWarehouseId = viewModel.saveWarehouse(
            code = "FIN-WH",
            name = "مخزن الإنتاج التام",
            location = "عنبر ب",
            description = "منتجات نهائية",
            isDefault = true
        )

        val taghaleef6Id = viewModel.saveItem(
            code = "TAG-6",
            name = "تغاليف 6",
            category = "مواد مساعدة",
            unit = "كجم",
            reorderLevel = 5.0,
            costPrice = 25.0,
            description = "رول تغليف"
        )
        val finishedProductId = viewModel.saveItem(
            code = "PRD-1",
            name = "عبوة بلاستيك 1 لتر",
            category = "إنتاج تام",
            unit = "قطعة",
            reorderLevel = 100.0,
            costPrice = 8.0,
            description = ""
        )

        // Supply 15 kg of تغاليف 6 ONLY into مخزن المواد المساعدة
        viewModel.saveAndApprove(
            documentNumber = "SUP-AUX-001",
            documentType = DocumentType.SUPPLY,
            warehouseId = auxWarehouseId,
            partyName = "مورد مواد التغليف",
            lines = listOf(DraftLineInput(itemId = taghaleef6Id, quantity = 15.0, unitPrice = 25.0))
        )

        // Supply 200 pcs of عبوة بلاستيك ONLY into مخزن الإنتاج التام
        viewModel.saveAndApprove(
            documentNumber = "SUP-FIN-001",
            documentType = DocumentType.SUPPLY,
            warehouseId = finishedWarehouseId,
            partyName = "خط الإنتاج 1",
            lines = listOf(DraftLineInput(itemId = finishedProductId, quantity = 200.0, unitPrice = 8.0))
        )

        // Verify independent balances per warehouse
        assertEquals(15.0, viewModel.getBalance(taghaleef6Id, auxWarehouseId), 0.0001)
        assertEquals(0.0, viewModel.getBalance(taghaleef6Id, finishedWarehouseId), 0.0001)
        assertEquals(200.0, viewModel.getBalance(finishedProductId, finishedWarehouseId), 0.0001)
        assertEquals(0.0, viewModel.getBalance(finishedProductId, auxWarehouseId), 0.0001)

        // Finished goods stocktaking auto-load MUST NOT include تغاليف 6
        val finishedLoad = viewModel.getStocktakingItemsForWarehouse(finishedWarehouseId)
        assertEquals(1, finishedLoad.size)
        assertEquals(finishedProductId, finishedLoad.first().first.id)
        assertEquals(200.0, finishedLoad.first().second, 0.0001)
        assertFalse(finishedLoad.any { it.first.id == taghaleef6Id })

        // Finished goods manual picker MUST NOT include تغاليف 6 (belongs to another warehouse)
        val finishedManual = viewModel.getManualStocktakingCandidatesForWarehouse(finishedWarehouseId)
        assertFalse(finishedManual.any { it.id == taghaleef6Id })
        assertTrue(finishedManual.any { it.id == finishedProductId })

        // Auxiliary warehouse stocktaking auto-load MUST include تغاليف 6 with 15.0 kg and NOT عبوة بلاستيك
        val auxLoad = viewModel.getStocktakingItemsForWarehouse(auxWarehouseId)
        assertEquals(1, auxLoad.size)
        assertEquals(taghaleef6Id, auxLoad.first().first.id)
        assertEquals(15.0, auxLoad.first().second, 0.0001)
        assertFalse(auxLoad.any { it.first.id == finishedProductId })

        // Auxiliary manual picker MUST NOT include عبوة بلاستيك (belongs to finished warehouse)
        val auxManual = viewModel.getManualStocktakingCandidatesForWarehouse(auxWarehouseId)
        assertFalse(auxManual.any { it.id == finishedProductId })
        assertTrue(auxManual.any { it.id == taghaleef6Id })
    }

    @Test
    fun stocktakingApproval_adjustsOnlyTargetWarehouse_andUnmovedItemsStayIsolated() = runTest {
        val auxWarehouseId = viewModel.saveWarehouse(0L, "AUX-2", "مخزن المواد المساعدة", "", "", false)
        val prodWarehouseId = viewModel.saveWarehouse(0L, "FIN-2", "مخزن الإنتاج التام", "", "", true)

        val taghaleef6Id = viewModel.saveItem(0L, "TAG-6", "تغاليف 6", "مساعدة", "كجم", 5.0, 20.0, "")
        val sharedBoxId = viewModel.saveItem(0L, "BOX-1", "كرتون تعبئة", "مساعدة", "قطعة", 10.0, 5.0, "")
        val newUnstockedId = viewModel.saveItem(0L, "NEW-1", "صنف جديد غير مخزن", "خام", "كجم", 0.0, null, "")

        viewModel.saveAndApprove(
            documentNumber = "SUP-101",
            documentType = DocumentType.SUPPLY,
            warehouseId = auxWarehouseId,
            partyName = "مورد 1",
            lines = listOf(
                DraftLineInput(taghaleef6Id, quantity = 15.0, unitPrice = 20.0),
                DraftLineInput(sharedBoxId, quantity = 30.0, unitPrice = 5.0)
            )
        )
        viewModel.saveAndApprove(
            documentNumber = "TRF-101",
            documentType = DocumentType.TRANSFER,
            warehouseId = auxWarehouseId,
            destinationWarehouseId = prodWarehouseId,
            lines = listOf(DraftLineInput(sharedBoxId, quantity = 10.0))
        )

        // Balances before stocktaking:
        // aux: تغاليف 6 = 15, كرتون = 20
        // prod: كرتون = 10, تغاليف 6 = 0 (never touched prod)
        assertEquals(15.0, viewModel.getBalance(taghaleef6Id, auxWarehouseId), 0.0001)
        assertEquals(20.0, viewModel.getBalance(sharedBoxId, auxWarehouseId), 0.0001)
        assertEquals(10.0, viewModel.getBalance(sharedBoxId, prodWarehouseId), 0.0001)

        // Auto-load for prod shows ONLY sharedBoxId (10.0), excluding تغاليف 6 and excluding newUnstockedId
        val prodAutoLoad = viewModel.getStocktakingItemsForWarehouse(prodWarehouseId)
        assertEquals(listOf(sharedBoxId), prodAutoLoad.map { it.first.id })

        // Manual candidates for prod allow sharedBoxId and unallocated newUnstockedId, but strictly exclude تغاليف 6
        val prodManual = viewModel.getManualStocktakingCandidatesForWarehouse(prodWarehouseId)
        assertTrue(prodManual.any { it.id == sharedBoxId })
        assertTrue(prodManual.any { it.id == newUnstockedId })
        assertFalse(prodManual.any { it.id == taghaleef6Id })

        // Approve stocktaking in prodWarehouse: كرتون actual 8.0 (deficit -2.0)
        val stkProdId = viewModel.saveAndApprove(
            documentNumber = "STK-PROD-1",
            documentType = DocumentType.STOCKTAKING,
            warehouseId = prodWarehouseId,
            lines = listOf(DraftLineInput(sharedBoxId, quantity = 8.0, actualQuantity = 8.0))
        )
        val prodMoves = viewModel.getMovementsForDocument(stkProdId)
        assertEquals(1, prodMoves.size)
        assertEquals(MovementType.ADJUSTMENT_OUT, prodMoves.first().movementType)
        assertEquals(2.0, prodMoves.first().quantity, 0.0001)
        assertEquals(prodWarehouseId, prodMoves.first().warehouseId)

        // Verify تغاليف 6 and كرتون in auxWarehouse are completely unaffected
        assertEquals(15.0, viewModel.getBalance(taghaleef6Id, auxWarehouseId), 0.0001)
        assertEquals(20.0, viewModel.getBalance(sharedBoxId, auxWarehouseId), 0.0001)
        assertEquals(8.0, viewModel.getBalance(sharedBoxId, prodWarehouseId), 0.0001)

        // Approve stocktaking in auxWarehouse: تغاليف 6 actual 17.5 (surplus +2.5), كرتون matched (20.0 -> no movement)
        val stkAuxId = viewModel.saveAndApprove(
            documentNumber = "STK-AUX-1",
            documentType = DocumentType.STOCKTAKING,
            warehouseId = auxWarehouseId,
            lines = listOf(
                DraftLineInput(taghaleef6Id, quantity = 17.5, actualQuantity = 17.5),
                DraftLineInput(sharedBoxId, quantity = 20.0, actualQuantity = 20.0)
            )
        )
        val auxMoves = viewModel.getMovementsForDocument(stkAuxId)
        assertEquals(1, auxMoves.size)
        assertEquals(MovementType.ADJUSTMENT_IN, auxMoves.first().movementType)
        assertEquals(2.5, auxMoves.first().quantity, 0.0001)
        assertEquals(auxWarehouseId, auxMoves.first().warehouseId)

        // Final balance checks + backup/restore roundtrip
        assertEquals(17.5, viewModel.getBalance(taghaleef6Id, auxWarehouseId), 0.0001)
        assertEquals(0.0, viewModel.getBalance(taghaleef6Id, prodWarehouseId), 0.0001)
        assertEquals(20.0, viewModel.getBalance(sharedBoxId, auxWarehouseId), 0.0001)
        assertEquals(8.0, viewModel.getBalance(sharedBoxId, prodWarehouseId), 0.0001)

        val backupFile = File(context.cacheDir, "stocktaking_isolation_backup.zip")
        if (backupFile.exists()) backupFile.delete()
        BackupManager.exportBackup(context, Uri.fromFile(backupFile), "مدير النظام")
        BackupManager.importBackup(context, Uri.fromFile(backupFile), "مدير النظام")

        val restoredVm = BravoWarehouseViewModel(AppContainer(context))
        assertEquals(17.5, restoredVm.getBalance(taghaleef6Id, auxWarehouseId), 0.0001)
        assertEquals(0.0, restoredVm.getBalance(taghaleef6Id, prodWarehouseId), 0.0001)
        assertFalse(restoredVm.getStocktakingItemsForWarehouse(prodWarehouseId).any { it.first.id == taghaleef6Id })
        backupFile.delete()
    }
}
