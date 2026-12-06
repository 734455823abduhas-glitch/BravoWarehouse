package com.bravo.warehouse

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.bravo.warehouse.data.AppDatabase
import com.bravo.warehouse.data.DatabaseProvider
import com.bravo.warehouse.data.model.DocumentStatus
import com.bravo.warehouse.data.model.DocumentType
import com.bravo.warehouse.data.model.MovementType
import com.bravo.warehouse.data.repository.DocumentRepository
import com.bravo.warehouse.data.repository.DraftLineInput
import com.bravo.warehouse.data.repository.ItemRepository
import com.bravo.warehouse.data.repository.StockMovementRepository
import com.bravo.warehouse.data.repository.WarehouseRepository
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

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class WarehouseOperationsTest {

    private lateinit var db: AppDatabase
    private lateinit var itemRepo: ItemRepository
    private lateinit var warehouseRepo: WarehouseRepository
    private lateinit var movementRepo: StockMovementRepository
    private lateinit var docRepo: DocumentRepository

    @Before
    fun setup() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .addCallback(DatabaseProvider.SEED_CALLBACK)
            .build()
        itemRepo = ItemRepository(db)
        warehouseRepo = WarehouseRepository(db)
        movementRepo = StockMovementRepository(db)
        docRepo = DocumentRepository(db)
    }

    @After
    fun teardown() {
        db.close()
    }

    @Test
    fun duplicateItemCode_isRejected_and_toggleActiveWorks() = runTest {
        val id1 = itemRepo.saveItem(
            code = "PP-001",
            name = "بولي بروبيلين",
            category = "خام",
            unit = "كجم",
            reorderLevel = 100.0,
            costPrice = 45.0,
            description = "حبيبات",
            performedBy = "مدير النظام"
        )
        assertTrue(id1 > 0L)

        var threw = false
        try {
            itemRepo.saveItem(
                code = "pp-001",
                name = "مكرر",
                category = "خام",
                unit = "كجم",
                reorderLevel = 10.0,
                costPrice = null,
                description = "",
                performedBy = "مدير النظام"
            )
        } catch (_: IllegalArgumentException) {
            threw = true
        }
        assertTrue("Expected duplicate item code rejection", threw)

        itemRepo.setItemActive(id1, active = false, performedBy = "مدير النظام")
        assertFalse(db.itemDao().getById(id1)!!.isActive)
        itemRepo.setItemActive(id1, active = true, performedBy = "مدير النظام")
        assertTrue(db.itemDao().getById(id1)!!.isActive)
    }

    @Test
    fun supplyDispatchAtomicTransferAndCancelReversal_workEndToEnd() = runTest {
        val itemA = itemRepo.saveItem(0L, "HDPE-1", "بولي إيثيلين", "خام", "كجم", 50.0, null, "", "مدير")
        val itemB = itemRepo.saveItem(0L, "CAP-1", "أغطية بلاستيك", "تعبئة", "قطعة", 200.0, 2.0, "", "مدير")
        val whMain = warehouseRepo.saveWarehouse(0L, "WH-1", "المخزن الرئيسي", "ط1", "", true, "مدير")
        val whSub = warehouseRepo.saveWarehouse(0L, "WH-2", "مخزن الإنتاج", "ط2", "", false, "مدير")

        // Supply draft -> approve
        val supId = docRepo.saveDraft(
            documentNumber = "SUP-TEST-1",
            documentType = DocumentType.SUPPLY,
            warehouseId = whMain,
            partyName = "شركة النيل",
            invoiceNumber = "INV-10",
            lines = listOf(
                DraftLineInput(itemA, quantity = 100.0, unitPrice = 50.0),
                DraftLineInput(itemB, quantity = 500.0, unitPrice = 2.0)
            ),
            performedBy = "مدير"
        )
        docRepo.approveDocument(supId, "مدير")

        assertEquals(100.0, movementRepo.getBalance(itemA, whMain), 0.0001)
        assertEquals(500.0, movementRepo.getBalance(itemB, whMain), 0.0001)
        // Supply unitPrice should populate costPrice when initially null
        assertEquals(50.0, db.itemDao().getById(itemA)!!.costPrice!!, 0.0001)

        // Warehouse deletion must be blocked when movements/documents exist
        var deleteBlocked = false
        try {
            warehouseRepo.deleteWarehouse(whMain, "مدير")
        } catch (_: IllegalStateException) {
            deleteBlocked = true
        }
        assertTrue(deleteBlocked)

        // Dispatch overdraft must fail atomically
        val overDraftId = docRepo.saveDraft(
            documentNumber = "DSP-OVER-1",
            documentType = DocumentType.DISPATCH,
            warehouseId = whMain,
            partyName = "خط 1",
            lines = listOf(
                DraftLineInput(itemB, quantity = 50.0),
                DraftLineInput(itemA, quantity = 200.0) // exceeds 100
            ),
            performedBy = "مدير"
        )
        var overdraftRejected = false
        try {
            docRepo.approveDocument(overDraftId, "مدير")
        } catch (_: IllegalStateException) {
            overdraftRejected = true
        }
        assertTrue(overdraftRejected)
        assertEquals(DocumentStatus.DRAFT, db.documentDao().getById(overDraftId)!!.status)
        assertEquals(500.0, movementRepo.getBalance(itemB, whMain), 0.0001)

        // Valid atomic transfer WH-1 -> WH-2
        val trfId = docRepo.saveDraft(
            documentNumber = "TRF-TEST-1",
            documentType = DocumentType.TRANSFER,
            warehouseId = whMain,
            destinationWarehouseId = whSub,
            lines = listOf(DraftLineInput(itemA, quantity = 40.0)),
            performedBy = "مدير"
        )
        docRepo.approveDocument(trfId, "مدير")
        assertEquals(60.0, movementRepo.getBalance(itemA, whMain), 0.0001)
        assertEquals(40.0, movementRepo.getBalance(itemA, whSub), 0.0001)

        val trfMovements = movementRepo.getMovementsForDocument(trfId)
        assertEquals(2, trfMovements.size)
        assertTrue(trfMovements.any { it.movementType == MovementType.TRANSFER_OUT && it.warehouseId == whMain })
        assertTrue(trfMovements.any { it.movementType == MovementType.TRANSFER_IN && it.warehouseId == whSub })

        // Cancelling SUP-TEST-1 must be blocked because itemA in WH-1 only has 60 left (< 100)
        var cancelBlocked = false
        try {
            docRepo.cancelApprovedDocument(supId, "خطأ", "مدير")
        } catch (_: IllegalStateException) {
            cancelBlocked = true
        }
        assertTrue(cancelBlocked)

        // Cancel transfer -> balances revert cleanly -> then supply cancel succeeds
        docRepo.cancelApprovedDocument(trfId, "تحويل خاطئ", "مدير")
        assertEquals(DocumentStatus.CANCELLED, db.documentDao().getById(trfId)!!.status)
        assertEquals(100.0, movementRepo.getBalance(itemA, whMain), 0.0001)
        assertEquals(0.0, movementRepo.getBalance(itemA, whSub), 0.0001)

        docRepo.cancelApprovedDocument(supId, "إلغاء فاتورة التوريد", "مدير")
        assertEquals(0.0, movementRepo.getBalance(itemA, whMain), 0.0001)
        assertEquals(0.0, movementRepo.getBalance(itemB, whMain), 0.0001)
    }

    @Test
    fun returnsAndStocktakingAdjustments_enforceQuantitiesAndBalances() = runTest {
        val item = itemRepo.saveItem(0L, "RESIN-1", "راتنج PVC", "خام", "كجم", 20.0, 30.0, "", "مدير")
        val wh = warehouseRepo.saveWarehouse(0L, "WH-1", "المخزن الرئيسي", "", "", true, "مدير")

        val supId = docRepo.saveDraft(
            documentNumber = "SUP-2",
            documentType = DocumentType.SUPPLY,
            warehouseId = wh,
            partyName = "مورد 1",
            lines = listOf(DraftLineInput(item, quantity = 100.0, unitPrice = 30.0)),
            performedBy = "مدير"
        )
        docRepo.approveDocument(supId, "مدير")

        val dspId = docRepo.saveDraft(
            documentNumber = "DSP-2",
            documentType = DocumentType.DISPATCH,
            warehouseId = wh,
            partyName = "إنتاج",
            lines = listOf(DraftLineInput(item, quantity = 30.0)),
            performedBy = "مدير"
        )
        docRepo.approveDocument(dspId, "مدير")
        assertEquals(70.0, movementRepo.getBalance(item, wh), 0.0001)

        // Dispatch return: max 30 allowed
        var excessReturnRejected = false
        try {
            docRepo.saveDraft(
                documentNumber = "RTD-EXCESS",
                documentType = DocumentType.RETURN_DISPATCH,
                warehouseId = wh,
                referenceDocumentId = dspId,
                partyName = "إنتاج",
                lines = listOf(DraftLineInput(item, quantity = 35.0)),
                performedBy = "مدير"
            )
        } catch (_: IllegalStateException) {
            excessReturnRejected = true
        }
        assertTrue(excessReturnRejected)

        val retDispId = docRepo.saveDraft(
            documentNumber = "RTD-1",
            documentType = DocumentType.RETURN_DISPATCH,
            warehouseId = wh,
            referenceDocumentId = dspId,
            partyName = "إنتاج",
            lines = listOf(DraftLineInput(item, quantity = 10.0)),
            performedBy = "مدير"
        )
        docRepo.approveDocument(retDispId, "مدير")
        assertEquals(80.0, movementRepo.getBalance(item, wh), 0.0001)
        assertEquals(20.0, docRepo.getReturnableRemainingMap(dspId)[item]!!, 0.0001)

        // Supply return: return 15 back to supplier -> balance 65
        val retSupId = docRepo.saveDraft(
            documentNumber = "RTS-1",
            documentType = DocumentType.RETURN_SUPPLY,
            warehouseId = wh,
            referenceDocumentId = supId,
            partyName = "مورد 1",
            lines = listOf(DraftLineInput(item, quantity = 15.0)),
            performedBy = "مدير"
        )
        docRepo.approveDocument(retSupId, "مدير")
        assertEquals(65.0, movementRepo.getBalance(item, wh), 0.0001)

        // Stocktaking: book 65 -> actual 60 -> deficit adjustment -5
        val stkId = docRepo.saveDraft(
            documentNumber = "STK-1",
            documentType = DocumentType.STOCKTAKING,
            warehouseId = wh,
            lines = listOf(DraftLineInput(item, quantity = 60.0, actualQuantity = 60.0)),
            performedBy = "مدير"
        )
        docRepo.approveDocument(stkId, "مدير")
        assertEquals(60.0, movementRepo.getBalance(item, wh), 0.0001)
        val stkMov = movementRepo.getMovementsForDocument(stkId)
        assertEquals(1, stkMov.size)
        assertEquals(MovementType.ADJUSTMENT_OUT, stkMov.first().movementType)
        assertEquals(5.0, stkMov.first().quantity, 0.0001)
    }
}
