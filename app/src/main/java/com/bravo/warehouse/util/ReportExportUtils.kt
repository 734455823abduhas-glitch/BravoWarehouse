package com.bravo.warehouse.util

import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.net.Uri
import android.os.Bundle
import android.os.CancellationSignal
import android.os.ParcelFileDescriptor
import android.print.PageRange
import android.print.PrintAttributes
import android.print.PrintDocumentAdapter
import android.print.PrintDocumentInfo
import android.print.PrintManager
import android.text.Layout
import android.text.StaticLayout
import android.text.TextDirectionHeuristics
import android.text.TextPaint
import androidx.core.content.FileProvider
import androidx.core.content.res.ResourcesCompat
import com.bravo.warehouse.R
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlin.math.max
import kotlin.math.min

object ReportExportUtils {

    private fun reportsFolder(context: Context): File =
        File(context.filesDir, "reports").apply { if (!exists()) mkdirs() }

    private fun safeName(value: String): String =
        value.replace(Regex("[\\\\/:*?\"<>|]"), "_").take(70).ifBlank { "Report" }

    private fun xmlEscape(value: String): String =
        value.replace("&", "&amp;")
            .replace("<", "&lt;")
            .replace(">", "&gt;")
            .replace("\"", "&quot;")
            .replace("'", "&apos;")

    private fun columnName(number: Int): String {
        var n = number
        var result = ""
        while (n > 0) {
            val remainder = (n - 1) % 26
            result = ('A'.code + remainder).toChar().toString() + result
            n = (n - 1) / 26
        }
        return result
    }

    suspend fun createExcel(
        context: Context,
        factoryName: String,
        title: String,
        subtitle: String,
        headers: List<String>,
        rows: List<List<String>>,
        dateFormat: String,
        timeFormat: String
    ): File = withContext(Dispatchers.IO) {
        val stamp = System.currentTimeMillis()
        val file = File(reportsFolder(context), "${safeName(title)}_${stamp}.xlsx")

        ZipOutputStream(FileOutputStream(file)).use { zip ->
            fun add(name: String, content: String) {
                zip.putNextEntry(ZipEntry(name))
                zip.write(content.toByteArray(Charsets.UTF_8))
                zip.closeEntry()
            }

            add(
                "[Content_Types].xml",
                """<?xml version="1.0" encoding="UTF-8"?>
<Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types">
<Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/>
<Default Extension="xml" ContentType="application/xml"/>
<Override PartName="/xl/workbook.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.sheet.main+xml"/>
<Override PartName="/xl/worksheets/sheet1.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.worksheet+xml"/>
</Types>"""
            )
            add(
                "_rels/.rels",
                """<?xml version="1.0" encoding="UTF-8"?>
<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
<Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument" Target="xl/workbook.xml"/>
</Relationships>"""
            )
            add(
                "xl/workbook.xml",
                """<?xml version="1.0" encoding="UTF-8"?>
<workbook xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main" xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships">
<sheets><sheet name="التقرير" sheetId="1" r:id="rId1"/></sheets>
</workbook>"""
            )
            add(
                "xl/_rels/workbook.xml.rels",
                """<?xml version="1.0" encoding="UTF-8"?>
<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
<Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/worksheet" Target="worksheets/sheet1.xml"/>
</Relationships>"""
            )

            val allRows = mutableListOf<List<String>>()
            allRows.add(listOf(factoryName))
            allRows.add(listOf(title))
            if (subtitle.isNotBlank()) allRows.add(listOf(subtitle))
            allRows.add(listOf("تاريخ التصدير: ${DateTimeUtils.formatDateTime(stamp, dateFormat, timeFormat)}"))
            allRows.add(emptyList())
            allRows.add(headers)
            allRows.addAll(rows)

            val sheet = buildString {
                append(
                    """<?xml version="1.0" encoding="UTF-8"?>
<worksheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main">
<sheetViews><sheetView workbookViewId="0" rightToLeft="1"/></sheetViews>
<sheetData>"""
                )
                allRows.forEachIndexed { rowIndex, row ->
                    append("""<row r="${rowIndex + 1}">""")
                    row.forEachIndexed { columnIndex, value ->
                        val cell = columnName(columnIndex + 1) + (rowIndex + 1)
                        append(
                            """<c r="$cell" t="inlineStr"><is><t xml:space="preserve">${xmlEscape(value)}</t></is></c>"""
                        )
                    }
                    append("</row>")
                }
                append("</sheetData></worksheet>")
            }
            add("xl/worksheets/sheet1.xml", sheet)
        }
        file
    }

    private const val PAGE_MARGIN = 28f
    private const val CELL_PADDING = 6f
    private const val HEADER_HEIGHT = 104f
    private const val FOOTER_HEIGHT = 28f

    private val navy = Color.rgb(8, 41, 74)
    private val lightBlue = Color.rgb(236, 242, 250)
    private val borderColor = Color.rgb(174, 192, 216)
    private val textColor = Color.rgb(16, 43, 80)

    private data class PdfCell(val text: String, val layout: StaticLayout)
    private data class PdfRow(val cells: List<PdfCell>, val height: Float)

    private fun loadLogoBitmap(context: Context, logoPath: String): Bitmap? {
        return try {
            val customFile = if (logoPath.isNotBlank()) File(logoPath) else null
            if (customFile != null && customFile.exists()) {
                BitmapFactory.decodeFile(customFile.absolutePath)
            } else {
                BitmapFactory.decodeResource(context.resources, R.drawable.ic_bravo_emblem_1795787074207)
            }
        } catch (_: Exception) {
            null
        }
    }

    private fun loadTypeface(context: Context, bold: Boolean): Typeface {
        val base = try {
            ResourcesCompat.getFont(context, R.font.cairo)
        } catch (_: Exception) {
            null
        } ?: Typeface.DEFAULT
        return Typeface.create(base, if (bold) Typeface.BOLD else Typeface.NORMAL)
    }

