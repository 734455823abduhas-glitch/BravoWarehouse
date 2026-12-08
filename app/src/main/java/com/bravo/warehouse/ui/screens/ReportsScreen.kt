package com.bravo.warehouse.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Assessment
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.Print
import androidx.compose.material.icons.filled.SaveAlt
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.TableView
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.bravo.warehouse.data.dao.DocumentWithLines
import com.bravo.warehouse.data.dao.ItemWarehouseBalanceTuple
import com.bravo.warehouse.data.entity.FactorySettingsEntity
import com.bravo.warehouse.data.entity.ItemEntity
import com.bravo.warehouse.data.entity.StockMovementEntity
import com.bravo.warehouse.data.entity.UserEntity
import com.bravo.warehouse.data.entity.WarehouseEntity
import com.bravo.warehouse.data.model.DocumentStatus
import com.bravo.warehouse.data.model.DocumentType
import com.bravo.warehouse.data.model.MovementType
import com.bravo.warehouse.ui.components.BravoDateSelectorField
import com.bravo.warehouse.ui.components.BravoDropdownSelector
import com.bravo.warehouse.ui.components.BravoEmptyState
import com.bravo.warehouse.ui.components.BravoSearchField
import com.bravo.warehouse.ui.components.BravoTopBar
import com.bravo.warehouse.ui.components.DocumentDetailVoucherDialog
import com.bravo.warehouse.ui.components.FeedbackBanner
import com.bravo.warehouse.ui.components.OnyxSectionCard
import com.bravo.warehouse.ui.components.OnyxSectionHeader
import com.bravo.warehouse.ui.components.onyxFilterChipColors
import com.bravo.warehouse.ui.components.rememberSingleDocumentPdfController
import com.bravo.warehouse.ui.theme.BravoTheme
import com.bravo.warehouse.util.DateTimeUtils
import com.bravo.warehouse.util.ReportExportUtils
import kotlinx.coroutines.launch
import java.io.File

private enum class ReportKind(val label: String) {
    BALANCES("أرصدة المخزون"),
    ITEM_LEDGER("حركة صنف"),
    SUPPLY("تقرير الوارد"),
    DISPATCH("تقرير المنصرف"),
    CONSUMPTION("تحليل الاستهلاك"),
    TRANSFERS("تقرير التحويلات"),
    RETURNS("تقرير المرتجعات"),
    STOCKTAKING("تقرير الجرد"),
    LOW_STOCK("منخفضة المخزون"),
    STAGNANT("الأصناف الراكدة")
}

private data class ReportRowEntry(
    val values: List<String>,
    val documentId: Long? = null
)

private data class BuiltReport(
    val title: String,
    val subtitle: String,
    val headers: List<String>,
    val rowEntries: List<ReportRowEntry>,
    val exportRows: List<List<String>> = rowEntries.map { it.values }
) {
    val rows: List<List<String>> = rowEntries.map { it.values }
}

