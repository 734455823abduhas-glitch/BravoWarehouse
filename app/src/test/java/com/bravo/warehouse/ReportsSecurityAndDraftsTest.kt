package com.bravo.warehouse

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.bravo.warehouse.data.AppDatabase
import com.bravo.warehouse.data.DatabaseProvider
import com.bravo.warehouse.data.model.DocumentStatus
import com.bravo.warehouse.data.model.DocumentType
import com.bravo.warehouse.data.model.MovementType
import com.bravo.warehouse.data.model.UserRole
import com.bravo.warehouse.data.repository.DocumentRepository
import com.bravo.warehouse.data.repository.DraftLineInput
import com.bravo.warehouse.data.repository.ItemRepository
import com.bravo.warehouse.data.repository.SettingsAndSecurityRepository
import com.bravo.warehouse.data.repository.StockMovementRepository
import com.bravo.warehouse.data.repository.WarehouseRepository
import com.bravo.warehouse.util.ReportExportUtils
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import android.graphics.Canvas
import android.graphics.pdf.PdfDocument
import org.robolectric.annotation.Config
import org.robolectric.annotation.Implementation
import org.robolectric.annotation.Implements
import java.io.FileInputStream
import java.io.OutputStream
import java.util.zip.ZipInputStream

@Implements(PdfDocument::class)
class TestShadowPdfDocument {
    private val finishedPages = mutableListOf<PdfDocument.PageInfo>()
    private var openPage: PdfDocument.Page? = null

    @Implementation
    fun __constructor__() {
        // Skip native Skia initialization unavailable in Robolectric legacy JVM graphics mode
    }

    @Implementation
    fun startPage(pageInfo: PdfDocument.PageInfo): PdfDocument.Page {
        val ctor = PdfDocument.Page::class.java.getDeclaredConstructor(
            Canvas::class.java,
            PdfDocument.PageInfo::class.java
        )
        ctor.isAccessible = true
        val page = ctor.newInstance(Canvas(), pageInfo)
        openPage = page
        return page
    }

    companion object {
        var lastFinishedPagesCount = 0
    }

    @Implementation
    fun finishPage(page: PdfDocument.Page) {
        finishedPages.add(page.info)
        lastFinishedPagesCount = finishedPages.size
        openPage = null
    }

    @Implementation
    fun writeTo(out: OutputStream) {
        out.write("%PDF-1.4\n% Bravo Warehouse Test (${finishedPages.size} pages)\n%%EOF\n".toByteArray(Charsets.US_ASCII))
    }

    @Implementation
    fun close() {
        openPage = null
    }
}

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], shadows = [TestShadowPdfDocument::class])
class ReportsSecurityAndDraftsTest {

    private lateinit var context: Context
    private lateinit var db: AppDatabase
    private lateinit var itemRepo: ItemRepository
    private lateinit var warehouseRepo: WarehouseRepository
    private lateinit var movementRepo: StockMovementRepository
    private lateinit var docRepo: DocumentRepository
    private lateinit var settingsRepo: SettingsAndSecurityRepository

    @Before
    fun setup() {
        context = ApplicationProvider.getApplicationContext()
        db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .addCallback(DatabaseProvider.SEED_CALLBACK)
            .build()
        itemRepo = ItemRepository(db)
        warehouseRepo = WarehouseRepository(db)
        movementRepo = StockMovementRepository(db)
        docRepo = DocumentRepository(db)
        settingsRepo = SettingsAndSecurityRepository(db)
    }

    @After
    fun teardown() {
        db.close()
    }