    private fun makeTextPaint(context: Context, size: Float, color: Int, bold: Boolean = false): TextPaint {
        return TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            textSize = size
            this.color = color
            typeface = loadTypeface(context, bold)
        }
    }

    private fun makeLayout(
        text: String,
        paint: TextPaint,
        width: Int,
        alignment: Layout.Alignment = Layout.Alignment.ALIGN_CENTER
    ): StaticLayout {
        val safeText = text.ifBlank { " " }
        return StaticLayout.Builder.obtain(safeText, 0, safeText.length, paint, max(1, width))
            .setAlignment(alignment)
            .setTextDirection(TextDirectionHeuristics.FIRSTSTRONG_RTL)
            .setIncludePad(true)
            .setLineSpacing(2f, 1f)
            .setBreakStrategy(Layout.BREAK_STRATEGY_HIGH_QUALITY)
            .setHyphenationFrequency(Layout.HYPHENATION_FREQUENCY_NONE)
            .build()
    }

    private fun calculateColumnWidths(
        headers: List<String>,
        rows: List<List<String>>,
        availableWidth: Float,
        paint: TextPaint
    ): List<Float> {
        val count = headers.size
        if (count == 0) return emptyList()

        val weights = MutableList(count) { 1f }
        for (column in 0 until count) {
            var maximum = paint.measureText(headers[column]).coerceAtMost(150f)
            rows.take(100).forEach { row ->
                val value = row.getOrNull(column).orEmpty()
                maximum = max(maximum, paint.measureText(value).coerceAtMost(150f))
            }
            weights[column] = maximum.coerceIn(40f, 150f)
        }

        val minimumWidth = min(46f, availableWidth / count)
        val minimumTotal = minimumWidth * count
        if (minimumTotal >= availableWidth) {
            return List(count) { availableWidth / count }
        }
        val remaining = availableWidth - minimumTotal
        val totalWeight = weights.sum().coerceAtLeast(1f)
        return weights.map { weight -> minimumWidth + remaining * (weight / totalWeight) }
    }

    private fun buildPdfRow(values: List<String>, widths: List<Float>, paint: TextPaint): PdfRow {
        val cells = widths.mapIndexed { index, width ->
            val text = values.getOrNull(index).orEmpty()
            val layout = makeLayout(text, paint, (width - CELL_PADDING * 2).toInt())
            PdfCell(text, layout)
        }
        val maxH = cells.maxOfOrNull { it.layout.height.toFloat() } ?: 0f
        return PdfRow(cells, max(28f, maxH + CELL_PADDING * 2))
    }

    private fun drawCell(
        canvas: Canvas,
        x: Float,
        y: Float,
        width: Float,
        height: Float,
        cell: PdfCell,
        fillColor: Int,
        paint: Paint
    ) {
        paint.color = fillColor
        paint.style = Paint.Style.FILL
        canvas.drawRect(x, y, x + width, y + height, paint)

        paint.color = borderColor
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = 0.7f
        canvas.drawRect(x, y, x + width, y + height, paint)

        val textHeight = cell.layout.height.toFloat()
        val textY = y + max(CELL_PADDING, (height - textHeight) / 2f)
        canvas.save()
        canvas.translate(x + CELL_PADDING, textY)
        cell.layout.draw(canvas)
        canvas.restore()
        paint.style = Paint.Style.FILL
    }

    private fun drawTableRow(
        canvas: Canvas,
        row: PdfRow,
        widths: List<Float>,
        startX: Float,
        y: Float,
        header: Boolean,
        rowIndex: Int,
        paint: Paint
    ) {
        // RTL: first column starts on the right
        var currentX = startX + widths.sum()
        row.cells.forEachIndexed { index, cell ->
            val width = widths[index]
            currentX -= width
            val bg = when {
                header -> navy
                rowIndex % 2 == 0 -> Color.WHITE
                else -> lightBlue
            }
            drawCell(canvas, currentX, y, width, row.height, cell, bg, paint)
        }
    }

    private fun drawPageHeader(
        context: Context,
        canvas: Canvas,
        pageWidth: Int,
        factoryName: String,
        logoBitmap: Bitmap?,
        title: String,
        subtitle: String,
        dateText: String,
        paint: Paint
    ) {
        if (logoBitmap != null) {
            val logoSize = 54f
            val logoLeft = pageWidth - PAGE_MARGIN - logoSize
            val logoTop = 18f
            val destRect = RectF(logoLeft, logoTop, logoLeft + logoSize, logoTop + logoSize)
            canvas.drawBitmap(logoBitmap, null, destRect, paint)
        }

        paint.color = navy
        paint.textSize = 16f
        paint.typeface = loadTypeface(context, bold = true)
        paint.textAlign = Paint.Align.CENTER
        paint.style = Paint.Style.FILL
        canvas.drawText(factoryName, pageWidth / 2f, 34f, paint)

        paint.textSize = 13f
        canvas.drawText(title, pageWidth / 2f, 56f, paint)

        paint.color = textColor
        paint.textSize = 9f
        paint.typeface = loadTypeface(context, bold = false)
        val infoLine = if (subtitle.isNotBlank()) "$subtitle  |  $dateText" else dateText
        val infoWidth = (pageWidth - PAGE_MARGIN * 2 - 120f).toInt().coerceAtLeast(180)
        val infoPaint = TextPaint(paint).apply { color = textColor }
        val infoLayout = makeLayout(infoLine, infoPaint, infoWidth)
        canvas.save()
        canvas.translate((pageWidth - infoWidth) / 2f, 62f)
        infoLayout.draw(canvas)
        canvas.restore()

        paint.color = borderColor
        paint.strokeWidth = 1f
        canvas.drawLine(PAGE_MARGIN, 94f, pageWidth - PAGE_MARGIN, 94f, paint)
    }

    private fun drawPageFooter(
        context: Context,
        canvas: Canvas,
        pageWidth: Int,
        pageHeight: Int,
        pageNumber: Int,
        pageCount: Int,
        paint: Paint
    ) {
        paint.color = Color.GRAY
        paint.textSize = 9f
        paint.typeface = loadTypeface(context, bold = false)
        paint.textAlign = Paint.Align.CENTER
        canvas.drawText("صفحة $pageNumber من $pageCount", pageWidth / 2f, pageHeight - 12f, paint)
    }

    suspend fun createPdf(
        context: Context,
        factoryName: String,
        logoPath: String,
        title: String,
        subtitle: String,
        headers: List<String>,
        rows: List<List<String>>,
        dateFormat: String,
        timeFormat: String
    ): File = withContext(Dispatchers.IO) {
        require(headers.isNotEmpty()) { "يجب توفير أعمدة للتقرير" }

        val stamp = System.currentTimeMillis()
        val file = File(reportsFolder(context), "${safeName(title)}_${stamp}.pdf")
        val document = PdfDocument()
        val logoBitmap = loadLogoBitmap(context, logoPath)

        val columnCount = headers.size
        val landscape = columnCount > 5
        val pageWidth = if (landscape) 842 else 595
        val pageHeight = if (landscape) 595 else 842
        val contentWidth = pageWidth - PAGE_MARGIN * 2
        val tableTop = HEADER_HEIGHT
        val tableBottom = pageHeight - FOOTER_HEIGHT
        val availableTableHeight = tableBottom - tableTop

        val headerPaint = makeTextPaint(context, if (columnCount > 6) 8.5f else 9.5f, Color.WHITE, bold = true)
        val bodyPaint = makeTextPaint(context, if (columnCount > 6) 8f else 9f, textColor, bold = false)
        val tablePaint = Paint(Paint.ANTI_ALIAS_FLAG)

        val widths = calculateColumnWidths(headers, rows, contentWidth, bodyPaint)
        val headerRow = buildPdfRow(headers, widths, headerPaint)
        val bodyRows = rows.map { buildPdfRow(it, widths, bodyPaint) }

        val pages = mutableListOf<List<PdfRow>>()
        var currentPageRows = mutableListOf<PdfRow>()
        var usedHeight = headerRow.height

        bodyRows.forEach { row ->
            if (currentPageRows.isNotEmpty() && usedHeight + row.height > availableTableHeight) {
                pages.add(currentPageRows)
                currentPageRows = mutableListOf()
                usedHeight = headerRow.height
            }
            currentPageRows.add(row)
            usedHeight += row.height
        }
        if (currentPageRows.isNotEmpty() || pages.isEmpty()) {
            pages.add(currentPageRows)
        }

        val dateText = "تاريخ التقرير: ${DateTimeUtils.formatDateTime(stamp, dateFormat, timeFormat)}"

        try {
            pages.forEachIndexed { pageIndex, pageRows ->
                val pageInfo = PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageIndex + 1).create()
                val page = document.startPage(pageInfo)
                val canvas = page.canvas
                canvas.drawColor(Color.WHITE)

                drawPageHeader(
                    context = context,
                    canvas = canvas,
                    pageWidth = pageWidth,
                    factoryName = factoryName,
                    logoBitmap = logoBitmap,
                    title = title,
                    subtitle = subtitle,
                    dateText = dateText,
                    paint = tablePaint
                )

                var y = tableTop
                drawTableRow(canvas, headerRow, widths, PAGE_MARGIN, y, true, 0, tablePaint)
                y += headerRow.height

                pageRows.forEachIndexed { rowIdx, row ->
                    drawTableRow(canvas, row, widths, PAGE_MARGIN, y, false, rowIdx, tablePaint)
                    y += row.height
                }

                drawPageFooter(context, canvas, pageWidth, pageHeight, pageIndex + 1, pages.size, tablePaint)
                document.finishPage(page)
            }

            FileOutputStream(file).use { output ->
                document.writeTo(output)
            }
        } finally {
            document.close()
        }

        file
    }

    data class DocumentVoucherLineInput(
        val itemCode: String,
        val itemName: String,
        val unit: String,
        val quantity: Double,
        val unitPrice: Double? = null,
        val lineTotal: Double? = null,
        val systemQuantity: Double? = null,
        val actualQuantity: Double? = null,
        val notes: String = ""
    )

    data class DocumentVoucherInput(
        val documentId: Long,
        val documentNumber: String,
        val documentType: String,
        val status: String,
        val documentDate: Long,
        val warehouseName: String,
        val warehouseCode: String = "",
        val destinationWarehouseName: String? = null,
        val destinationWarehouseCode: String? = null,
        val partyName: String = "",
        val department: String = "",
        val invoiceNumber: String = "",
        val notes: String = "",
        val createdBy: String = "",
        val approvedAt: Long? = null,
        val cancelReason: String = "",
        val lines: List<DocumentVoucherLineInput>
    )

    data class DocumentVoucherSignature(
        val roleTitle: String,
        val personName: String
    )

    data class DocumentVoucherModel(
        val documentId: Long,
        val documentNumber: String,
        val documentType: String,
        val documentTypeLabel: String,
        val statusLabel: String,
        val dateText: String,
        val approvedDateText: String?,
        val warehouseDisplay: String,
        val destinationWarehouseDisplay: String?,
        val partyLabel: String?,
        val partyValue: String?,
        val departmentLabel: String?,
        val departmentValue: String?,
        val invoiceNumber: String?,
        val responsibleUser: String,
        val headers: List<String>,
        val rows: List<List<String>>,
        val totalItemsCount: Int,
        val totalQuantityText: String,
        val grandTotalText: String?,
        val notesText: String,
        val cancelReasonText: String?,
        val signatures: List<DocumentVoucherSignature>
    )

    fun buildDocumentVoucherModel(
        input: DocumentVoucherInput,
        dateFormat: String,
        timeFormat: String,
        currencySymbol: String
    ): DocumentVoucherModel {
        val isSupplyLike = input.documentType == "SUPPLY" || input.documentType == "RETURN_SUPPLY"
        val isDispatchLike = input.documentType == "DISPATCH" || input.documentType == "RETURN_DISPATCH"
        val isStocktaking = input.documentType == "STOCKTAKING"

        val typeLabel = com.bravo.warehouse.data.model.DocumentType.label(input.documentType)
        val statusLabel = com.bravo.warehouse.data.model.DocumentStatus.label(input.status)
        val dateText = DateTimeUtils.formatDateTime(input.documentDate, dateFormat, timeFormat)
        val approvedDateText = input.approvedAt?.let {
            DateTimeUtils.formatDateTime(it, dateFormat, timeFormat)
        }

        val warehouseDisplay = buildString {
            append(input.warehouseName.ifBlank { "-" })
            if (input.warehouseCode.isNotBlank()) append(" (${input.warehouseCode})")
        }
        val destDisplay = input.destinationWarehouseName?.takeIf { it.isNotBlank() }?.let { name ->
            buildString {
                append(name)
                if (!input.destinationWarehouseCode.isNullOrBlank()) append(" (${input.destinationWarehouseCode})")
            }
        }

        val cleanParty = input.partyName.trim()
        val partyLabel = when {
            cleanParty.isBlank() -> null
            isSupplyLike -> "المورد"
            isDispatchLike -> "المستلم"
            else -> "الجهة"
        }
        val cleanDepartment = input.department.trim()
        val departmentLabel = if (cleanDepartment.isNotBlank()) "القسم / الجهة" else null
        val cleanInvoice = input.invoiceNumber.trim().takeIf { it.isNotBlank() }
        val responsible = input.createdBy.trim().ifBlank { "مسؤول المخزن" }

        val hasPricing = !isStocktaking && input.lines.any { it.unitPrice != null || it.lineTotal != null }
        val headers: List<String>
        val rows: List<List<String>>

        if (isStocktaking) {
            headers = listOf("م", "الكود", "الصنف", "الوحدة", "الدفتري", "الفعلي", "الفرق")
            rows = input.lines.mapIndexed { idx, line ->
                val sys = line.systemQuantity ?: 0.0
                val act = line.actualQuantity ?: line.quantity
                val diff = act - sys
                val diffStr = when {
                    diff > 0.000001 -> "+${DateTimeUtils.formatQty(diff)}"
                    diff < -0.000001 -> "-${DateTimeUtils.formatQty(kotlin.math.abs(diff))}"
                    else -> "0"
                }
                val itemDisplay = if (line.notes.isNotBlank()) {
                    "${line.itemName}\n(${line.notes.trim()})"
                } else {
                    line.itemName
                }
                listOf(
                    (idx + 1).toString(),
                    line.itemCode,
                    itemDisplay,
                    line.unit,
                    DateTimeUtils.formatQty(sys),
                    DateTimeUtils.formatQty(act),
                    diffStr
                )
            }
        } else if (hasPricing) {
            headers = listOf("م", "الكود", "الصنف", "الوحدة", "الكمية", "سعر الوحدة", "الإجمالي")
            rows = input.lines.mapIndexed { idx, line ->
                val computedTotal = line.lineTotal ?: line.unitPrice?.let { it * line.quantity }
                val itemDisplay = if (line.notes.isNotBlank()) {
                    "${line.itemName}\n(${line.notes.trim()})"
                } else {
                    line.itemName
                }
                listOf(
                    (idx + 1).toString(),
                    line.itemCode,
                    itemDisplay,
                    line.unit,
                    DateTimeUtils.formatQty(line.quantity),
                    line.unitPrice?.let { DateTimeUtils.formatCurrency(it, currencySymbol) } ?: "-",
                    computedTotal?.let { DateTimeUtils.formatCurrency(it, currencySymbol) } ?: "-"
                )
            }
        } else {
            headers = listOf("م", "الكود", "الصنف", "الوحدة", "الكمية", "ملاحظات الصنف")
            rows = input.lines.mapIndexed { idx, line ->
                listOf(
                    (idx + 1).toString(),
                    line.itemCode,
                    line.itemName,
                    line.unit,
                    DateTimeUtils.formatQty(line.quantity),
                    line.notes.trim().ifBlank { "-" }
                )
            }
        }

        val totalQty = input.lines.sumOf { line ->
            if (isStocktaking) (line.actualQuantity ?: line.quantity) else line.quantity
        }
        val grandTotal = if (hasPricing) {
            input.lines.sumOf { it.lineTotal ?: (it.unitPrice?.times(it.quantity) ?: 0.0) }
        } else {
            null
        }

        val counterpartyRole = when {
            isSupplyLike -> "توقيع المورد / المسلّم"
            isDispatchLike -> "توقيع المستلم"
            else -> "توقيع المستلم / المعني"
        }
        val counterpartyName = buildString {
            append(cleanParty.ifBlank { "........................" })
            if (cleanDepartment.isNotBlank()) append(" ($cleanDepartment)")
        }

        val signatures = listOf(
            DocumentVoucherSignature("توقيع أمين المخزن / المسؤول", responsible),
            DocumentVoucherSignature(counterpartyRole, counterpartyName),
            DocumentVoucherSignature("اعتماد مدير المخازن", "........................")
        )

        return DocumentVoucherModel(
            documentId = input.documentId,
            documentNumber = input.documentNumber,
            documentType = input.documentType,
            documentTypeLabel = typeLabel,
            statusLabel = statusLabel,
            dateText = dateText,
            approvedDateText = approvedDateText,
            warehouseDisplay = warehouseDisplay,
            destinationWarehouseDisplay = destDisplay,
            partyLabel = partyLabel,
            partyValue = cleanParty.takeIf { it.isNotBlank() },
            departmentLabel = departmentLabel,
            departmentValue = cleanDepartment.takeIf { it.isNotBlank() },
            invoiceNumber = cleanInvoice,
            responsibleUser = responsible,
            headers = headers,
            rows = rows,
            totalItemsCount = input.lines.size,
            totalQuantityText = DateTimeUtils.formatQty(totalQty),
            grandTotalText = grandTotal?.let { DateTimeUtils.formatCurrency(it, currencySymbol) },
            notesText = input.notes.trim(),
            cancelReasonText = input.cancelReason.trim().takeIf { it.isNotBlank() },
            signatures = signatures
        )
    }

    suspend fun createDocumentPdf(
        context: Context,
        factoryName: String,
        logoPath: String,
        input: DocumentVoucherInput,
        dateFormat: String,
        timeFormat: String,
        currencySymbol: String
    ): File = withContext(Dispatchers.IO) {
        require(input.lines.isNotEmpty()) { "لا يمكن إنشاء PDF لمستند خالٍ من الأصناف" }

        val model = buildDocumentVoucherModel(input, dateFormat, timeFormat, currencySymbol)
        val stamp = System.currentTimeMillis()
        val filePrefix = safeName("${input.documentType}_${input.documentNumber}")
        val file = File(reportsFolder(context), "${filePrefix}_${stamp}.pdf")
        val document = PdfDocument()
        val logoBitmap = loadLogoBitmap(context, logoPath)

        // A4 Portrait (595 x 842 pt)
        val pageWidth = 595
        val pageHeight = 842
        val contentWidth = pageWidth - PAGE_MARGIN * 2

        val tablePaint = Paint(Paint.ANTI_ALIAS_FLAG)
        val headerPaint = makeTextPaint(context, 9f, Color.WHITE, bold = true)
        val bodyPaint = makeTextPaint(context, 8.8f, textColor, bold = false)
        val labelPaint = makeTextPaint(context, 8.8f, navy, bold = true)
        val valuePaint = makeTextPaint(context, 8.8f, textColor, bold = false)
        val boldTitlePaint = makeTextPaint(context, 15f, navy, bold = true)
        val subTitlePaint = makeTextPaint(context, 11.5f, navy, bold = true)

        val widths = calculateVoucherColumnWidths(model.headers, model.rows, contentWidth, bodyPaint)
        val headerRow = buildPdfRow(model.headers, widths, headerPaint)
        val bodyRows = model.rows.map { buildPdfRow(it, widths, bodyPaint) }

        val firstPageHeaderHeight = drawOrMeasureVoucherHeader(
            context = context,
            canvas = null,
            pageWidth = pageWidth,
            factoryName = factoryName,
            logoBitmap = logoBitmap,
            model = model,
            titlePaint = boldTitlePaint,
            subTitlePaint = subTitlePaint,
            labelPaint = labelPaint,
            valuePaint = valuePaint,
            paint = tablePaint
        )
        val continuationHeaderHeight = 76f
        val footerAreaTop = pageHeight - FOOTER_HEIGHT

        // Pre-measure bottom block (totals + notes + signatures)
        val bottomBlockHeight = drawOrMeasureVoucherBottomBlock(
            context = context,
            canvas = null,
            startY = 0f,
            pageWidth = pageWidth,
            model = model,
            labelPaint = labelPaint,
            valuePaint = valuePaint,
            paint = tablePaint
        )

        // Paginate table rows
        data class PageSpec(
            val isFirstPage: Boolean,
            val rows: List<PdfRow>,
            val includeBottomBlock: Boolean
        )

        val pageSpecs = mutableListOf<PageSpec>()
        var idx = 0
        var isFirst = true
        while (idx < bodyRows.size || isFirst) {
            val topY = if (isFirst) firstPageHeaderHeight else continuationHeaderHeight
            var used = topY + headerRow.height
            val pageRows = mutableListOf<PdfRow>()

            while (idx < bodyRows.size) {
                val nextRow = bodyRows[idx]
                if (pageRows.isNotEmpty() && used + nextRow.height > footerAreaTop - 6f) {
                    break
                }
                pageRows.add(nextRow)
                used += nextRow.height
                idx++
            }

            val allRowsDone = idx >= bodyRows.size
            val fitsBottom = allRowsDone && (used + 10f + bottomBlockHeight <= footerAreaTop)
            pageSpecs.add(PageSpec(isFirst, pageRows, fitsBottom))
            isFirst = false

            if (allRowsDone && !fitsBottom) {
                // Dedicated trailing page for summary/notes/signatures
                pageSpecs.add(PageSpec(isFirstPage = false, rows = emptyList(), includeBottomBlock = true))
                break
            }
            if (allRowsDone) break
        }

        val totalPages = pageSpecs.size

        try {
            pageSpecs.forEachIndexed { pageIndex, spec ->
                val pageInfo = PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageIndex + 1).create()
                val page = document.startPage(pageInfo)
                val canvas = page.canvas
                canvas.drawColor(Color.WHITE)

                // Outer subtle page frame for formal A4 presentation
                tablePaint.color = borderColor
                tablePaint.style = Paint.Style.STROKE
                tablePaint.strokeWidth = 0.8f
                canvas.drawRect(14f, 14f, pageWidth - 14f, pageHeight - 14f, tablePaint)
                tablePaint.style = Paint.Style.FILL

                var y = if (spec.isFirstPage) {
                    drawOrMeasureVoucherHeader(
                        context = context,
                        canvas = canvas,
                        pageWidth = pageWidth,
                        factoryName = factoryName,
                        logoBitmap = logoBitmap,
                        model = model,
                        titlePaint = boldTitlePaint,
                        subTitlePaint = subTitlePaint,
                        labelPaint = labelPaint,
                        valuePaint = valuePaint,
                        paint = tablePaint
                    )
                } else {
                    drawContinuationVoucherHeader(
                        canvas = canvas,
                        pageWidth = pageWidth,
                        factoryName = factoryName,
                        model = model,
                        titlePaint = subTitlePaint,
                        valuePaint = valuePaint,
                        paint = tablePaint
                    )
                    continuationHeaderHeight
                }

                if (spec.rows.isNotEmpty()) {
                    drawTableRow(canvas, headerRow, widths, PAGE_MARGIN, y, true, 0, tablePaint)
                    y += headerRow.height
                    spec.rows.forEachIndexed { rIdx, row ->
                        drawTableRow(canvas, row, widths, PAGE_MARGIN, y, false, rIdx, tablePaint)
                        y += row.height
                    }
                }

                if (spec.includeBottomBlock) {
                    drawOrMeasureVoucherBottomBlock(
                        context = context,
                        canvas = canvas,
                        startY = y + 10f,
                        pageWidth = pageWidth,
                        model = model,
                        labelPaint = labelPaint,
                        valuePaint = valuePaint,
                        paint = tablePaint
                    )
                }

                drawVoucherFooter(
                    context = context,
                    canvas = canvas,
                    pageWidth = pageWidth,
                    pageHeight = pageHeight,
                    pageNumber = pageIndex + 1,
                    pageCount = totalPages,
                    factoryName = factoryName,
                    documentNumber = model.documentNumber,
                    paint = tablePaint
                )
                document.finishPage(page)
            }

            FileOutputStream(file).use { output ->
                document.writeTo(output)
            }
        } finally {
            document.close()
        }

        file
    }

    private fun calculateVoucherColumnWidths(
        headers: List<String>,
        rows: List<List<String>>,
        availableWidth: Float,
        paint: TextPaint
    ): List<Float> {
        val count = headers.size
        if (count == 0) return emptyList()
        if (count == 7) {
            // م، الكود، الصنف، الوحدة، الكمية، السعر/الدفتري، الإجمالي/الفرق
            val ratios = listOf(0.06f, 0.13f, 0.31f, 0.10f, 0.12f, 0.14f, 0.14f)
            return ratios.map { it * availableWidth }
        }
        if (count == 6) {
            // م، الكود، الصنف، الوحدة، الكمية، ملاحظات الصنف
            val ratios = listOf(0.06f, 0.14f, 0.34f, 0.11f, 0.13f, 0.22f)
            return ratios.map { it * availableWidth }
        }
        return calculateColumnWidths(headers, rows, availableWidth, paint)
    }

    private fun drawOrMeasureVoucherHeader(
        context: Context,
        canvas: Canvas?,
        pageWidth: Int,
        factoryName: String,
        logoBitmap: Bitmap?,
        model: DocumentVoucherModel,
        titlePaint: TextPaint,
        subTitlePaint: TextPaint,
        labelPaint: TextPaint,
        valuePaint: TextPaint,
        paint: Paint
    ): Float {
        val rightEdge = pageWidth - PAGE_MARGIN
        val contentWidth = pageWidth - PAGE_MARGIN * 2
        val topBannerBottom = 94f

        if (canvas != null) {
            // Header Accent Strip
            paint.color = navy
            paint.style = Paint.Style.FILL
            canvas.drawRect(PAGE_MARGIN, 22f, rightEdge, 27f, paint)

            // Logo on top-right (RTL)
            if (logoBitmap != null) {
                val logoSize = 54f
                val logoLeft = rightEdge - logoSize
                val logoTop = 34f
                val destRect = RectF(logoLeft, logoTop, logoLeft + logoSize, logoTop + logoSize)
                canvas.drawBitmap(logoBitmap, null, destRect, paint)
            }

            // Factory Name & Document Type Title (right-to-center RTL)
            val titleRightOffset = if (logoBitmap != null) 64f else 0f
            val badgeWidth = 148f
            val titleBoxWidth = (contentWidth - titleRightOffset - badgeWidth - 10f).toInt().coerceAtLeast(160)
            val titleBoxLeft = PAGE_MARGIN + badgeWidth + 10f

            val factoryLayout = makeLayout(
                factoryName.ifBlank { "مصنع براڤو برو للصناعات البلاستيكية" },
                titlePaint,
                titleBoxWidth,
                Layout.Alignment.ALIGN_NORMAL
            )
            canvas.save()
            canvas.translate(titleBoxLeft, 34f)
            factoryLayout.draw(canvas)
            canvas.restore()

            val subText = "مستند ${model.documentTypeLabel}"
            val subLayout = makeLayout(subText, subTitlePaint, titleBoxWidth, Layout.Alignment.ALIGN_NORMAL)
            canvas.save()
            canvas.translate(titleBoxLeft, 34f + factoryLayout.height + 2f)
            subLayout.draw(canvas)
            canvas.restore()

            // Document Number & Status Badge Box on top-left
            val badgeRect = RectF(PAGE_MARGIN, 34f, PAGE_MARGIN + badgeWidth, 88f)
            paint.color = lightBlue
            paint.style = Paint.Style.FILL
            canvas.drawRoundRect(badgeRect, 8f, 8f, paint)
            paint.color = borderColor
            paint.style = Paint.Style.STROKE
            paint.strokeWidth = 0.9f
            canvas.drawRoundRect(badgeRect, 8f, 8f, paint)
            paint.style = Paint.Style.FILL

            val badgeText = "${model.documentNumber}\nالحالة: ${model.statusLabel}"
            val badgeLayout = makeLayout(badgeText, labelPaint, (badgeWidth - 12f).toInt(), Layout.Alignment.ALIGN_CENTER)
            canvas.save()
            canvas.translate(PAGE_MARGIN + 6f, badgeRect.top + max(6f, (badgeRect.height() - badgeLayout.height) / 2f))
            badgeLayout.draw(canvas)
            canvas.restore()
        }

        // Metadata 2-Column RTL Card
        val rightColLines = buildList {
            add("رقم المستند: ${model.documentNumber}")
            add("تاريخ المستند: ${model.dateText}")
            add("المخزن: ${model.warehouseDisplay}")
            model.destinationWarehouseDisplay?.let { add("المخزن الوجهة: $it") }
        }
        val leftColLines = buildList {
            add("نوع العملية: ${model.documentTypeLabel}")
            if (model.partyLabel != null && model.partyValue != null) {
                add("${model.partyLabel}: ${model.partyValue}")
            }
            if (model.departmentLabel != null && model.departmentValue != null) {
                add("${model.departmentLabel}: ${model.departmentValue}")
            }
            model.invoiceNumber?.let { add("رقم الفاتورة: $it") }
            add("المستخدم المسؤول: ${model.responsibleUser}")
            model.approvedDateText?.let { add("تاريخ الاعتماد: $it") }
        }

        val colWidth = ((contentWidth - 24f) / 2f).toInt().coerceAtLeast(120)
        val rightLayout = makeLayout(
            rightColLines.joinToString("\n"),
            valuePaint,
            colWidth,
            Layout.Alignment.ALIGN_NORMAL
        )
        val leftLayout = makeLayout(
            leftColLines.joinToString("\n"),
            valuePaint,
            colWidth,
            Layout.Alignment.ALIGN_NORMAL
        )

        val metaTop = topBannerBottom + 4f
        val metaContentHeight = max(rightLayout.height, leftLayout.height).toFloat()
        val metaHeight = max(62f, metaContentHeight + 16f)
        val metaBottom = metaTop + metaHeight

        if (canvas != null) {
            val metaRect = RectF(PAGE_MARGIN, metaTop, rightEdge, metaBottom)
            paint.color = Color.rgb(248, 250, 253)
            paint.style = Paint.Style.FILL
            canvas.drawRoundRect(metaRect, 8f, 8f, paint)
            paint.color = borderColor
            paint.style = Paint.Style.STROKE
            paint.strokeWidth = 0.8f
            canvas.drawRoundRect(metaRect, 8f, 8f, paint)

            // Center vertical divider inside metadata card
            val midX = PAGE_MARGIN + contentWidth / 2f
            canvas.drawLine(midX, metaTop + 8f, midX, metaBottom - 8f, paint)
            paint.style = Paint.Style.FILL

            // Right column text
            canvas.save()
            canvas.translate(midX + 6f, metaTop + 8f)
            rightLayout.draw(canvas)
            canvas.restore()

            // Left column text
            canvas.save()
            canvas.translate(PAGE_MARGIN + 8f, metaTop + 8f)
            leftLayout.draw(canvas)
            canvas.restore()
        }

        return metaBottom + 10f
    }

    private fun drawContinuationVoucherHeader(
        canvas: Canvas,
        pageWidth: Int,
        factoryName: String,
        model: DocumentVoucherModel,
        titlePaint: TextPaint,
        valuePaint: TextPaint,
        paint: Paint
    ) {
        val rightEdge = pageWidth - PAGE_MARGIN
        val contentWidth = (pageWidth - PAGE_MARGIN * 2).toInt()
        val headerText = "$factoryName  •  ${model.documentTypeLabel} (${model.documentNumber}) - تابع"
        val titleLayout = makeLayout(headerText, titlePaint, contentWidth, Layout.Alignment.ALIGN_CENTER)
        canvas.save()
        canvas.translate(PAGE_MARGIN, 24f)
        titleLayout.draw(canvas)
        canvas.restore()

        val subText = "المخزن: ${model.warehouseDisplay}  •  التاريخ: ${model.dateText}"
        val subLayout = makeLayout(subText, valuePaint, contentWidth, Layout.Alignment.ALIGN_CENTER)
        canvas.save()
        canvas.translate(PAGE_MARGIN, 24f + titleLayout.height + 2f)
        subLayout.draw(canvas)
        canvas.restore()

        paint.color = borderColor
        paint.strokeWidth = 0.8f
        canvas.drawLine(PAGE_MARGIN, 68f, rightEdge, 68f, paint)
    }

    private fun drawOrMeasureVoucherBottomBlock(
        context: Context,
        canvas: Canvas?,
        startY: Float,
        pageWidth: Int,
        model: DocumentVoucherModel,
        labelPaint: TextPaint,
        valuePaint: TextPaint,
        paint: Paint
    ): Float {
        val rightEdge = pageWidth - PAGE_MARGIN
        val contentWidth = pageWidth - PAGE_MARGIN * 2
        var currentY = startY

        // 1. Totals Summary Strip
        val summaryParts = buildList {
            add("عدد الأصناف: ${model.totalItemsCount}")
            add("إجمالي الكميات: ${model.totalQuantityText}")
            model.grandTotalText?.let { add("الإجمالي الكلي: $it") }
        }.joinToString("     |     ")

        val summaryLayout = makeLayout(summaryParts, labelPaint, (contentWidth - 20f).toInt(), Layout.Alignment.ALIGN_CENTER)
        val summaryBoxH = max(30f, summaryLayout.height + 14f)
        if (canvas != null) {
            val rect = RectF(PAGE_MARGIN, currentY, rightEdge, currentY + summaryBoxH)
            paint.color = lightBlue
            paint.style = Paint.Style.FILL
            canvas.drawRoundRect(rect, 6f, 6f, paint)
            paint.color = navy
            paint.style = Paint.Style.STROKE
            paint.strokeWidth = 0.9f
            canvas.drawRoundRect(rect, 6f, 6f, paint)
            paint.style = Paint.Style.FILL

            canvas.save()
            canvas.translate(PAGE_MARGIN + 10f, currentY + max(5f, (summaryBoxH - summaryLayout.height) / 2f))
            summaryLayout.draw(canvas)
            canvas.restore()
        }
        currentY += summaryBoxH + 8f

        // 2. Notes & Cancel Reason (if any)
        val notesContent = buildString {
            append("الملاحظات: ")
            append(model.notesText.ifBlank { "لا توجد ملاحظات" })
            model.cancelReasonText?.let {
                append("\nسبب الإلغاء: $it")
            }
        }
        val notesLayout = makeLayout(notesContent, valuePaint, (contentWidth - 20f).toInt(), Layout.Alignment.ALIGN_NORMAL)
        val notesBoxH = max(32f, notesLayout.height + 14f)
        if (canvas != null) {
            val rect = RectF(PAGE_MARGIN, currentY, rightEdge, currentY + notesBoxH)
            paint.color = Color.WHITE
            paint.style = Paint.Style.FILL
            canvas.drawRoundRect(rect, 6f, 6f, paint)
            paint.color = borderColor
            paint.style = Paint.Style.STROKE
            paint.strokeWidth = 0.8f
            canvas.drawRoundRect(rect, 6f, 6f, paint)
            paint.style = Paint.Style.FILL

            canvas.save()
            canvas.translate(PAGE_MARGIN + 10f, currentY + 7f)
            notesLayout.draw(canvas)
            canvas.restore()
        }
        currentY += notesBoxH + 12f

        // 3. Signatures Row (3 RTL columns: Right -> Center -> Left)
        val sigBoxH = 66f
        val gap = 10f
        val sigCount = model.signatures.size.coerceAtLeast(1)
        val sigColW = (contentWidth - gap * (sigCount - 1)) / sigCount

        if (canvas != null) {
            var xRight = rightEdge
            model.signatures.forEach { sig ->
                val xLeft = xRight - sigColW
                val sigRect = RectF(xLeft, currentY, xRight, currentY + sigBoxH)
                paint.color = Color.rgb(250, 251, 253)
                paint.style = Paint.Style.FILL
                canvas.drawRoundRect(sigRect, 6f, 6f, paint)
                paint.color = borderColor
                paint.style = Paint.Style.STROKE
                paint.strokeWidth = 0.8f
                canvas.drawRoundRect(sigRect, 6f, 6f, paint)
                paint.style = Paint.Style.FILL

                val roleLayout = makeLayout(sig.roleTitle, labelPaint, (sigColW - 12f).toInt(), Layout.Alignment.ALIGN_CENTER)
                val nameLayout = makeLayout(sig.personName, valuePaint, (sigColW - 12f).toInt(), Layout.Alignment.ALIGN_CENTER)

                canvas.save()
                canvas.translate(xLeft + 6f, currentY + 6f)
                roleLayout.draw(canvas)
                canvas.restore()

                canvas.save()
                canvas.translate(xLeft + 6f, currentY + 6f + roleLayout.height + 2f)
                nameLayout.draw(canvas)
                canvas.restore()

                // Signature line at bottom of box
                paint.color = borderColor
                paint.strokeWidth = 0.8f
                canvas.drawLine(xLeft + 16f, currentY + sigBoxH - 12f, xRight - 16f, currentY + sigBoxH - 12f, paint)

                xRight = xLeft - gap
            }
        }
        currentY += sigBoxH
        return currentY - startY
    }

    private fun drawVoucherFooter(
        context: Context,
        canvas: Canvas,
        pageWidth: Int,
        pageHeight: Int,
        pageNumber: Int,
        pageCount: Int,
        factoryName: String,
        documentNumber: String,
        paint: Paint
    ) {
        paint.color = Color.GRAY
        paint.textSize = 8.5f
        paint.typeface = loadTypeface(context, bold = false)
        paint.textAlign = Paint.Align.CENTER
        canvas.drawText(
            "مستند $documentNumber  •  $factoryName  •  صفحة $pageNumber من $pageCount",
            pageWidth / 2f,
            pageHeight - 20f,
            paint
        )
    }

    fun previewPdf(context: Context, file: File, chooserTitle: String = "معاينة المستند"): Boolean {
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "application/pdf")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        return try {
            context.startActivity(Intent.createChooser(intent, chooserTitle))
            true
        } catch (_: ActivityNotFoundException) {
            false
        }
    }

    fun printPdf(context: Context, file: File) {
        require(file.exists() && file.extension.equals("pdf", true)) {
            "ملف PDF غير موجود"
        }
        val printManager = context.getSystemService(Context.PRINT_SERVICE) as PrintManager
        val adapter = object : PrintDocumentAdapter() {
            override fun onLayout(
                oldAttributes: PrintAttributes?,
                newAttributes: PrintAttributes?,
                cancellationSignal: CancellationSignal?,
                callback: LayoutResultCallback?,
                extras: Bundle?
            ) {
                if (cancellationSignal?.isCanceled == true) {
                    callback?.onLayoutCancelled()
                    return
                }
                val info = PrintDocumentInfo.Builder(file.name)
                    .setContentType(PrintDocumentInfo.CONTENT_TYPE_DOCUMENT)
                    .setPageCount(PrintDocumentInfo.PAGE_COUNT_UNKNOWN)
                    .build()
                callback?.onLayoutFinished(info, true)
            }

            override fun onWrite(
                pages: Array<out PageRange>?,
                destination: ParcelFileDescriptor?,
                cancellationSignal: CancellationSignal?,
                callback: WriteResultCallback?
            ) {
                if (destination == null) {
                    callback?.onWriteFailed("وجهة الطباعة غير متاحة")
                    return
                }
                if (cancellationSignal?.isCanceled == true) {
                    callback?.onWriteCancelled()
                    return
                }
                try {
                    FileInputStream(file).use { input ->
                        FileOutputStream(destination.fileDescriptor).use { output ->
                            input.copyTo(output)
                            output.flush()
                        }
                    }
                    callback?.onWriteFinished(arrayOf(PageRange.ALL_PAGES))
                } catch (e: Exception) {
                    callback?.onWriteFailed(e.message ?: "تعذرت قراءة ملف PDF")
                }
            }
        }
        val a4Attributes = PrintAttributes.Builder()
            .setMediaSize(PrintAttributes.MediaSize.ISO_A4)
            .build()
        printManager.print(safeName(file.nameWithoutExtension), adapter, a4Attributes)
    }

    fun buildShareFileIntent(
        context: Context,
        file: File,
        shareSubject: String = "",
        chooserTitle: String = "مشاركة المستند"
    ): Intent {
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        val mimeType = when (file.extension.lowercase()) {
            "pdf" -> "application/pdf"
            "xlsx" -> "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"
            else -> "*/*"
        }
        val sendIntent = Intent(Intent.ACTION_SEND).apply {
            type = mimeType
            putExtra(Intent.EXTRA_STREAM, uri)
            clipData = ClipData.newUri(context.contentResolver, chooserTitle, uri)
            if (shareSubject.isNotBlank()) {
                putExtra(Intent.EXTRA_SUBJECT, shareSubject)
                putExtra(Intent.EXTRA_TEXT, shareSubject)
            }
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        return Intent.createChooser(sendIntent, chooserTitle).apply {
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
    }

    fun shareFile(
        context: Context,
        file: File,
        shareSubject: String = "",
        chooserTitle: String = "مشاركة المستند"
    ) {
        context.startActivity(buildShareFileIntent(context, file, shareSubject, chooserTitle))
    }

    suspend fun saveToUri(context: Context, sourceFile: File, destinationUri: Uri) = withContext(Dispatchers.IO) {
        require(sourceFile.exists()) { "الملف المراد حفظه غير موجود" }
        context.contentResolver.openOutputStream(destinationUri)?.use { output ->
            sourceFile.inputStream().use { input -> input.copyTo(output) }
        } ?: throw IllegalStateException("تعذر فتح مسار الحفظ")
    }
}