@Composable
fun ReportsScreen(
    items: List<ItemEntity>,
    warehouses: List<WarehouseEntity>,
    balances: List<ItemWarehouseBalanceTuple>,
    movements: List<StockMovementEntity>,
    documents: List<DocumentWithLines>,
    settings: FactorySettingsEntity,
    activeUser: UserEntity,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val colors = BravoTheme.colors

    var selectedKind by remember { mutableStateOf(ReportKind.BALANCES) }
    var selectedWarehouse by remember { mutableStateOf<WarehouseEntity?>(null) }
    var selectedItem by remember { mutableStateOf<ItemEntity?>(null) }
    var fromDate by remember { mutableStateOf<Long?>(null) }
    var toDate by remember { mutableStateOf<Long?>(null) }
    var searchQuery by remember { mutableStateOf("") }

    var isExporting by remember { mutableStateOf(false) }
    var pendingSaveFile by remember { mutableStateOf<File?>(null) }
    var lastPdfFile by remember { mutableStateOf<File?>(null) }
    var feedback by remember { mutableStateOf("") }
    var feedbackError by remember { mutableStateOf(false) }

    val savePdfLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/pdf")
    ) { uri ->
        val file = pendingSaveFile
        if (uri != null && file != null) {
            scope.launch {
                try {
                    ReportExportUtils.saveToUri(context, file, uri)
                    feedback = "تم حفظ ملف PDF بنجاح"
                    feedbackError = false
                } catch (e: Exception) {
                    feedback = e.message ?: "تعذر حفظ الملف"
                    feedbackError = true
                }
            }
        }
        pendingSaveFile = null
    }

    val saveExcelLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet")
    ) { uri ->
        val file = pendingSaveFile
        if (uri != null && file != null) {
            scope.launch {
                try {
                    ReportExportUtils.saveToUri(context, file, uri)
                    feedback = "تم حفظ ملف Excel بنجاح"
                    feedbackError = false
                } catch (e: Exception) {
                    feedback = e.message ?: "تعذر حفظ الملف"
                    feedbackError = true
                }
            }
        }
        pendingSaveFile = null
    }

    val itemMap = remember(items) { items.associateBy { it.id } }
    val warehouseMap = remember(warehouses) { warehouses.associateBy { it.id } }
    val docMap = remember(documents) { documents.associateBy { it.document.id } }
    var activeDetailDoc by remember { mutableStateOf<DocumentWithLines?>(null) }

    val singleDocPdfController = rememberSingleDocumentPdfController(
        itemMap = itemMap,
        warehouseMap = warehouseMap,
        settings = settings,
        activeUser = activeUser,
        onFeedback = { msg, err ->
            feedback = msg
            feedbackError = err
        }
    )

    val builtReport = remember(
        selectedKind, selectedWarehouse, selectedItem, fromDate, toDate, searchQuery,
        items, warehouses, balances, movements, documents, settings
    ) {
        buildReportData(
            kind = selectedKind,
            warehouseFilter = selectedWarehouse,
            itemFilter = selectedItem,
            fromDate = fromDate,
            toDate = toDate,
            searchQuery = searchQuery,
            items = items,
            itemMap = itemMap,
            warehouseMap = warehouseMap,
            balances = balances,
            movements = movements,
            documents = documents,
            settings = settings
        )
    }

    LaunchedEffect(builtReport) { lastPdfFile = null }

    fun runExport(action: suspend () -> Unit) {
        if (!activeUser.canExportReports) {
            feedback = "ليس لديك صلاحية تصدير وطباعة التقارير"
            feedbackError = true
            return
        }
        if (builtReport.rows.isEmpty()) {
            feedback = "لا توجد بيانات في التقرير لتصديرها"
            feedbackError = true
            return
        }
        scope.launch {
            isExporting = true
            try {
                action()
            } catch (e: Exception) {
                feedback = e.message ?: "تعذر إنشاء التقرير"
                feedbackError = true
            } finally {
                isExporting = false
            }
        }
    }

    Scaffold(
        containerColor = colors.background,
        contentWindowInsets = WindowInsets.safeDrawing,
        topBar = {
            BravoTopBar(
                title = "التقارير والتصدير",
                subtitle = builtReport.title,
                onBack = onBack
            )
        }
    ) { padding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
        ) {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 920.dp)
                    .align(Alignment.TopCenter)
                    .padding(horizontal = 16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                contentPadding = PaddingValues(top = 12.dp, bottom = 32.dp)
            ) {
                if (feedback.isNotBlank()) {
                    item { FeedbackBanner(feedback, feedbackError) { feedback = "" } }
                }

                item {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(ReportKind.entries) { kind ->
                            FilterChip(
                                selected = selectedKind == kind,
                                onClick = {
                                    selectedKind = kind
                                    lastPdfFile = null
                                },
                                label = { Text(kind.label) },
                                colors = onyxFilterChipColors(),
                                modifier = Modifier.testTag("report_tab_${kind.name}")
                            )
                        }
                    }
                }

                item {
                    OnyxSectionCard(
                        title = "معايير التصفية والتحديد",
                        icon = Icons.Default.Search,
                        accentColor = colors.navyAccent
                    ) {
                        BravoSearchField(
                            value = searchQuery,
                            onValueChange = { searchQuery = it },
                            label = "تصفية داخل التقرير..."
                        )
                        BravoDropdownSelector(
                            label = "المخزن",
                            selectedText = selectedWarehouse?.name ?: "جميع المخازن",
                            options = warehouses,
                            optionLabel = { "${it.name} (${it.code})" },
                            onSelect = { selectedWarehouse = it },
                            includeClearOption = "جميع المخازن",
                            onClear = { selectedWarehouse = null }
                        )
                        BravoDropdownSelector(
                            label = if (selectedKind == ReportKind.ITEM_LEDGER) "الصنف (موصى به) *" else "الصنف",
                            selectedText = selectedItem?.let { "${it.code} - ${it.name}" } ?: "جميع الأصناف",
                            options = items,
                            optionLabel = { "${it.code} - ${it.name}" },
                            onSelect = { selectedItem = it },
                            includeClearOption = "جميع الأصناف",
                            onClear = { selectedItem = null }
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            BravoDateSelectorField(
                                label = "من تاريخ",
                                timestamp = fromDate,
                                dateFormat = settings.dateFormat,
                                onDateSelected = { fromDate = it },
                                onClear = { fromDate = null },
                                modifier = Modifier.weight(1f)
                            )
                            BravoDateSelectorField(
                                label = "إلى تاريخ",
                                timestamp = toDate,
                                dateFormat = settings.dateFormat,
                                onDateSelected = { toDate = it },
                                onClear = { toDate = null },
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }

                if (activeUser.canExportReports) {
                    item {
                        OnyxSectionCard(
                            title = "تصدير وطباعة (${builtReport.rows.size} سجل)",
                            subtitle = "ملفات PDF عربية أو جداول Excel جاهزة للمشاركة",
                            icon = Icons.Default.PictureAsPdf,
                            accentColor = colors.red
                        ) {
                            if (isExporting) {
                                LinearProgressIndicator(
                                    modifier = Modifier.fillMaxWidth(),
                                    color = colors.navyAccent
                                )
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Button(
                                    enabled = !isExporting,
                                    onClick = {
                                        runExport {
                                            val pdf = ReportExportUtils.createPdf(
                                                context = context,
                                                factoryName = settings.factoryName,
                                                logoPath = settings.logoPath,
                                                title = builtReport.title,
                                                subtitle = builtReport.subtitle,
                                                headers = builtReport.headers,
                                                rows = builtReport.exportRows,
                                                dateFormat = settings.dateFormat,
                                                timeFormat = settings.timeFormat
                                            )
                                            lastPdfFile = pdf
                                            val opened = ReportExportUtils.previewPdf(context, pdf)
                                            if (!opened) {
                                                feedback = "تم إنشاء PDF بنجاح، لا يوجد عارض PDF مثبت — يمكنك الطباعة أو الحفظ."
                                                feedbackError = false
                                            }
                                        }
                                    },
                                    modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("report_preview_pdf_btn"),
                                    shape = RoundedCornerShape(10.dp),
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = colors.redButton,
                                        contentColor = Color.White
                                    )
                                ) {
                                    Icon(Icons.Default.PictureAsPdf, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("معاينة PDF")
                                }

                                Button(
                                    enabled = !isExporting,
                                    onClick = {
                                        runExport {
                                            val pdf = lastPdfFile?.takeIf { it.exists() } ?: ReportExportUtils.createPdf(
                                                context = context,
                                                factoryName = settings.factoryName,
                                                logoPath = settings.logoPath,
                                                title = builtReport.title,
                                                subtitle = builtReport.subtitle,
                                                headers = builtReport.headers,
                                                rows = builtReport.exportRows,
                                                dateFormat = settings.dateFormat,
                                                timeFormat = settings.timeFormat
                                            ).also { lastPdfFile = it }
                                            ReportExportUtils.printPdf(context, pdf)
                                        }
                                    },
                                    modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("report_print_btn"),
                                    shape = RoundedCornerShape(10.dp),
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = colors.primaryButton,
                                        contentColor = Color.White
                                    )
                                ) {
                                    Icon(Icons.Default.Print, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("طباعة")
                                }
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                OutlinedButton(
                                    enabled = !isExporting,
                                    onClick = {
                                        runExport {
                                            val pdf = lastPdfFile?.takeIf { it.exists() } ?: ReportExportUtils.createPdf(
                                                context = context,
                                                factoryName = settings.factoryName,
                                                logoPath = settings.logoPath,
                                                title = builtReport.title,
                                                subtitle = builtReport.subtitle,
                                                headers = builtReport.headers,
                                                rows = builtReport.exportRows,
                                                dateFormat = settings.dateFormat,
                                                timeFormat = settings.timeFormat
                                            ).also { lastPdfFile = it }
                                            pendingSaveFile = pdf
                                            savePdfLauncher.launch("${builtReport.title}.pdf")
                                        }
                                    },
                                    modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                                    shape = RoundedCornerShape(10.dp),
                                    border = BorderStroke(1.dp, colors.border),
                                    colors = ButtonDefaults.outlinedButtonColors(contentColor = colors.navyText)
                                ) {
                                    Icon(Icons.Default.SaveAlt, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("حفظ PDF")
                                }

                                OutlinedButton(
                                    enabled = !isExporting,
                                    onClick = {
                                        runExport {
                                            val xlsx = ReportExportUtils.createExcel(
                                                context = context,
                                                factoryName = settings.factoryName,
                                                title = builtReport.title,
                                                subtitle = builtReport.subtitle,
                                                headers = builtReport.headers,
                                                rows = builtReport.exportRows,
                                                dateFormat = settings.dateFormat,
                                                timeFormat = settings.timeFormat
                                            )
                                            pendingSaveFile = xlsx
                                            saveExcelLauncher.launch("${builtReport.title}.xlsx")
                                        }
                                    },
                                    modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("report_save_excel_btn"),
                                    shape = RoundedCornerShape(10.dp),
                                    border = BorderStroke(1.dp, colors.green.copy(alpha = 0.4f)),
                                    colors = ButtonDefaults.outlinedButtonColors(contentColor = colors.green)
                                ) {
                                    Icon(Icons.Default.TableView, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("تصدير Excel")
                                }

                                IconButton(
                                    enabled = !isExporting,
                                    onClick = {
                                        runExport {
                                            val pdf = lastPdfFile?.takeIf { it.exists() } ?: ReportExportUtils.createPdf(
                                                context = context,
                                                factoryName = settings.factoryName,
                                                logoPath = settings.logoPath,
                                                title = builtReport.title,
                                                subtitle = builtReport.subtitle,
                                                headers = builtReport.headers,
                                                rows = builtReport.exportRows,
                                                dateFormat = settings.dateFormat,
                                                timeFormat = settings.timeFormat
                                            ).also { lastPdfFile = it }
                                            ReportExportUtils.shareFile(context, pdf)
                                        }
                                    },
                                    modifier = Modifier.minimumInteractiveComponentSize()
                                ) {
                                    Icon(Icons.Default.Share, contentDescription = "مشاركة PDF", tint = colors.navyAccent)
                                }

                                IconButton(
                                    enabled = !isExporting,
                                    onClick = {
                                        runExport {
                                            val xlsx = ReportExportUtils.createExcel(
                                                context = context,
                                                factoryName = settings.factoryName,
                                                title = builtReport.title,
                                                subtitle = builtReport.subtitle,
                                                headers = builtReport.headers,
                                                rows = builtReport.exportRows,
                                                dateFormat = settings.dateFormat,
                                                timeFormat = settings.timeFormat
                                            )
                                            ReportExportUtils.shareFile(context, xlsx)
                                        }
                                    },
                                    modifier = Modifier.minimumInteractiveComponentSize()
                                ) {
                                    Icon(Icons.Default.Share, contentDescription = "مشاركة Excel", tint = colors.green)
                                }
                            }
                        }
                    }
                }

                item {
                    OnyxSectionHeader(title = "نتائج التقرير (${builtReport.rows.size})")
                }

                if (builtReport.rows.isEmpty()) {
                    item {
                        BravoEmptyState(
                            icon = Icons.Default.Assessment,
                            title = "لا توجد بيانات لعرضها",
                            message = "لا توجد سجلات مطابقة لمعايير التقرير المحددة."
                        )
                    }
                } else {
                    items(builtReport.rowEntries.take(150)) { entry ->
                        val row = entry.values
                        val linkedDoc = entry.documentId?.let { docMap[it] }
                        Card(
                            modifier = Modifier
                                .fillMaxWidth()
                                .then(
                                    if (linkedDoc != null) {
                                        Modifier.clickable { activeDetailDoc = linkedDoc }
                                    } else {
                                        Modifier
                                    }
                                ),
                            shape = RoundedCornerShape(14.dp),
                            colors = CardDefaults.cardColors(containerColor = colors.surface),
                            border = BorderStroke(1.dp, colors.border)
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(IntrinsicSize.Min)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .width(4.dp)
                                        .fillMaxHeight()
                                        .background(if (linkedDoc != null) colors.red else colors.navyAccent)
                                )
                                Column(
                                    modifier = Modifier
                                        .weight(1f)
                                        .padding(12.dp),
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    builtReport.headers.forEachIndexed { idx, header ->
                                        val value = row.getOrNull(idx).orEmpty()
                                        if (value.isNotBlank()) {
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.SpaceBetween
                                            ) {
                                                Text(header, style = MaterialTheme.typography.labelMedium, color = colors.muted)
                                                Spacer(Modifier.width(8.dp))
                                                Text(
                                                    value,
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = colors.navyText,
                                                    fontWeight = if (idx == 0) FontWeight.Bold else FontWeight.Normal
                                                )
                                            }
                                        }
                                    }
                                    if (linkedDoc != null) {
                                        HorizontalDivider(color = colors.divider, modifier = Modifier.padding(top = 4.dp))
                                        Text(
                                            text = "اضغط لعرض المستند / طباعة / مشاركة PDF",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = colors.red,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    activeDetailDoc?.let { detail ->
        val docMovements = remember(detail.document.id, movements) {
            movements.filter { it.documentId == detail.document.id }
        }
        DocumentDetailVoucherDialog(
            detail = detail,
            movements = docMovements,
            itemMap = itemMap,
            warehouseMap = warehouseMap,
            settings = settings,
            activeUser = activeUser,
            isPdfBusy = singleDocPdfController.isBusy,
            onPreviewAndPrint = singleDocPdfController.openPreviewAndPrint,
            onSharePdf = singleDocPdfController.sharePdf,
            onDismiss = { activeDetailDoc = null }
        )
    }
}

private fun buildReportData(
    kind: ReportKind,
    warehouseFilter: WarehouseEntity?,
    itemFilter: ItemEntity?,
    fromDate: Long?,
    toDate: Long?,
    searchQuery: String,
    items: List<ItemEntity>,
    itemMap: Map<Long, ItemEntity>,
    warehouseMap: Map<Long, WarehouseEntity>,
    balances: List<ItemWarehouseBalanceTuple>,
    movements: List<StockMovementEntity>,
    documents: List<DocumentWithLines>,
    settings: FactorySettingsEntity
): BuiltReport {
    val subParts = mutableListOf<String>()
    warehouseFilter?.let { subParts.add("المخزن: ${it.name}") }
    itemFilter?.let { subParts.add("الصنف: ${it.name}") }
    fromDate?.let { subParts.add("من: ${DateTimeUtils.formatDate(it, settings.dateFormat)}") }
    toDate?.let { subParts.add("إلى: ${DateTimeUtils.formatDate(it, settings.dateFormat)}") }
    val subtitle = subParts.joinToString(" • ")

    fun inDateRange(ts: Long): Boolean {
        val afterFrom = fromDate == null || ts >= fromDate
        val beforeTo = toDate == null || ts <= (toDate + 86_399_999L)
        return afterFrom && beforeTo
    }

    fun matchesQuery(vararg fields: String): Boolean =
        searchQuery.isBlank() || fields.any { it.contains(searchQuery, ignoreCase = true) }

    fun formatQtyUnit(qty: Double, unit: String): String {
        val clean = if (kotlin.math.abs(qty) < 1e-9) 0.0 else qty
        val formatted = DateTimeUtils.formatQty(clean)
        return if (unit.isNotBlank()) "$formatted $unit" else formatted
    }

    fun unitLabel(unit: String): String =
        if (unit.isNotBlank()) "الوحدة: $unit" else "بدون وحدة"

    return when (kind) {
        ReportKind.BALANCES -> {
            val headers = listOf("الكود", "الصنف", "المخزن", "الوارد", "المنصرف", "الرصيد", "القيمة")
            val unitTotals = linkedMapOf<String, DoubleArray>()
            var totalStockValue = 0.0
            var hasAnyCost = false
            val rows = balances
                .filter { b ->
                    (warehouseFilter == null || b.warehouseId == warehouseFilter.id) &&
                        (itemFilter == null || b.itemId == itemFilter.id)
                }
                .mapNotNull { b ->
                    val item = itemMap[b.itemId] ?: return@mapNotNull null
                    val wh = warehouseMap[b.warehouseId] ?: return@mapNotNull null
                    if (!matchesQuery(item.code, item.name, wh.name)) return@mapNotNull null
                    val unit = item.unit.trim()
                    val acc = unitTotals.getOrPut(unit) { DoubleArray(5) }
                    acc[0] += b.incomingQty
                    acc[1] += b.outgoingQty
                    acc[2] += b.balance
                    val cost = item.costPrice
                    val valStr = cost?.let {
                        val lineValue = b.balance * it
                        acc[3] += lineValue
                        acc[4] = 1.0
                        totalStockValue += lineValue
                        hasAnyCost = true
                        DateTimeUtils.formatCurrency(lineValue, settings.currencySymbol)
                    } ?: "-"
                    val values = listOf(
                        item.code,
                        item.name,
                        wh.name,
                        DateTimeUtils.formatQty(b.incomingQty),
                        DateTimeUtils.formatQty(b.outgoingQty),
                        "${DateTimeUtils.formatQty(b.balance)} ${item.unit}",
                        valStr
                    )
                    ReportRowEntry(values = values)
                }
            val exportRows = buildList {
                addAll(rows.map { it.values })
                if (rows.isNotEmpty()) {
                    unitTotals.forEach { (unit, acc) ->
                        add(
                            listOf(
                                if (unitTotals.size > 1 && unit.isNotBlank()) "الإجمالي ($unit)" else "الإجمالي",
                                unitLabel(unit),
                                "",
                                formatQtyUnit(acc[0], unit),
                                formatQtyUnit(acc[1], unit),
                                formatQtyUnit(acc[2], unit),
                                if (acc[4] > 0.5) DateTimeUtils.formatCurrency(acc[3], settings.currencySymbol) else "-"
                            )
                        )
                    }
                    if (unitTotals.size > 1) {
                        add(
                            listOf(
                                "إجمالي قيمة المخزون",
                                "",
                                "",
                                "",
                                "",
                                "",
                                if (hasAnyCost) DateTimeUtils.formatCurrency(totalStockValue, settings.currencySymbol) else "-"
                            )
                        )
                    }
                }
            }
            BuiltReport("تقرير أرصدة المخزون", subtitle, headers, rows, exportRows)
        }

        ReportKind.ITEM_LEDGER -> {
            val headers = listOf(
                "التاريخ", "المستند", "الحركة", "الصنف",
                "المخزن", "الكمية", "الرصيد التراكمي"
            )

            val relevantMovements = movements
                .filter { m ->
                    (warehouseFilter == null || m.warehouseId == warehouseFilter.id) &&
                        (itemFilter == null || m.itemId == itemFilter.id)
                }
                .sortedWith(
                    compareBy<StockMovementEntity> { it.movementDate }
                        .thenBy { it.id }
                )

            val runningByKey = mutableMapOf<Pair<Long, Long>, Double>()

            if (fromDate != null) {
                relevantMovements
                    .filter { it.movementDate < fromDate }
                    .forEach { m ->
                        val key = m.itemId to m.warehouseId
                        val previous = runningByKey[key] ?: 0.0

                        runningByKey[key] =
                            previous +
                            MovementType.sign(m.movementType) * m.quantity
                    }
            }

            val ledgerTotalsByUnit = linkedMapOf<String, DoubleArray>()

            val rows = relevantMovements
                .filter { inDateRange(it.movementDate) }
                .mapNotNull { m ->
                    val item = itemMap[m.itemId]
                    val wh = warehouseMap[m.warehouseId]
                    val key = m.itemId to m.warehouseId

                    val next =
                        (runningByKey[key] ?: 0.0) +
                            MovementType.sign(m.movementType) * m.quantity

                    runningByKey[key] = next

                    if (!matchesQuery(
                            m.documentNumber,
                            item?.name.orEmpty(),
                            wh?.name.orEmpty()
                        )
                    ) {
                        return@mapNotNull null
                    }

                    val unit = item?.unit?.trim().orEmpty()
                    val acc = ledgerTotalsByUnit.getOrPut(unit) {
                        DoubleArray(2)
                    }

                    val incoming = MovementType.isIncoming(m.movementType)

                    if (incoming) {
                        acc[0] += m.quantity
                    } else {
                        acc[1] += m.quantity
                    }

                    val signedQty =
                        (if (incoming) "+" else "-") +
                            DateTimeUtils.formatQty(m.quantity)

                    ReportRowEntry(
                        values = listOf(
                            DateTimeUtils.formatDateTime(
                                m.movementDate,
                                settings.dateFormat,
                                settings.timeFormat
                            ),
                            m.documentNumber,
                            MovementType.label(m.movementType),
                            item?.name ?: "#${m.itemId}",
                            wh?.name ?: "#${m.warehouseId}",
                            signedQty,
                            DateTimeUtils.formatQty(next)
                        ),
                        documentId = m.documentId
                    )
                }
                .reversed()

            val exportRows = buildList {
                addAll(rows.map { it.values })

                if (rows.isNotEmpty()) {
                    ledgerTotalsByUnit.forEach { (unit, acc) ->
                        add(
                            listOf(
                                "الإجمالي",
                                "",
                                "إجمالي الوارد",
                                unitLabel(unit),
                                "",
                                formatQtyUnit(acc[0], unit),
                                ""
                            )
                        )

                        add(
                            listOf(
                                "الإجمالي",
                                "",
                                "إجمالي المنصرف",
                                unitLabel(unit),
                                "",
                                formatQtyUnit(acc[1], unit),
                                ""
                            )
                        )
                    }
                }
            }

            BuiltReport(
                "تقرير حركة صنف",
                subtitle,
                headers,
                rows,
                exportRows
            )
        }

        ReportKind.SUPPLY, ReportKind.DISPATCH, ReportKind.TRANSFERS, ReportKind.RETURNS -> {
            val targetTypes = when (kind) {
                ReportKind.SUPPLY -> setOf(DocumentType.SUPPLY)
                ReportKind.DISPATCH -> setOf(DocumentType.DISPATCH)
                ReportKind.TRANSFERS -> setOf(DocumentType.TRANSFER)
                ReportKind.RETURNS -> setOf(DocumentType.RETURN_SUPPLY, DocumentType.RETURN_DISPATCH)
                else -> emptySet()
            }
            val headers = listOf("رقم المستند", "التاريخ", "المخزن", "الجهة / الوجهة", "الصنف", "الكمية", "الحالة")
            val rows = mutableListOf<ReportRowEntry>()
            val qtyByUnit = linkedMapOf<String, Double>()
            val returnSupplyByUnit = linkedMapOf<String, Double>()
            val returnDispatchByUnit = linkedMapOf<String, Double>()
            val seenTransferLines = mutableSetOf<Pair<Long, Long>>()
            documents
                .filter { dw ->
                    val d = dw.document
                    d.documentType in targetTypes &&
                        d.status == DocumentStatus.APPROVED &&
                        inDateRange(d.documentDate) &&
                        (warehouseFilter == null || d.warehouseId == warehouseFilter.id || d.destinationWarehouseId == warehouseFilter.id)
                }
                .forEach { dw ->
                    val d = dw.document
                    val whName = warehouseMap[d.warehouseId]?.name ?: "#${d.warehouseId}"
                    val partyOrDest = d.destinationWarehouseId?.let { "إلى: ${warehouseMap[it]?.name ?: "#$it"}" } ?: d.partyName
                    dw.lines
                        .filter { l -> itemFilter == null || l.itemId == itemFilter.id }
                        .forEachIndexed { lineIdx, l ->
                            val item = itemMap[l.itemId]
                            if (matchesQuery(d.documentNumber, partyOrDest, item?.name.orEmpty(), whName)) {
                                rows.add(
                                    ReportRowEntry(
                                        values = listOf(
                                            d.documentNumber,
                                            DateTimeUtils.formatDate(d.documentDate, settings.dateFormat),
                                            whName,
                                            partyOrDest,
                                            item?.name ?: "#${l.itemId}",
                                            "${DateTimeUtils.formatQty(l.quantity)} ${item?.unit ?: ""}",
                                            DocumentStatus.label(d.status)
                                        ),
                                        documentId = d.id
                                    )
                                )
                                val unit = item?.unit?.trim().orEmpty()
                                when (kind) {
                                    ReportKind.TRANSFERS -> {
                                        val dedupKey = if (l.id > 0L) (d.id to l.id) else (d.id to -(lineIdx + 1).toLong())
                                        if (seenTransferLines.add(dedupKey)) {
                                            qtyByUnit[unit] = (qtyByUnit[unit] ?: 0.0) + l.quantity
                                        }
                                    }
                                    ReportKind.RETURNS -> {
                                        val targetMap = if (d.documentType == DocumentType.RETURN_SUPPLY) {
                                            returnSupplyByUnit
                                        } else {
                                            returnDispatchByUnit
                                        }
                                        targetMap[unit] = (targetMap[unit] ?: 0.0) + l.quantity
                                    }
                                    else -> {
                                        qtyByUnit[unit] = (qtyByUnit[unit] ?: 0.0) + l.quantity
                                    }
                                }
                            }
                        }
                }
            val exportRows = buildList {
                addAll(rows.map { it.values })
                if (rows.isNotEmpty()) {
                    when (kind) {
                        ReportKind.SUPPLY, ReportKind.DISPATCH, ReportKind.TRANSFERS -> {
                            val totalTitle = when (kind) {
                                ReportKind.SUPPLY -> "إجمالي الوارد"
                                ReportKind.DISPATCH -> "إجمالي المنصرف"
                                else -> "إجمالي التحويلات"
                            }
                            qtyByUnit.forEach { (unit, totalQty) ->
                                add(listOf("الإجمالي", "", "", totalTitle, unitLabel(unit), formatQtyUnit(totalQty, unit), ""))
                            }
                        }
                        ReportKind.RETURNS -> {
                            returnSupplyByUnit.forEach { (unit, totalQty) ->
                                add(listOf("الإجمالي", "", "", "إجمالي مرتجعات التوريد", unitLabel(unit), formatQtyUnit(totalQty, unit), ""))
                            }
                            returnDispatchByUnit.forEach { (unit, totalQty) ->
                                add(listOf("الإجمالي", "", "", "إجمالي مرتجعات الصرف", unitLabel(unit), formatQtyUnit(totalQty, unit), ""))
                            }
                        }
                        else -> Unit
                    }
                }
            }
            BuiltReport(kind.label, subtitle, headers, rows, exportRows)
        }

        ReportKind.CONSUMPTION -> {
            val now = System.currentTimeMillis()
            val dayMillis = 86_400_000L

            // الفترة الافتراضية: آخر 30 يوماً.
            // عند اختيار تاريخ نهاية فقط، نرجع 30 يوماً إلى الخلف منه.
            val periodEnd = toDate?.plus(dayMillis - 1L) ?: now
            val periodStart = fromDate
                ?: (periodEnd - (30L * dayMillis))

            val safeStart = minOf(periodStart, periodEnd)
            val safeEnd = maxOf(periodStart, periodEnd)

            val periodDuration = (safeEnd - safeStart + 1L).coerceAtLeast(1L)
            val periodDays = ((periodDuration + dayMillis - 1L) / dayMillis)
                .coerceAtLeast(1L)

            val periodSubtitle = listOf(
                subtitle,
                "فترة التحليل: ${DateTimeUtils.formatDate(safeStart, settings.dateFormat)} إلى ${DateTimeUtils.formatDate(safeEnd, settings.dateFormat)}",
                "عدد الأيام: $periodDays"
            ).filter { it.isNotBlank() }.joinToString(" • ")

            // لا يحتسب إلا مستندات الصرف المعتمدة.
            // المستند الملغى لا يمر من هذا الشرط.
            val approvedDispatchIds = documents
                .asSequence()
                .filter {
                    it.document.documentType == DocumentType.DISPATCH &&
                        it.document.status == DocumentStatus.APPROVED
                }
                .map { it.document.id }
                .toSet()

            // حركات OUT فقط، المرتبطة بمستند صرف معتمد.
            // لا تدخل التحويلات أو المرتجعات أو الجرد أو العكس.
            val consumptionByItem = movements
                .asSequence()
                .filter { movement ->
                    movement.movementType == MovementType.OUT &&
                        movement.documentId in approvedDispatchIds &&
                        movement.movementDate >= safeStart &&
                        movement.movementDate <= safeEnd &&
                        (warehouseFilter == null || movement.warehouseId == warehouseFilter.id) &&
                        (itemFilter == null || movement.itemId == itemFilter.id)
                }
                .groupBy { it.itemId }
                .mapValues { (_, itemMovements) ->
                    itemMovements.sumOf { it.quantity }
                }

            // الرصيد الحالي حسب المخزن المحدد، أو مجموع كل المخازن.
            val currentBalanceByItem = balances
                .asSequence()
                .filter { balance ->
                    warehouseFilter == null || balance.warehouseId == warehouseFilter.id
                }
                .groupBy { it.itemId }
                .mapValues { (_, itemBalances) ->
                    itemBalances.sumOf { it.balance }
                }

            val headers = listOf(
                "الكود",
                "الصنف",
                "الوحدة",
                "الرصيد الحالي",
                "استهلاك الفترة",
                "المتوسط اليومي",
                "المتوسط الشهري",
                "تغطية المخزون (يوم)",
                "النفاد المتوقع",
                "كمية إعادة الطلب"
            )

            val rows = items
                .asSequence()
                .filter { itemFilter == null || it.id == itemFilter.id }
                .mapNotNull { item ->
                    val consumed = consumptionByItem[item.id] ?: 0.0
                    val currentBalance = currentBalanceByItem[item.id] ?: 0.0

                    // إظهار الصنف إذا كان له استهلاك أو رصيد،
                    // أو إذا اختاره المستخدم مباشرة.
                    if (consumed <= 0.0 && kotlin.math.abs(currentBalance) < 1e-9 && itemFilter == null) {
                        return@mapNotNull null
                    }

                    val dailyAverage = consumed / periodDays.toDouble()
                    val monthlyAverage = dailyAverage * 30.0

                    val coverageDays = if (dailyAverage > 0.0) {
                        currentBalance.coerceAtLeast(0.0) / dailyAverage
                    } else {
                        null
                    }

                    val expectedStockout = coverageDays?.let { days ->
                        now + (days * dayMillis).toLong()
                    }

                    val reorderSuggestion =
                        (item.reorderLevel - currentBalance).coerceAtLeast(0.0)

                    val warehouseName = warehouseFilter?.name.orEmpty()

                    if (!matchesQuery(
                            item.code,
                            item.name,
                            item.category,
                            item.unit,
                            warehouseName
                        )
                    ) {
                        return@mapNotNull null
                    }

                    ReportRowEntry(
                        values = listOf(
                            item.code,
                            item.name,
                            item.unit,
                            DateTimeUtils.formatQty(currentBalance),
                            DateTimeUtils.formatQty(consumed),
                            DateTimeUtils.formatQty(dailyAverage),
                            DateTimeUtils.formatQty(monthlyAverage),
                            coverageDays?.let {
                                DateTimeUtils.formatQty(it)
                            } ?: "—",
                            expectedStockout?.let {
                                DateTimeUtils.formatDate(it, settings.dateFormat)
                            } ?: "—",
                            DateTimeUtils.formatQty(reorderSuggestion)
                        )
                    )
                }
                .sortedBy { entry ->
                    val coverageText = entry.values.getOrNull(7).orEmpty()
                    if (coverageText == "—") {
                        Double.POSITIVE_INFINITY
                    } else {
                        coverageText.toDoubleOrNull() ?: Double.POSITIVE_INFINITY
                    }
                }
                .toList()

            BuiltReport(
                title = "تقرير تحليل الاستهلاك",
                subtitle = periodSubtitle,
                headers = headers,
                rowEntries = rows
            )
        }

        ReportKind.STOCKTAKING -> {
            val headers = listOf("رقم الجرد", "التاريخ", "المخزن", "الصنف", "الدفتري", "الفعلي", "الفرق")
            val rows = mutableListOf<ReportRowEntry>()
            documents
                .filter { dw ->
                    val d = dw.document
                    d.documentType == DocumentType.STOCKTAKING &&
                        d.status == DocumentStatus.APPROVED &&
                        inDateRange(d.documentDate) &&
                        (warehouseFilter == null || d.warehouseId == warehouseFilter.id)
                }
                .forEach { dw ->
                    val d = dw.document
                    val whName = warehouseMap[d.warehouseId]?.name ?: "#${d.warehouseId}"
                    dw.lines
                        .filter { l -> itemFilter == null || l.itemId == itemFilter.id }
                        .forEach { l ->
                            val item = itemMap[l.itemId]
                            val sys = l.systemQuantity ?: 0.0
                            val act = l.actualQuantity ?: l.quantity
                            val diff = act - sys
                            if (matchesQuery(d.documentNumber, whName, item?.name.orEmpty())) {
                                rows.add(
                                    ReportRowEntry(
                                        values = listOf(
                                            d.documentNumber,
                                            DateTimeUtils.formatDate(d.documentDate, settings.dateFormat),
                                            wh
