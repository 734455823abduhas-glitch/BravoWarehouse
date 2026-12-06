package com.bravo.warehouse.ui.components

import android.graphics.Bitmap
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.Cancel
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.Print
import androidx.compose.material.icons.filled.SaveAlt
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.bravo.warehouse.data.dao.DocumentWithLines
import com.bravo.warehouse.data.entity.FactorySettingsEntity
import com.bravo.warehouse.data.entity.ItemEntity
import com.bravo.warehouse.data.entity.StockMovementEntity
import com.bravo.warehouse.data.entity.UserEntity
import com.bravo.warehouse.data.entity.WarehouseEntity
import com.bravo.warehouse.data.model.DocumentStatus
import com.bravo.warehouse.data.model.DocumentType
import com.bravo.warehouse.data.model.MovementType
import com.bravo.warehouse.ui.theme.BravoRed
import com.bravo.warehouse.ui.theme.BravoTheme
import com.bravo.warehouse.util.DateTimeUtils
import com.bravo.warehouse.util.ReportExportUtils
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

/**
 * Converts a single [DocumentWithLines] into an isolated [ReportExportUtils.DocumentVoucherInput]
 * containing only that operation's lines and metadata.
 */
fun toVoucherInput(
    docWithLines: DocumentWithLines,
    itemMap: Map<Long, ItemEntity>,
    warehouseMap: Map<Long, WarehouseEntity>
): ReportExportUtils.DocumentVoucherInput {
    val d = docWithLines.document
    val wh = warehouseMap[d.warehouseId]
    val destWh = d.destinationWarehouseId?.let { warehouseMap[it] }
    return ReportExportUtils.DocumentVoucherInput(
        documentId = d.id,
        documentNumber = d.documentNumber,
        documentType = d.documentType,
        status = d.status,
        documentDate = d.documentDate,
        warehouseName = wh?.name ?: "مخزن #${d.warehouseId}",
        warehouseCode = wh?.code ?: "",
        destinationWarehouseName = destWh?.name ?: d.destinationWarehouseId?.let { "مخزن #$it" },
        destinationWarehouseCode = destWh?.code,
        partyName = d.partyName,
        department = d.department,
        invoiceNumber = d.invoiceNumber,
        notes = d.notes,
        createdBy = d.createdBy,
        approvedAt = d.approvedAt,
        cancelReason = d.cancelReason,
        lines = docWithLines.lines.map { line ->
            val item = itemMap[line.itemId]
            ReportExportUtils.DocumentVoucherLineInput(
                itemCode = item?.code ?: "#${line.itemId}",
                itemName = item?.name ?: "صنف #${line.itemId}",
                unit = item?.unit ?: "",
                quantity = line.quantity,
                unitPrice = line.unitPrice,
                lineTotal = line.lineTotal,
                systemQuantity = line.systemQuantity,
                actualQuantity = line.actualQuantity,
                notes = line.notes
            )
        }
    )
}

@Stable
class SingleDocumentPdfController(
    val isBusy: Boolean,
    val openPreviewAndPrint: (DocumentWithLines) -> Unit,
    val sharePdf: (DocumentWithLines) -> Unit
)

/**
 * Coordinates single-document PDF creation, in-app A4 preview/print, and sharing
 * across Supply, Dispatch, Documents, Dashboard, and Reports screens.
 */
