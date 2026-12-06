package com.bravo.warehouse

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.bravo.warehouse.data.AppDatabase
import com.bravo.warehouse.data.DatabaseProvider
import com.bravo.warehouse.data.model.DocumentType
import com.bravo.warehouse.data.repository.DocumentRepository
import com.bravo.warehouse.data.repository.DraftLineInput
import com.bravo.warehouse.data.repository.ItemRepository
import com.bravo.warehouse.data.repository.WarehouseRepository
import com.bravo.warehouse.ui.components.toVoucherInput
import com.bravo.warehouse.util.ReportExportUtils
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.FileInputStream

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], shadows = [TestShadowPdfDocument::class])
class SingleDocumentPdfExportTest {

    private lateinit var context: Context
    private lateinit var db: AppDatabase
    private lateinit var itemRepo: ItemRepository
    private lateinit var warehouseRepo: WarehouseRepository
    private lateinit var docRepo: DocumentRepository

    @Before
    fun setup() {
        context = ApplicationProvider.getApplicationContext()
        db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .addCallback(DatabaseProvider.SEED_CALLBACK)
            .build()
        itemRepo = ItemRepository(db)
        warehouseRepo = WarehouseRepository(db)
        docRepo = DocumentRepository(db)
    }

    @After
    fun teardown() {
        db.close()
    }