    @Test
    fun pdfAndExcelExport_generateValidArabicRtlFilesWithFactoryHeader() = runTest {
        val headers = listOf("الكود", "الصنف", "المخزن", "الرصيد", "القيمة")
        val rows = listOf(
            listOf("PP-101", "بولي بروبيلين شفاف", "المخزن الرئيسي", "250 كجم", "12,500 ج.م"),
            listOf("HD-202", "بولي إيثيلين عالي الكثافة", "مخزن الإنتاج", "120 كجم", "6,000 ج.م")
        )

        val pdfFile = ReportExportUtils.createPdf(
            context = context,
            factoryName = "مصنع براڤو برو للصناعات البلاستيكية",
            logoPath = "",
            title = "تقرير أرصدة المخزون",
            subtitle = "المخزن: المخزن الرئيسي",
            headers = headers,
            rows = rows,
            dateFormat = "dd/MM/yyyy",
            timeFormat = "24"
        )
        assertTrue("PDF file should exist", pdfFile.exists())
        assertTrue("PDF file should be non-empty", pdfFile.length() > 0L)
        assertEquals(1, TestShadowPdfDocument.lastFinishedPagesCount)
        val headerBytes = ByteArray(4)
        FileInputStream(pdfFile).use { it.read(headerBytes) }
        assertEquals("%PDF", String(headerBytes, Charsets.US_ASCII))
        pdfFile.delete()

        val xlsxFile = ReportExportUtils.createExcel(
            context = context,
            factoryName = "مصنع براڤو برو للصناعات البلاستيكية",
            title = "تقرير أرصدة المخزون",
            subtitle = "المخزن: المخزن الرئيسي",
            headers = headers,
            rows = rows,
            dateFormat = "dd/MM/yyyy",
            timeFormat = "24"
        )
        assertTrue("XLSX file should exist", xlsxFile.exists())
        val entries = mutableMapOf<String, String>()
        ZipInputStream(FileInputStream(xlsxFile)).use { zip ->
            var entry = zip.nextEntry
            while (entry != null) {
                entries[entry.name] = zip.readBytes().toString(Charsets.UTF_8)
                zip.closeEntry()
                entry = zip.nextEntry
            }
        }
        assertTrue(entries.containsKey("[Content_Types].xml"))
        assertTrue(entries.containsKey("xl/workbook.xml"))
        val sheetXml = entries["xl/worksheets/sheet1.xml"] ?: ""
        assertTrue(sheetXml.contains("""rightToLeft="1""""))
        assertTrue(sheetXml.contains("مصنع براڤو برو للصناعات البلاستيكية"))
        assertTrue(sheetXml.contains("بولي بروبيلين شفاف"))
        xlsxFile.delete()
    }

    @Test
    fun draftEditDelete_stocktakingSurplus_and_defaultWarehouseProtection() = runTest {
        val item = itemRepo.saveItem(0L, "PET-1", "قوارير PET", "منتج تام", "قطعة", 50.0, 5.0, "", "مدير")
        val wh1 = warehouseRepo.saveWarehouse(0L, "WH-A", "الرئيسي", "عنبر أ", "", true, "مدير")
        val wh2 = warehouseRepo.saveWarehouse(0L, "WH-B", "الفرعي", "عنبر ب", "", false, "مدير")
        val whUnused = warehouseRepo.saveWarehouse(0L, "WH-C", "مؤقت", "", "", false, "مدير")

        // Deactivating default warehouse when another active exists should fail
        var defaultDeactivateBlocked = false
        try {
            warehouseRepo.setWarehouseActive(wh1, false, "مدير")
        } catch (_: IllegalStateException) {
            defaultDeactivateBlocked = true
        }
        assertTrue(defaultDeactivateBlocked)

        // Switching default allows deactivating wh1 (since balance is 0)
        warehouseRepo.setDefaultWarehouse(wh2, "مدير")
        warehouseRepo.setWarehouseActive(wh1, false, "مدير")
        assertFalse(db.warehouseDao().getById(wh1)!!.isActive)
        warehouseRepo.setWarehouseActive(wh1, true, "مدير")
        warehouseRepo.setDefaultWarehouse(wh1, "مدير")

        // Unused warehouse can be deleted cleanly
        warehouseRepo.deleteWarehouse(whUnused, "مدير")
        assertEquals(null, db.warehouseDao().getById(whUnused))

        // Draft edit and delete
        val draftId = docRepo.saveDraft(
            documentNumber = "SUP-DRF-1",
            documentType = DocumentType.SUPPLY,
            warehouseId = wh1,
            partyName = "مورد مبدئي",
            lines = listOf(DraftLineInput(item, 10.0, 5.0)),
            performedBy = "مدير"
        )
        docRepo.saveDraft(
            documentId = draftId,
            documentNumber = "SUP-DRF-1",
            documentType = DocumentType.SUPPLY,
            warehouseId = wh1,
            partyName = "مورد محدث",
            lines = listOf(DraftLineInput(item, 20.0, 5.0)),
            performedBy = "مدير"
        )
        val edited = docRepo.getDocumentWithLines(draftId)!!
        assertEquals("مورد محدث", edited.document.partyName)
        assertEquals(20.0, edited.lines.first().quantity, 0.0001)
        assertEquals(DocumentStatus.DRAFT, edited.document.status)

        docRepo.deleteDraft(draftId, "مدير")
        assertEquals(null, docRepo.getDocumentWithLines(draftId))

        // Stocktaking surplus: book 0 -> actual 15 -> ADJUSTMENT_IN 15
        val stkId = docRepo.saveDraft(
            documentNumber = "STK-SURP-1",
            documentType = DocumentType.STOCKTAKING,
            warehouseId = wh1,
            lines = listOf(DraftLineInput(item, 15.0, actualQuantity = 15.0)),
            performedBy = "مدير"
        )
        docRepo.approveDocument(stkId, "مدير")
        assertEquals(15.0, movementRepo.getBalance(item, wh1), 0.0001)
        val movs = movementRepo.getMovementsForDocument(stkId)
        assertEquals(1, movs.size)
        assertEquals(MovementType.ADJUSTMENT_IN, movs.first().movementType)

        // Multi-warehouse balance tuple check
        val tuples = movementRepo.observeAllItemWarehouseBalances().first()
        assertEquals(1, tuples.size)
        assertEquals(15.0, tuples.first().balance, 0.0001)
    }

    @Test
    fun userRolesPinSwitching_and_auditLogRecording() = runTest {
        val viewerId = settingsRepo.saveUser(
            username = "viewer1",
            fullName = "مراقب المخازن",
            role = UserRole.VIEWER,
            pinCode = "1234",
            canManageMasterData = false,
            canApproveDocuments = false,
            canCancelDocuments = false,
            canExportReports = true,
            canManageBackupAndSettings = false,
            isActive = true,
            performedBy = "مدير النظام"
        )

        var wrongPinRejected = false
        try {
            settingsRepo.switchActiveUser(viewerId, "9999")
        } catch (_: IllegalArgumentException) {
            wrongPinRejected = true
        }
        assertTrue(wrongPinRejected)

        settingsRepo.switchActiveUser(viewerId, "1234")
        val updatedSettings = settingsRepo.getSettings()
        assertEquals(viewerId, updatedSettings.activeUserId)

        val logs = settingsRepo.observeRecentAuditLogs().first()
        assertTrue(logs.any { it.details.contains("مراقب المخازن") })
    }
}