@Composable
fun rememberSingleDocumentPdfController(
    itemMap: Map<Long, ItemEntity>,
    warehouseMap: Map<Long, WarehouseEntity>,
    settings: FactorySettingsEntity,
    activeUser: UserEntity,
    onFeedback: (message: String, isError: Boolean) -> Unit
): SingleDocumentPdfController {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var isBusy by remember { mutableStateOf(false) }
    var previewDoc by remember { mutableStateOf<DocumentWithLines?>(null) }
    var previewModel by remember { mutableStateOf<ReportExportUtils.DocumentVoucherModel?>(null) }
    var previewFile by remember { mutableStateOf<File?>(null) }
    var pendingSaveFile by remember { mutableStateOf<File?>(null) }

    val savePdfLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/pdf")
    ) { uri ->
        val file = pendingSaveFile
        if (uri != null && file != null) {
            scope.launch {
                try {
                    ReportExportUtils.saveToUri(context, file, uri)
                    onFeedback("تم حفظ نسخة PDF للمستند بنجاح", false)
                } catch (e: Exception) {
                    onFeedback(e.message ?: "تعذر حفظ ملف PDF", true)
                }
            }
        }
        pendingSaveFile = null
    }

    fun generateSingleDocPdf(
        docWithLines: DocumentWithLines,
        onReady: (File, ReportExportUtils.DocumentVoucherModel) -> Unit
    ) {
        if (!activeUser.canExportReports) {
            onFeedback("ليس لديك صلاحية طباعة أو مشاركة المستندات", true)
            return
        }
        if (docWithLines.lines.isEmpty()) {
            onFeedback("لا يمكن إنشاء PDF لمستند خالٍ من الأصناف", true)
            return
        }
        if (isBusy) return
        scope.launch {
            isBusy = true
            try {
                val input = toVoucherInput(docWithLines, itemMap, warehouseMap)
                val model = ReportExportUtils.buildDocumentVoucherModel(
                    input = input,
                    dateFormat = settings.dateFormat,
                    timeFormat = settings.timeFormat,
                    currencySymbol = settings.currencySymbol
                )
                val file = ReportExportUtils.createDocumentPdf(
                    context = context,
                    factoryName = settings.factoryName,
                    logoPath = settings.logoPath,
                    input = input,
                    dateFormat = settings.dateFormat,
                    timeFormat = settings.timeFormat,
                    currencySymbol = settings.currencySymbol
                )
                onReady(file, model)
            } catch (e: Exception) {
                onFeedback(e.message ?: "تعذر إنشاء مستند PDF", true)
            } finally {
                isBusy = false
            }
        }
    }

    val openPreviewAndPrint: (DocumentWithLines) -> Unit = { docWithLines ->
        generateSingleDocPdf(docWithLines) { file, model ->
            previewDoc = docWithLines
            previewModel = model
            previewFile = file
        }
    }

    val sharePdf: (DocumentWithLines) -> Unit = { docWithLines ->
        generateSingleDocPdf(docWithLines) { file, model ->
            val subject = "${model.documentTypeLabel} رقم ${model.documentNumber} - ${settings.factoryName}"
            try {
                ReportExportUtils.shareFile(
                    context = context,
                    file = file,
                    shareSubject = subject,
                    chooserTitle = "مشاركة مستند ${model.documentNumber} (PDF)"
                )
            } catch (e: Exception) {
                onFeedback(e.message ?: "تعذر فتح تطبيقات المشاركة", true)
            }
        }
    }

    val currentPreviewFile = previewFile
    val currentPreviewModel = previewModel
    val currentPreviewDoc = previewDoc
    if (currentPreviewFile != null && currentPreviewModel != null && currentPreviewDoc != null) {
        DocumentPdfPreviewDialog(
            pdfFile = currentPreviewFile,
            model = currentPreviewModel,
            settings = settings,
            onPrint = {
                try {
                    ReportExportUtils.printPdf(context, currentPreviewFile)
                } catch (e: Exception) {
                    onFeedback(e.message ?: "تعذر إرسال المستند للطباعة", true)
                }
            },
            onShare = {
                try {
                    val subject = "${currentPreviewModel.documentTypeLabel} رقم ${currentPreviewModel.documentNumber} - ${settings.factoryName}"
                    ReportExportUtils.shareFile(
                        context = context,
                        file = currentPreviewFile,
                        shareSubject = subject,
                        chooserTitle = "مشاركة مستند ${currentPreviewModel.documentNumber} (PDF)"
                    )
                } catch (e: Exception) {
                    onFeedback(e.message ?: "تعذر مشاركة ملف PDF", true)
                }
            },
            onOpenExternal = {
                val opened = ReportExportUtils.previewPdf(
                    context = context,
                    file = currentPreviewFile,
                    chooserTitle = "فتح مستند ${currentPreviewModel.documentNumber}"
                )
                if (!opened) {
                    onFeedback("لا يوجد تطبيق عارض PDF خارجي؛ يمكنك الطباعة أو الحفظ مباشرة من المعاينة.", false)
                }
            },
            onSaveCopy = {
                pendingSaveFile = currentPreviewFile
                savePdfLauncher.launch("${currentPreviewModel.documentNumber}.pdf")
            },
            onDismiss = {
                previewFile = null
                previewModel = null
                previewDoc = null
            }
        )
    }

    return remember(isBusy) {
        SingleDocumentPdfController(
            isBusy = isBusy,
            openPreviewAndPrint = openPreviewAndPrint,
            sharePdf = sharePdf
        )
    }
}