    @Test
    fun supplySingleDocumentPdf_includesOnlySelectedOperationAndExcludesAllOthers() = runTest {
        val whMain = warehouseRepo.saveWarehouse(0L, "WH-M", "المخزن الرئيسي", "صالة ١", "", true, "أحمد المدير")
        val whProd = warehouseRepo.saveWarehouse(0L, "WH-P", "مخزن الإنتاج", "صالة ٢", "", false, "أحمد المدير")

        val itemA = itemRepo.saveItem(0L, "PP-10", "حبيبات بولي بروبيلين", "خامات", "كجم", 10.0, 50.0, "", "أحمد المدير")
        val itemB = itemRepo.saveItem(0L, "DYE-20", "صبغة بيضاء مركزة", "إضافات", "كجم", 5.0, 120.0, "", "أحمد المدير")
        val itemC = itemRepo.saveItem(0L, "ROLL-30", "رولات تغليف حراري", "منتج تام", "رول", 4.0, 200.0, "", "أحمد المدير")

        // Create TWO distinct supply documents + ONE dispatch document
        val sup1Id = docRepo.saveDraft(
            documentNumber = "SUP-2026-0001",
            documentType = DocumentType.SUPPLY,
            warehouseId = whMain,
            partyName = "شركة النيل للبلاستيك",
            invoiceNumber = "INV-771",
            notes = "توريد خام درجة أولى",
            lines = listOf(DraftLineInput(itemA, quantity = 25.0, unitPrice = 50.0, notes = "شحنة أ")),
            performedBy = "م. أحمد علي"
        )
        docRepo.approveDocument(sup1Id, "م. أحمد علي")

        val sup2Id = docRepo.saveDraft(
            documentNumber = "SUP-2026-0002",
            documentType = DocumentType.SUPPLY,
            warehouseId = whProd,
            partyName = "مؤسسة الدلتا للكيماويات",
            invoiceNumber = "INV-882",
            notes = "توريد مختلف تماماً",
            lines = listOf(DraftLineInput(itemB, quantity = 99.0, unitPrice = 120.0, notes = "شحنة ب")),
            performedBy = "س. محمود"
        )
        docRepo.approveDocument(sup2Id, "س. محمود")

        val dsp1Id = docRepo.saveDraft(
            documentNumber = "DSP-2026-0001",
            documentType = DocumentType.DISPATCH,
            warehouseId = whMain,
            partyName = "م. كريم محمود",
            department = "خط البثق ١",
            notes = "صرف للتشغيل",
            lines = listOf(DraftLineInput(itemA, quantity = 5.0)),
            performedBy = "أمين المخزن"
        )
        docRepo.approveDocument(dsp1Id, "أمين المخزن")

        // Export ONLY SUP-2026-0001
        val itemMap = itemRepo.observeAllItems().first().associateBy { it.id }
        val warehouseMap = warehouseRepo.observeAllWarehouses().first().associateBy { it.id }
        val sup1Doc = docRepo.getDocumentWithLines(sup1Id)!!

        val voucherInput = toVoucherInput(sup1Doc, itemMap, warehouseMap)
        val model = ReportExportUtils.buildDocumentVoucherModel(
            input = voucherInput,
            dateFormat = "dd/MM/yyyy",
            timeFormat = "24",
            currencySymbol = "ج.م"
        )

        val serializedModelText = buildString {
            append(model.documentNumber).append('|')
            append(model.documentTypeLabel).append('|')
            append(model.warehouseDisplay).append('|')
            append(model.partyLabel).append(':').append(model.partyValue).append('|')
            append(model.invoiceNumber).append('|')
            append(model.responsibleUser).append('|')
            append(model.totalQuantityText).append('|')
            append(model.grandTotalText).append('|')
            append(model.notesText).append('|')
            model.rows.forEach { append(it.joinToString(",")).append('|') }
            model.signatures.forEach { append(it.roleTitle).append(':').append(it.personName).append('|') }
        }

        // Assert selected supply document metadata & items are present
        assertTrue(serializedModelText.contains("SUP-2026-0001"))
        assertTrue(serializedModelText.contains("توريد مخزني"))
        assertTrue(serializedModelText.contains("المخزن الرئيسي"))
        assertTrue(serializedModelText.contains("المورد:شركة النيل للبلاستيك"))
        assertTrue(serializedModelText.contains("INV-771"))
        assertTrue(serializedModelText.contains("حبيبات بولي بروبيلين"))
        assertTrue(serializedModelText.contains("25"))
        assertTrue(serializedModelText.contains("كجم"))
        assertTrue(serializedModelText.contains("توريد خام درجة أولى"))
        assertTrue(serializedModelText.contains("م. أحمد علي"))
        assertEquals(1, model.rows.size)

        // Strict isolation: MUST NOT contain data from SUP-2026-0002 or DSP-2026-0001
        assertFalse(serializedModelText.contains("SUP-2026-0002"))
        assertFalse(serializedModelText.contains("مؤسسة الدلتا"))
        assertFalse(serializedModelText.contains("INV-882"))
        assertFalse(serializedModelText.contains("صبغة بيضاء"))
        assertFalse(serializedModelText.contains("99"))
        assertFalse(serializedModelText.contains("DSP-2026-0001"))
        assertFalse(serializedModelText.contains("م. كريم محمود"))
        assertFalse(serializedModelText.contains("خط البثق"))
        assertFalse(serializedModelText.contains(itemC.toString()))

        val pdfFile = ReportExportUtils.createDocumentPdf(
            context = context,
            factoryName = "مصنع براڤو برو للصناعات البلاستيكية",
            logoPath = "",
            input = voucherInput,
            dateFormat = "dd/MM/yyyy",
            timeFormat = "24",
            currencySymbol = "ج.م"
        )
        assertTrue(pdfFile.exists())
        assertTrue(pdfFile.name.contains("SUPPLY_SUP-2026-0001"))
        assertEquals(1, TestShadowPdfDocument.lastFinishedPagesCount)
        val header = ByteArray(4)
        FileInputStream(pdfFile).use { it.read(header) }
        assertEquals("%PDF", String(header, Charsets.US_ASCII))

        // Verify Android share intent grants FileProvider read permissions cleanly for this single PDF
        val chooser = ReportExportUtils.buildShareFileIntent(
            context = context,
            file = pdfFile,
            shareSubject = "مستند توريد رقم SUP-2026-0001"
        )
        assertEquals(Intent.ACTION_CHOOSER, chooser.action)
        @Suppress("DEPRECATION")
        val targetIntent: Intent? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            chooser.getParcelableExtra(Intent.EXTRA_INTENT, Intent::class.java)
        } else {
            chooser.getParcelableExtra(Intent.EXTRA_INTENT)
        }
        assertNotNull(targetIntent)
        assertEquals(Intent.ACTION_SEND, targetIntent!!.action)
        assertEquals("application/pdf", targetIntent.type)
        assertTrue((targetIntent.flags and Intent.FLAG_GRANT_READ_URI_PERMISSION) != 0)
        @Suppress("DEPRECATION")
        val streamUri: Uri? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            targetIntent.getParcelableExtra(Intent.EXTRA_STREAM, Uri::class.java)
        } else {
            targetIntent.getParcelableExtra(Intent.EXTRA_STREAM)
        }
        assertNotNull(streamUri)
        assertTrue(streamUri.toString().startsWith("content://${context.packageName}.fileprovider/"))
        assertNotNull(targetIntent.clipData)

        pdfFile.delete()
    }

    @Test
    fun dispatchSingleDocumentPdf_includesRecipientDepartmentOnlyForSelectedOperation() = runTest {
        val whMain = warehouseRepo.saveWarehouse(0L, "WH-M", "المخزن الرئيسي", "صالة ١", "", true, "مدير")
        val item1 = itemRepo.saveItem(0L, "ROL-1", "رولات تغليف", "منتج تام", "رول", 2.0, null, "", "مدير")
        val item2 = itemRepo.saveItem(0L, "BOX-2", "عبوات بلاستيك", "منتج تام", "قطعة", 5.0, null, "", "مدير")

        val supId = docRepo.saveDraft(
            documentNumber = "SUP-OPEN-1",
            documentType = DocumentType.SUPPLY,
            warehouseId = whMain,
            partyName = "مورد عام",
            lines = listOf(
                DraftLineInput(item1, 100.0),
                DraftLineInput(item2, 100.0)
            ),
            performedBy = "مدير"
        )
        docRepo.approveDocument(supId, "مدير")

        val dsp1Id = docRepo.saveDraft(
            documentNumber = "DSP-2026-0011",
            documentType = DocumentType.DISPATCH,
            warehouseId = whMain,
            partyName = "م. كريم محمود",
            department = "خط الحقن ٢",
            notes = "طلب تشغيل عاجل",
            lines = listOf(DraftLineInput(item1, 12.0, notes = "تعبئة وردية صباحية")),
            performedBy = "أمين المخزن خالد"
        )
        docRepo.approveDocument(dsp1Id, "أمين المخزن خالد")

        val dsp2Id = docRepo.saveDraft(
            documentNumber = "DSP-2026-0012",
            documentType = DocumentType.DISPATCH,
            warehouseId = whMain,
            partyName = "أ. طارق حسن",
            department = "خط البثق ٤",
            notes = "عملية صرف أخرى",
            lines = listOf(DraftLineInput(item2, 40.0)),
            performedBy = "مشرف آخر"
        )
        docRepo.approveDocument(dsp2Id, "مشرف آخر")

        val itemMap = itemRepo.observeAllItems().first().associateBy { it.id }
        val warehouseMap = warehouseRepo.observeAllWarehouses().first().associateBy { it.id }
        val dsp1Doc = docRepo.getDocumentWithLines(dsp1Id)!!

        val input = toVoucherInput(dsp1Doc, itemMap, warehouseMap)
        val model = ReportExportUtils.buildDocumentVoucherModel(input, "dd/MM/yyyy", "24", "ج.م")

        val textDump = buildString {
            append(model.documentNumber).append('|')
            append(model.documentTypeLabel).append('|')
            append(model.partyLabel).append(':').append(model.partyValue).append('|')
            append(model.departmentLabel).append(':').append(model.departmentValue).append('|')
            append(model.responsibleUser).append('|')
            append(model.notesText).append('|')
            model.rows.forEach { append(it.joinToString(",")).append('|') }
        }

        assertTrue(textDump.contains("DSP-2026-0011"))
        assertTrue(textDump.contains("صرف مخزني"))
        assertTrue(textDump.contains("المستلم:م. كريم محمود"))
        assertTrue(textDump.contains("القسم / الجهة:خط الحقن ٢"))
        assertTrue(textDump.contains("رولات تغليف"))
        assertTrue(textDump.contains("12"))
        assertTrue(textDump.contains("أمين المخزن خالد"))
        assertTrue(textDump.contains("طلب تشغيل عاجل"))
        assertEquals(1, model.rows.size)

        // Must NOT leak DSP-2026-0012 or SUP-OPEN-1
        assertFalse(textDump.contains("DSP-2026-0012"))
        assertFalse(textDump.contains("أ. طارق حسن"))
        assertFalse(textDump.contains("خط البثق ٤"))
        assertFalse(textDump.contains("عبوات بلاستيك"))
        assertFalse(textDump.contains("40"))
        assertFalse(textDump.contains("SUP-OPEN-1"))
        assertFalse(textDump.contains("مورد عام"))

        val pdfFile = ReportExportUtils.createDocumentPdf(
            context = context,
            factoryName = "مصنع براڤو برو للصناعات البلاستيكية",
            logoPath = "",
            input = input,
            dateFormat = "dd/MM/yyyy",
            timeFormat = "24",
            currencySymbol = "ج.م"
        )
        assertTrue(pdfFile.exists())
        assertTrue(pdfFile.name.contains("DISPATCH_DSP-2026-0011"))
        pdfFile.delete()
    }

    @Test
    fun largeSingleDocumentPdf_paginatesAcrossMultipleA4PagesAndRejectsEmptyLines() = runTest {
        val whMain = warehouseRepo.saveWarehouse(0L, "WH-M", "المخزن الرئيسي", "", "", true, "مدير")
        val lines = (1..30).map { idx ->
            val id = itemRepo.saveItem(0L, "ITM-$idx", "صنف بلاستيك رقم $idx طويل للاختبار", "خام", "كجم", 1.0, 10.0, "", "مدير")
            DraftLineInput(id, quantity = idx.toDouble(), unitPrice = 10.0)
        }
        val supId = docRepo.saveDraft(
            documentNumber = "SUP-BIG-30",
            documentType = DocumentType.SUPPLY,
            warehouseId = whMain,
            partyName = "مورد كبير",
            lines = lines,
            performedBy = "مدير"
        )
        docRepo.approveDocument(supId, "مدير")

        val itemMap = itemRepo.observeAllItems().first().associateBy { it.id }
        val warehouseMap = warehouseRepo.observeAllWarehouses().first().associateBy { it.id }
        val doc = docRepo.getDocumentWithLines(supId)!!
        val input = toVoucherInput(doc, itemMap, warehouseMap)

        val pdfFile = ReportExportUtils.createDocumentPdf(
            context = context,
            factoryName = "مصنع براڤو برو للصناعات البلاستيكية",
            logoPath = "",
            input = input,
            dateFormat = "dd/MM/yyyy",
            timeFormat = "24",
            currencySymbol = "ج.م"
        )
        assertTrue(pdfFile.exists())
        assertTrue(
            "Expected multi-page PDF for 30 items, got ${TestShadowPdfDocument.lastFinishedPagesCount}",
            TestShadowPdfDocument.lastFinishedPagesCount >= 2
        )
        pdfFile.delete()

        var emptyRejected = false
        try {
            ReportExportUtils.createDocumentPdf(
                context = context,
                factoryName = "مصنع براڤو برو",
                logoPath = "",
                input = input.copy(lines = emptyList()),
                dateFormat = "dd/MM/yyyy",
                timeFormat = "24",
                currencySymbol = "ج.م"
            )
        } catch (_: IllegalArgumentException) {
            emptyRejected = true
        }
        assertTrue(emptyRejected)
    }
}