/**
 * Reusable log card with 3 independent buttons: Details, Preview & Print, Share PDF.
 */
@Composable
fun DocumentOperationLogCard(
    docWithLines: DocumentWithLines,
    itemMap: Map<Long, ItemEntity>,
    warehouseMap: Map<Long, WarehouseEntity>,
    settings: FactorySettingsEntity,
    isPdfBusy: Boolean = false,
    onViewDetails: () -> Unit,
    onPreviewAndPrint: () -> Unit,
    onSharePdf: () -> Unit
) {
    val colors = BravoTheme.colors
    val d = docWithLines.document
    val whName = warehouseMap[d.warehouseId]?.name ?: "مخزن #${d.warehouseId}"
    val destName = d.destinationWarehouseId?.let { warehouseMap[it]?.name ?: "مخزن #$it" }
    val totalQty = docWithLines.lines.sumOf {
        if (d.documentType == DocumentType.STOCKTAKING) (it.actualQuantity ?: it.quantity) else it.quantity
    }
    val pricedTotal = docWithLines.lines
        .mapNotNull { it.lineTotal ?: it.unitPrice?.times(it.quantity) }
        .takeIf { it.isNotEmpty() }
        ?.sum()

    val cardAccent = when (d.documentType) {
        DocumentType.SUPPLY -> colors.green
        DocumentType.DISPATCH -> colors.red
        DocumentType.RETURN_SUPPLY, DocumentType.RETURN_DISPATCH -> colors.amber
        else -> colors.navyAccent
    }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onViewDetails() }
            .testTag("doc_card_${d.documentNumber}"),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = colors.surface),
        border = BorderStroke(1.dp, colors.border),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(3.dp)
                    .background(cardAccent)
            )
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = d.documentNumber,
                        style = MaterialTheme.typography.titleMedium,
                        color = colors.navyText,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = DocumentType.label(d.documentType) +
                            if (destName != null) " ($whName ⬅ $destName)" else " • $whName",
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.muted
                    )
                }
                DocumentStatusBadge(d.status)
            }

            val partyLabel = when (d.documentType) {
                DocumentType.SUPPLY, DocumentType.RETURN_SUPPLY -> "المورد"
                DocumentType.DISPATCH, DocumentType.RETURN_DISPATCH -> "المستلم"
                else -> "الجهة"
            }
            if (d.partyName.isNotBlank() || d.department.isNotBlank() || d.invoiceNumber.isNotBlank()) {
                val infoText = buildList {
                    if (d.partyName.isNotBlank()) add("$partyLabel: ${d.partyName}")
                    if (d.department.isNotBlank()) add("الجهة/القسم: ${d.department}")
                    if (d.invoiceNumber.isNotBlank()) add("فاتورة: ${d.invoiceNumber}")
                }.joinToString("  •  ")
                Text(
                    text = infoText,
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.onSurface
                )
            }

            val itemsPreview = docWithLines.lines.take(2).joinToString("، ") { line ->
                val item = itemMap[line.itemId]
                "${item?.name ?: "#${line.itemId}"} (${DateTimeUtils.formatQty(line.quantity)} ${item?.unit ?: ""})"
            }.let { base ->
                if (docWithLines.lines.size > 2) "$base ..." else base
            }
            if (itemsPreview.isNotBlank()) {
                Text(
                    text = itemsPreview,
                    style = MaterialTheme.typography.labelMedium,
                    color = colors.muted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "${docWithLines.lines.size} أصناف • إجمالي ${DateTimeUtils.formatQty(totalQty)}" +
                        if (pricedTotal != null) " • ${DateTimeUtils.formatCurrency(pricedTotal, settings.currencySymbol)}" else "",
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.navyText,
                    fontWeight = FontWeight.Medium
                )
                Text(
                    text = DateTimeUtils.formatDateTime(d.documentDate, settings.dateFormat, settings.timeFormat),
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.muted
                )
            }

            if (d.createdBy.isNotBlank()) {
                Text(
                    text = "المسؤول: ${d.createdBy}",
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.muted
                )
            }

            if (d.status == DocumentStatus.CANCELLED && d.cancelReason.isNotBlank()) {
                StatusBadge(
                    text = "سبب الإلغاء: ${d.cancelReason}",
                    containerColor = colors.redContainer,
                    contentColor = colors.red
                )
            }

            HorizontalDivider(color = colors.divider)

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(
                    onClick = onViewDetails,
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 52.dp)
                        .testTag("doc_details_btn_${d.documentNumber}"),
                    shape = RoundedCornerShape(10.dp),
                    contentPadding = PaddingValues(horizontal = 4.dp, vertical = 6.dp),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = colors.navyText),
                    border = BorderStroke(1.dp, colors.border)
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Icon(Icons.Default.Visibility, contentDescription = null, modifier = Modifier.size(18.dp))
                        Text(
                            text = "التفاصيل",
                            fontSize = 11.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                FilledTonalButton(
                    enabled = !isPdfBusy && docWithLines.lines.isNotEmpty(),
                    onClick = onPreviewAndPrint,
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 52.dp)
                        .testTag("doc_print_btn_${d.documentNumber}"),
                    shape = RoundedCornerShape(10.dp),
                    contentPadding = PaddingValues(horizontal = 4.dp, vertical = 6.dp),
                    colors = ButtonDefaults.filledTonalButtonColors(
                        containerColor = colors.surfaceVariant,
                        contentColor = colors.navyText
                    )
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Icon(Icons.Default.Print, contentDescription = null, modifier = Modifier.size(18.dp))
                        Text(
                            text = "معاينة وطباعة",
                            fontSize = 11.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                Button(
                    enabled = !isPdfBusy && docWithLines.lines.isNotEmpty(),
                    onClick = onSharePdf,
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 52.dp)
                        .testTag("doc_share_btn_${d.documentNumber}"),
                    shape = RoundedCornerShape(10.dp),
                    contentPadding = PaddingValues(horizontal = 4.dp, vertical = 6.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = colors.greenButton,
                        contentColor = Color.White
                    )
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                        Text(
                            text = "مشاركة PDF",
                            fontSize = 11.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}
}

/**
 * Full-featured Movement/Document Details Dialog with direct Print/Preview & Share PDF buttons.
 */
@Composable
fun DocumentDetailVoucherDialog(
    detail: DocumentWithLines,
    movements: List<StockMovementEntity>,
    itemMap: Map<Long, ItemEntity>,
    warehouseMap: Map<Long, WarehouseEntity>,
    settings: FactorySettingsEntity,
    activeUser: UserEntity,
    isPdfBusy: Boolean = false,
    onPreviewAndPrint: (DocumentWithLines) -> Unit,
    onSharePdf: (DocumentWithLines) -> Unit,
    onDismiss: () -> Unit,
    onEditDraft: ((documentType: String, documentId: Long) -> Unit)? = null,
    onApproveDraft: ((DocumentWithLines) -> Unit)? = null,
    onDeleteDraft: ((DocumentWithLines) -> Unit)? = null,
    onCancelApproved: ((DocumentWithLines) -> Unit)? = null
) {
    val colors = BravoTheme.colors
    val d = detail.document
    val whName = warehouseMap[d.warehouseId]?.name ?: "#${d.warehouseId}"
    val destName = d.destinationWarehouseId?.let { warehouseMap[it]?.name ?: "#$it" }
    val isSupplyLike = d.documentType == DocumentType.SUPPLY || d.documentType == DocumentType.RETURN_SUPPLY
    val isDispatchLike = d.documentType == DocumentType.DISPATCH || d.documentType == DocumentType.RETURN_DISPATCH
    val totalQty = detail.lines.sumOf {
        if (d.documentType == DocumentType.STOCKTAKING) (it.actualQuantity ?: it.quantity) else it.quantity
    }
    val pricedTotal = detail.lines
        .mapNotNull { it.lineTotal ?: it.unitPrice?.times(it.quantity) }
        .takeIf { it.isNotEmpty() }
        ?.sum()

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = colors.surface,
        title = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(d.documentNumber, color = colors.navyText, fontWeight = FontWeight.Bold)
                    Text(
                        text = DocumentType.label(d.documentType),
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.muted
                    )
                }
                DocumentStatusBadge(d.status)
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 460.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = colors.surfaceVariant.copy(alpha = 0.45f),
                    border = BorderStroke(1.dp, colors.border.copy(alpha = 0.7f))
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = "التاريخ: ${DateTimeUtils.formatDateTime(d.documentDate, settings.dateFormat, settings.timeFormat)}",
                            style = MaterialTheme.typography.bodySmall
                        )
                        Text(
                            text = if (destName != null) "من مخزن: $whName ⬅ إلى مخزن: $destName" else "المخزن: $whName",
                            style = MaterialTheme.typography.bodySmall
                        )
                        if (d.partyName.isNotBlank()) {
                            val partyLabel = when {
                                isSupplyLike -> "المورد"
                                isDispatchLike -> "المستلم"
                                else -> "الجهة"
                            }
                            Text("$partyLabel: ${d.partyName}", style = MaterialTheme.typography.bodySmall)
                        }
                        if (d.department.isNotBlank()) {
                            Text("القسم / الجهة: ${d.department}", style = MaterialTheme.typography.bodySmall)
                        }
                        if (d.invoiceNumber.isNotBlank()) {
                            Text("رقم الفاتورة: ${d.invoiceNumber}", style = MaterialTheme.typography.bodySmall)
                        }
                        if (d.createdBy.isNotBlank()) {
                            Text("المسؤول: ${d.createdBy}", style = MaterialTheme.typography.bodySmall)
                        }
                        d.approvedAt?.let {
                            Text(
                                text = "تاريخ الاعتماد: ${DateTimeUtils.formatDateTime(it, settings.dateFormat, settings.timeFormat)}",
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                        if (d.notes.isNotBlank()) {
                            Text("ملاحظات: ${d.notes}", style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }

                if (d.status == DocumentStatus.APPROVED) {
                    StatusBadge(
                        text = "المستند معتمد ومقفل ضد التعديل المباشر",
                        containerColor = colors.amberContainer,
                        contentColor = colors.amber
                    )
                } else if (d.status == DocumentStatus.CANCELLED && d.cancelReason.isNotBlank()) {
                    StatusBadge(
                        text = "ملغي: ${d.cancelReason}",
                        containerColor = colors.redContainer,
                        contentColor = colors.red
                    )
                }

                // Direct Single-Document Print & Share inside Movement/Document Detail Screen
                if (activeUser.canExportReports && detail.lines.isNotEmpty()) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        FilledTonalButton(
                            enabled = !isPdfBusy,
                            onClick = { onPreviewAndPrint(detail) },
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("detail_print_pdf_btn"),
                            shape = RoundedCornerShape(10.dp),
                            colors = ButtonDefaults.filledTonalButtonColors(
                                containerColor = colors.surfaceVariant,
                                contentColor = colors.navyText
                            )
                        ) {
                            Icon(Icons.Default.Print, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("معاينة وطباعة", fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }

                        Button(
                            enabled = !isPdfBusy,
                            onClick = { onSharePdf(detail) },
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("detail_share_pdf_btn"),
                            shape = RoundedCornerShape(10.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = colors.greenButton,
                                contentColor = Color.White
                            )
                        ) {
                            Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("مشاركة PDF", fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }

                HorizontalDivider(color = colors.border)
                Text("الأصناف (${detail.lines.size}):", style = MaterialTheme.typography.titleSmall, color = colors.navyText)
                detail.lines.forEachIndexed { idx, line ->
                    val item = itemMap[line.itemId]
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = colors.surfaceVariant.copy(alpha = 0.5f)
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(8.dp),
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Text(
                                text = "${idx + 1}. ${item?.name ?: "صنف #${line.itemId}"} (${item?.code ?: "#${line.itemId}"})",
                                style = MaterialTheme.typography.titleSmall,
                                color = colors.navyText
                            )
                            if (d.documentType == DocumentType.STOCKTAKING && line.systemQuantity != null && line.actualQuantity != null) {
                                Text(
                                    text = "دفتري: ${DateTimeUtils.formatQty(line.systemQuantity)} | فعلي: ${DateTimeUtils.formatQty(line.actualQuantity)} ${item?.unit ?: ""}",
                                    style = MaterialTheme.typography.bodySmall
                                )
                            } else {
                                Text(
                                    text = buildString {
                                        append("الكمية: ${DateTimeUtils.formatQty(line.quantity)} ${item?.unit ?: ""}")
                                        line.unitPrice?.let { append(" • السعر: ${DateTimeUtils.formatCurrency(it, settings.currencySymbol)}") }
                                        line.lineTotal?.let { append(" • الإجمالي: ${DateTimeUtils.formatCurrency(it, settings.currencySymbol)}") }
                                    },
                                    style = MaterialTheme.typography.bodySmall
                                )
                            }
                            if (line.notes.isNotBlank()) {
                                Text("ملاحظة: ${line.notes}", style = MaterialTheme.typography.labelSmall, color = colors.muted)
                            }
                        }
                    }
                }

                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = colors.greenContainer
                ) {
                    Text(
                        text = buildString {
                            append("إجمالي الكميات: ${DateTimeUtils.formatQty(totalQty)}")
                            if (pricedTotal != null) {
                                append("  •  الإجمالي الكلي: ${DateTimeUtils.formatCurrency(pricedTotal, settings.currencySymbol)}")
                            }
                        },
                        style = MaterialTheme.typography.labelMedium,
                        color = colors.green,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 10.dp, vertical = 8.dp)
                    )
                }

                if (movements.isNotEmpty()) {
                    HorizontalDivider(color = colors.border)
                    Text("القيود المخزنية المسجلة (${movements.size}):", style = MaterialTheme.typography.titleSmall, color = colors.navyText)
                    movements.forEach { mov ->
                        val item = itemMap[mov.itemId]
                        val wh = warehouseMap[mov.warehouseId]
                        Text(
                            text = "• ${MovementType.label(mov.movementType)}: ${item?.name ?: "#${mov.itemId}"} (${DateTimeUtils.formatQty(mov.quantity)}) في ${wh?.name ?: ""}",
                            style = MaterialTheme.typography.bodySmall,
                            color = if (MovementType.isIncoming(mov.movementType)) colors.green else colors.red
                        )
                    }
                }

                if (d.status == DocumentStatus.DRAFT && (onEditDraft != null || onApproveDraft != null || onDeleteDraft != null)) {
                    HorizontalDivider(color = colors.border)
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        if (onEditDraft != null) {
                            OutlinedButton(
                                onClick = {
                                    onDismiss()
                                    onEditDraft(d.documentType, d.id)
                                },
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(10.dp),
                                colors = ButtonDefaults.outlinedButtonColors(contentColor = colors.navyText),
                                border = BorderStroke(1.dp, colors.border)
                            ) {
                                Icon(Icons.Default.Edit, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("فتح وتعديل المسودة")
                            }
                        }
                        if (activeUser.canApproveDocuments && onApproveDraft != null) {
                            Button(
                                onClick = { onApproveDraft(detail) },
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(10.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = colors.greenButton,
                                    contentColor = Color.White
                                )
                            ) {
                                Icon(Icons.Default.CheckCircle, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("اعتماد المسودة")
                            }
                        }
                        if (onDeleteDraft != null) {
                            OutlinedButton(
                                onClick = { onDeleteDraft(detail) },
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(10.dp),
                                colors = ButtonDefaults.outlinedButtonColors(contentColor = colors.red),
                                border = BorderStroke(1.dp, colors.red.copy(alpha = 0.5f))
                            ) {
                                Icon(Icons.Default.Delete, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("حذف المسودة")
                            }
                        }
                    }
                } else if (d.status == DocumentStatus.APPROVED && activeUser.canCancelDocuments && onCancelApproved != null) {
                    HorizontalDivider(color = colors.border)
                    OutlinedButton(
                        onClick = { onCancelApproved(detail) },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(10.dp),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = colors.red),
                        border = BorderStroke(1.dp, colors.red.copy(alpha = 0.5f))
                    ) {
                        Icon(Icons.Default.Cancel, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("إلغاء المستند (تسجيل قيود عكسية)")
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("إغلاق") }
        }
    )
}

/**
 * In-app A4 Arabic RTL PDF Preview modal rendered using Android's PdfRenderer
 * with fallback structured voucher preview, Print (A4), Share PDF, Open External, and Save actions.
 */
@Composable
fun DocumentPdfPreviewDialog(
    pdfFile: File,
    model: ReportExportUtils.DocumentVoucherModel,
    settings: FactorySettingsEntity,
    onPrint: () -> Unit,
    onShare: () -> Unit,
    onOpenExternal: () -> Unit,
    onSaveCopy: () -> Unit,
    onDismiss: () -> Unit
) {
    val colors = BravoTheme.colors
    var renderedPages by remember(pdfFile.absolutePath) { mutableStateOf<List<Bitmap>>(emptyList()) }
    var isRendering by remember(pdfFile.absolutePath) { mutableStateOf(true) }
    var renderUnavailable by remember(pdfFile.absolutePath) { mutableStateOf(false) }

    LaunchedEffect(pdfFile.absolutePath) {
        isRendering = true
        renderUnavailable = false
        val bitmaps = withContext(Dispatchers.IO) {
            val out = mutableListOf<Bitmap>()
            var pfd: ParcelFileDescriptor? = null
            var renderer: PdfRenderer? = null
            try {
                pfd = ParcelFileDescriptor.open(pdfFile, ParcelFileDescriptor.MODE_READ_ONLY)
                renderer = PdfRenderer(pfd)
                for (i in 0 until renderer.pageCount) {
                    val page = renderer.openPage(i)
                    try {
                        val targetW = 1080
                        val targetH = ((page.height.toFloat() / page.width.toFloat().coerceAtLeast(1f)) * targetW)
                            .toInt()
                            .coerceAtLeast(1400)
                        val bmp = Bitmap.createBitmap(targetW, targetH, Bitmap.Config.ARGB_8888)
                        bmp.eraseColor(android.graphics.Color.WHITE)
                        page.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                        out.add(bmp)
                    } finally {
                        page.close()
                    }
                }
            } catch (_: Throwable) {
                out.forEach { it.recycle() }
                out.clear()
                return@withContext null
            } finally {
                try { renderer?.close() } catch (_: Exception) {}
                try { pfd?.close() } catch (_: Exception) {}
            }
            out
        }
        if (bitmaps == null || bitmaps.isEmpty()) {
            renderUnavailable = true
            renderedPages = emptyList()
        } else {
            renderedPages = bitmaps
        }
        isRendering = false
    }

    DisposableEffect(pdfFile.absolutePath) {
        onDispose {
            renderedPages.forEach { bmp ->
                if (!bmp.isRecycled) bmp.recycle()
            }
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 12.dp, vertical = 20.dp)
                .testTag("doc_pdf_preview_dialog"),
            shape = RoundedCornerShape(20.dp),
            color = colors.background
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                // Onyx Pro Gradient Header
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(Brush.horizontalGradient(colors.topBarGradient))
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.PictureAsPdf,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(24.dp)
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "معاينة مستند A4 • ${model.documentNumber}",
                                style = MaterialTheme.typography.titleMedium,
                                color = Color.White,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            val pageSubtitle = when {
                                renderedPages.isNotEmpty() -> "${model.documentTypeLabel} • ${renderedPages.size} صفحة"
                                else -> model.documentTypeLabel
                            }
                            Text(
                                text = pageSubtitle,
                                style = MaterialTheme.typography.bodySmall,
                                color = Color.White.copy(alpha = 0.8f)
                            )
                        }
                        IconButton(
                            onClick = onDismiss,
                            modifier = Modifier.minimumInteractiveComponentSize()
                        ) {
                            Icon(Icons.Default.Close, contentDescription = "إغلاق المعاينة", tint = Color.White)
                        }
                    }
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(3.dp)
                            .background(BravoRed)
                    )
                }

                // Body (Rendered A4 Pages or Structured Fallback)
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 10.dp)
                ) {
                    when {
                        isRendering -> {
                            Column(
                                modifier = Modifier.align(Alignment.Center),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                CircularProgressIndicator(color = colors.navyAccent)
                                Text("جاري تجهيز معاينة PDF...", color = colors.muted)
                            }
                        }

                        !renderUnavailable && renderedPages.isNotEmpty() -> {
                            LazyColumn(
                                modifier = Modifier.fillMaxSize(),
                                verticalArrangement = Arrangement.spacedBy(12.dp),
                                contentPadding = PaddingValues(bottom = 8.dp)
                            ) {
                                itemsIndexed(renderedPages) { index, bitmap ->
                                    Card(
                                        modifier = Modifier.fillMaxWidth(),
                                        shape = RoundedCornerShape(10.dp),
                                        colors = CardDefaults.cardColors(containerColor = colors.surface),
                                        border = BorderStroke(1.dp, colors.border),
                                        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
                                    ) {
                                        Column {
                                            Image(
                                                bitmap = bitmap.asImageBitmap(),
                                                contentDescription = "صفحة PDF رقم ${index + 1}",
                                                contentScale = ContentScale.FillWidth,
                                                modifier = Modifier.fillMaxWidth()
                                            )
                                            Text(
                                                text = "صفحة ${index + 1} من ${renderedPages.size}",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = colors.muted,
                                                textAlign = TextAlign.Center,
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .padding(vertical = 4.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        else -> {
                            // Structured Digital Voucher Preview Fallback
                            LazyColumn(
                                modifier = Modifier.fillMaxSize(),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                item {
                                    Card(
                                        modifier = Modifier.fillMaxWidth(),
                                        shape = RoundedCornerShape(14.dp),
                                        colors = CardDefaults.cardColors(containerColor = colors.surface),
                                        border = BorderStroke(1.dp, colors.border)
                                    ) {
                                        Column(
                                            modifier = Modifier.padding(14.dp),
                                            verticalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                                            ) {
                                                FactoryLogoImage(logoPath = settings.logoPath, size = 44.dp)
                                                Column(modifier = Modifier.weight(1f)) {
                                                    Text(settings.factoryName, style = MaterialTheme.typography.titleMedium, color = colors.navyText)
                                                    Text("مستند ${model.documentTypeLabel} (${model.documentNumber})", style = MaterialTheme.typography.bodySmall, color = colors.muted)
                                                }
                                            }
                                            HorizontalDivider(color = colors.border)
                                            Text("التاريخ: ${model.dateText}", style = MaterialTheme.typography.bodySmall)
                                            Text("المخزن: ${model.warehouseDisplay}", style = MaterialTheme.typography.bodySmall)
                                            model.destinationWarehouseDisplay?.let { Text("إلى مخزن: $it", style = MaterialTheme.typography.bodySmall) }
                                            if (model.partyLabel != null && model.partyValue != null) {
                                                Text("${model.partyLabel}: ${model.partyValue}", style = MaterialTheme.typography.bodySmall)
                                            }
                                            if (model.departmentLabel != null && model.departmentValue != null) {
                                                Text("${model.departmentLabel}: ${model.departmentValue}", style = MaterialTheme.typography.bodySmall)
                                            }
                                            model.invoiceNumber?.let { Text("رقم الفاتورة: $it", style = MaterialTheme.typography.bodySmall) }
                                            Text("المسؤول: ${model.responsibleUser}", style = MaterialTheme.typography.bodySmall)
                                            HorizontalDivider(color = colors.border)
                                            model.rows.forEach { row ->
                                                Text(row.joinToString("  •  "), style = MaterialTheme.typography.bodySmall, color = colors.onSurface)
                                            }
                                            HorizontalDivider(color = colors.border)
                                            Text(
                                                text = buildString {
                                                    append("عدد الأصناف: ${model.totalItemsCount}  |  إجمالي الكميات: ${model.totalQuantityText}")
                                                    model.grandTotalText?.let { append("  |  الإجمالي: $it") }
                                                },
                                                style = MaterialTheme.typography.titleSmall,
                                                color = colors.navyText
                                            )
                                            Text("الملاحظات: ${model.notesText.ifBlank { "لا توجد ملاحظات" }}", style = MaterialTheme.typography.bodySmall)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                // Bottom Print & Share Actions
                Surface(
                    color = colors.surface,
                    tonalElevation = 3.dp,
                    border = BorderStroke(1.dp, colors.border)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Button(
                                onClick = onPrint,
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .testTag("preview_print_a4_btn"),
                                shape = RoundedCornerShape(12.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = colors.primaryButton,
                                    contentColor = Color.White
                                )
                            ) {
                                Icon(Icons.Default.Print, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("طباعة (A4)")
                            }

                            Button(
                                onClick = onShare,
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .testTag("preview_share_pdf_btn"),
                                shape = RoundedCornerShape(12.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = colors.greenButton,
                                    contentColor = Color.White
                                )
                            ) {
                                Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("مشاركة PDF")
                            }
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedButton(
                                onClick = onOpenExternal,
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp),
                                shape = RoundedCornerShape(12.dp),
                                border = BorderStroke(1.dp, colors.border),
                                colors = ButtonDefaults.outlinedButtonColors(contentColor = colors.navyText)
                            ) {
                                Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("عارض خارجي", fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                            OutlinedButton(
                                onClick = onSaveCopy,
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp),
                                shape = RoundedCornerShape(12.dp),
                                border = BorderStroke(1.dp, colors.border),
                                colors = ButtonDefaults.outlinedButtonColors(contentColor = colors.navyText)
                            ) {
                                Icon(Icons.Default.SaveAlt, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("حفظ PDF", fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                    }
                }
            }
        }
    }
}
