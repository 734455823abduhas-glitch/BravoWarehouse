package com.bravo.warehouse.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.filled.Print
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.bravo.warehouse.data.dao.DocumentWithLines
import com.bravo.warehouse.data.entity.FactorySettingsEntity
import com.bravo.warehouse.data.entity.ItemEntity
import com.bravo.warehouse.data.entity.StockMovementEntity
import com.bravo.warehouse.data.entity.UserEntity
import com.bravo.warehouse.data.entity.WarehouseEntity
import com.bravo.warehouse.data.model.DocumentStatus
import com.bravo.warehouse.data.model.DocumentType
import com.bravo.warehouse.data.repository.DraftLineInput
import com.bravo.warehouse.ui.components.BravoDateSelectorField
import com.bravo.warehouse.ui.components.BravoDropdownSelector
import com.bravo.warehouse.ui.components.BravoEmptyState
import com.bravo.warehouse.ui.components.BravoSearchField
import com.bravo.warehouse.ui.components.BravoTopBar
import com.bravo.warehouse.ui.components.DecimalTextField
import com.bravo.warehouse.ui.components.DocumentDetailVoucherDialog
import com.bravo.warehouse.ui.components.DocumentOperationLogCard
import com.bravo.warehouse.ui.components.FeedbackBanner
import com.bravo.warehouse.ui.components.OnyxSectionCard
import com.bravo.warehouse.ui.components.OnyxSectionHeader
import com.bravo.warehouse.ui.components.StatusBadge
import com.bravo.warehouse.ui.components.bravoTextFieldColors
import com.bravo.warehouse.ui.components.onyxFilterChipColors
import com.bravo.warehouse.ui.components.rememberSingleDocumentPdfController
import com.bravo.warehouse.ui.theme.BravoTheme
import com.bravo.warehouse.ui.viewmodel.BravoWarehouseViewModel
import com.bravo.warehouse.util.DateTimeUtils
import kotlinx.coroutines.launch

private data class SupplyUiLine(
    val item: ItemEntity,
    val quantity: Double,
    val unitPrice: Double?,
    val notes: String = ""
)

@Composable
fun SupplyScreen(
    draftId: Long,
    viewModel: BravoWarehouseViewModel,
    activeItems: List<ItemEntity>,
    activeWarehouses: List<WarehouseEntity>,
    settings: FactorySettingsEntity,
    activeUser: UserEntity,
    onBack: () -> Unit
) {
    val colors = BravoTheme.colors
    val scope = rememberCoroutineScope()
    val allDocuments by viewModel.documents.collectAsStateWithLifecycle()
    val allItems by viewModel.items.collectAsStateWithLifecycle()
    val allWarehouses by viewModel.warehouses.collectAsStateWithLifecycle()

    val itemMap = remember(allItems) { allItems.associateBy { it.id } }
    val warehouseMap = remember(allWarehouses) { allWarehouses.associateBy { it.id } }
    val supplyDocs = remember(allDocuments) {
        allDocuments.filter { it.document.documentType == DocumentType.SUPPLY }
    }

    var selectedTab by remember { mutableIntStateOf(0) } // 0 = Create/Edit, 1 = Supply Operations Log
    var logSearch by remember { mutableStateOf("") }
    var logStatusFilter by remember { mutableStateOf<String?>(null) }

    var currentDocId by remember { mutableLongStateOf(draftId) }
    var docNumber by remember { mutableStateOf("") }
    var docDate by remember { mutableLongStateOf(System.currentTimeMillis()) }
    var selectedWarehouse by remember { mutableStateOf<WarehouseEntity?>(null) }
    var supplierName by remember { mutableStateOf("") }
    var invoiceNumber by remember { mutableStateOf("") }
    var notes by remember { mutableStateOf("") }
    var lines by remember { mutableStateOf<List<SupplyUiLine>>(emptyList()) }

    // Line input state
    var pickerItem by remember { mutableStateOf<ItemEntity?>(null) }
    var qtyInput by remember { mutableStateOf("") }
    var priceInput by remember { mutableStateOf("") }
    var lineNotesInput by remember { mutableStateOf("") }

    var feedback by remember { mutableStateOf("") }
    var feedbackError by remember { mutableStateOf(false) }
    var isSubmitting by remember { mutableStateOf(false) }
    var lastApprovedDocId by remember { mutableStateOf<Long?>(null) }

    var activeDetailDoc by remember { mutableStateOf<DocumentWithLines?>(null) }
    var detailMovements by remember { mutableStateOf<List<StockMovementEntity>>(emptyList()) }

    val pdfController = rememberSingleDocumentPdfController(
        itemMap = itemMap,
        warehouseMap = warehouseMap,
        settings = settings,
        activeUser = activeUser,
        onFeedback = { msg, err ->
            feedback = msg
            feedbackError = err
        }
    )

    LaunchedEffect(activeDetailDoc) {
        val doc = activeDetailDoc
        detailMovements = if (doc != null) viewModel.getMovementsForDocument(doc.document.id) else emptyList()
    }

    suspend fun loadDraftIntoForm(targetId: Long) {
        val loaded = viewModel.getDocumentWithLines(targetId)
        if (loaded != null && loaded.document.status == DocumentStatus.DRAFT) {
            currentDocId = loaded.document.id
            docNumber = loaded.document.documentNumber
            docDate = loaded.document.documentDate
            supplierName = loaded.document.partyName
            invoiceNumber = loaded.document.invoiceNumber
            notes = loaded.document.notes
            selectedWarehouse = viewModel.getWarehouseById(loaded.document.warehouseId)
            lines = loaded.lines.mapNotNull { l ->
                val item = viewModel.getItemById(l.itemId) ?: return@mapNotNull null
                SupplyUiLine(item = item, quantity = l.quantity, unitPrice = l.unitPrice, notes = l.notes)
            }
            selectedTab = 0
        }
    }

    LaunchedEffect(draftId) {
        if (draftId > 0L) {
            loadDraftIntoForm(draftId)
        } else if (docNumber.isBlank()) {
            docNumber = viewModel.generateDocumentNumber(DocumentType.SUPPLY)
        }
    }

    LaunchedEffect(activeWarehouses) {
        if (selectedWarehouse == null && activeWarehouses.isNotEmpty() && draftId == 0L) {
            selectedWarehouse = activeWarehouses.firstOrNull { it.isDefault } ?: activeWarehouses.first()
        }
    }

    val grandTotal = remember(lines) {
        lines.sumOf { (it.unitPrice ?: 0.0) * it.quantity }
    }

    val filteredSupplyDocs = remember(supplyDocs, logSearch, logStatusFilter, itemMap, warehouseMap) {
        supplyDocs.filter { dw ->
            val d = dw.document
            val matchesStatus = logStatusFilter == null || d.status == logStatusFilter
            val whName = warehouseMap[d.warehouseId]?.name.orEmpty()
            val matchesSearch = logSearch.isBlank() ||
                d.documentNumber.contains(logSearch, ignoreCase = true) ||
                d.partyName.contains(logSearch, ignoreCase = true) ||
                d.invoiceNumber.contains(logSearch, ignoreCase = true) ||
                d.notes.contains(logSearch, ignoreCase = true) ||
                whName.contains(logSearch, ignoreCase = true) ||
                dw.lines.any { l ->
                    val item = itemMap[l.itemId]
                    item?.name?.contains(logSearch, ignoreCase = true) == true ||
                        item?.code?.contains(logSearch, ignoreCase = true) == true
                }
            matchesStatus && matchesSearch
        }
    }

    val lastApprovedDoc = remember(lastApprovedDocId, supplyDocs) {
        lastApprovedDocId?.let { id -> supplyDocs.firstOrNull { it.document.id == id } }
    }

    Scaffold(
        containerColor = colors.background,
        contentWindowInsets = WindowInsets.safeDrawing,
        topBar = {
            BravoTopBar(
                title = when {
                    selectedTab == 1 -> "سجل عمليات التوريد"
                    currentDocId > 0L -> "تعديل مسودة توريد"
                    else -> "التوريد المخزني"
                },
                subtitle = if (selectedTab == 0 && docNumber.isNotBlank()) "رقم: $docNumber" else "${supplyDocs.size} مستند توريد",
                onBack = onBack
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
        ) {
            // Onyx Segmented Switcher: Form vs Supply Operations Log
            Surface(
                color = colors.surface,
                shadowElevation = 2.dp
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .widthIn(max = 880.dp)
                            .align(Alignment.CenterHorizontally)
                            .padding(horizontal = 16.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        val isForm = selectedTab == 0
                        Button(
                            onClick = { selectedTab = 0 },
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("supply_tab_form"),
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = if (isForm) colors.primaryButton else colors.surfaceVariant,
                                contentColor = if (isForm) Color.White else colors.navyText
                            )
                        ) {
                            Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(
                                text = if (currentDocId > 0L) "تعديل المسودة" else "مستند جديد",
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                fontWeight = FontWeight.SemiBold
                            )
                        }

                        Button(
                            onClick = { selectedTab = 1 },
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("supply_tab_log"),
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = if (!isForm) colors.primaryButton else colors.surfaceVariant,
                                contentColor = if (!isForm) Color.White else colors.navyText
                            )
                        ) {
                            Icon(Icons.Default.History, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(
                                text = "سجل التوريد (${supplyDocs.size})",
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                    HorizontalDivider(color = colors.divider)
                }
            }

            Box(modifier = Modifier.fillMaxSize()) {
                if (selectedTab == 0) {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxSize()
                            .widthIn(max = 880.dp)
                            .align(Alignment.TopCenter)
                            .padding(horizontal = 16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                        contentPadding = PaddingValues(top = 12.dp, bottom = 32.dp)
                    ) {
                        if (feedback.isNotBlank()) {
                            item { FeedbackBanner(feedback, feedbackError) { feedback = "" } }
                        }

                        if (lastApprovedDoc != null && !feedbackError) {
                            item {
                                OnyxSectionCard(
                                    title = "إجراءات سريعة للمستند (${lastApprovedDoc.document.documentNumber})",
                                    subtitle = "معاينة وطباعة ومشاركة المستند بصيغة PDF",
                                    icon = Icons.Default.CheckCircle,
                                    accentColor = colors.green
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        OutlinedButton(
                                            onClick = { activeDetailDoc = lastApprovedDoc },
                                            modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                                            shape = RoundedCornerShape(10.dp),
                                            contentPadding = PaddingValues(horizontal = 4.dp),
                                            border = BorderStroke(1.dp, colors.border),
                                            colors = ButtonDefaults.outlinedButtonColors(contentColor = colors.navyText)
                                        ) {
                                            Icon(Icons.Default.Visibility, contentDescription = null, modifier = Modifier.size(16.dp))
                                            Spacer(Modifier.width(4.dp))
                                            Text("التفاصيل", maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        }
                                        FilledTonalButton(
                                            enabled = !pdfController.isBusy,
                                            onClick = { pdfController.openPreviewAndPrint(lastApprovedDoc) },
                                            modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                                            shape = RoundedCornerShape(10.dp),
                                            contentPadding = PaddingValues(horizontal = 4.dp),
                                            colors = ButtonDefaults.filledTonalButtonColors(
                                                containerColor = colors.surfaceVariant,
                                                contentColor = colors.navyText
                                            )
                                        ) {
                                            Icon(Icons.Default.Print, contentDescription = null, modifier = Modifier.size(16.dp))
                                            Spacer(Modifier.width(4.dp))
                                            Text("طباعة", maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        }
                                        Button(
                                            enabled = !pdfController.isBusy,
                                            onClick = { pdfController.sharePdf(lastApprovedDoc) },
                                            modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                                            shape = RoundedCornerShape(10.dp),
                                            contentPadding = PaddingValues(horizontal = 4.dp),
                                            colors = ButtonDefaults.buttonColors(containerColor = colors.greenButton, contentColor = Color.White)
                                        ) {
                                            Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                                            Spacer(Modifier.width(4.dp))
                                            Text("مشاركة", maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        }
                                    }
                                }
                            }
                        }

                        if (activeWarehouses.isEmpty() || activeItems.isEmpty()) {
                            item {
                                BravoEmptyState(
                                    icon = Icons.Default.Inventory2,
                                    title = "البيانات الأساسية غير مكتملة",
                                    message = "يجب وجود مخزن نشط وصنف نشط واحد على الأقل قبل إنشاء مستند توريد."
                                )
                            }
                        }

                        item {
                            OnyxSectionCard(
                                title = "بيانات مستند التوريد",
                                subtitle = "تحديد المخزن المستلم والمورد والمرجع",
                                icon = Icons.Default.Description,
                                accentColor = colors.navyAccent
                            ) {
                                OutlinedTextField(
                                    value = docNumber,
                                    onValueChange = { docNumber = it },
                                    label = { Text("رقم المستند *") },
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth().testTag("supply_doc_number"),
                                    shape = RoundedCornerShape(12.dp),
                                    colors = bravoTextFieldColors()
                                )
                                BravoDateSelectorField(
                                    label = "تاريخ التوريد",
                                    timestamp = docDate,
                                    dateFormat = settings.dateFormat,
                                    onDateSelected = { docDate = it }
                                )
                                BravoDropdownSelector(
                                    label = "مخزن الاستلام *",
                                    selectedText = selectedWarehouse?.let { "${it.name} (${it.code})" } ?: "",
                                    options = activeWarehouses,
                                    optionLabel = { "${it.name} (${it.code})" + if (it.isDefault) " - افتراضي" else "" },
                                    onSelect = { selectedWarehouse = it }
                                )
                                OutlinedTextField(
                                    value = supplierName,
                                    onValueChange = { supplierName = it },
                                    label = { Text("اسم المورد *") },
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth().testTag("supply_supplier_input"),
                                    shape = RoundedCornerShape(12.dp),
                                    colors = bravoTextFieldColors()
                                )
                                OutlinedTextField(
                                    value = invoiceNumber,
                                    onValueChange = { invoiceNumber = it },
                                    label = { Text("رقم فاتورة المورد (اختياري)") },
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth(),
                                    shape = RoundedCornerShape(12.dp),
                                    colors = bravoTextFieldColors()
                                )
                                OutlinedTextField(
                                    value = notes,
                                    onValueChange = { notes = it },
                                    label = { Text("ملاحظات") },
                                    minLines = 2,
                                    modifier = Modifier.fillMaxWidth(),
                                    shape = RoundedCornerShape(12.dp),
                                    colors = bravoTextFieldColors()
                                )
                            }
                        }

                        item {
                            OnyxSectionCard(
                                title = "إضافة صنف للمستند",
                                subtitle = "أدخل الكمية وسعر الوحدة إن وجد",
                                icon = Icons.Default.Add,
                                accentColor = colors.green
                            ) {
                                BravoDropdownSelector(
                                    label = "اختر الصنف *",
                                    selectedText = pickerItem?.let { "${it.code} - ${it.name} (${it.unit})" } ?: "",
                                    options = activeItems.filter { item -> lines.none { it.item.id == item.id } },
                                    optionLabel = { "${it.code} - ${it.name} (${it.unit})" },
                                    onSelect = { item ->
                                        pickerItem = item
                                        if (priceInput.isBlank() && item.costPrice != null) {
                                            priceInput = item.costPrice.toString()
                                        }
                                    }
                                )
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    DecimalTextField(
                                        value = qtyInput,
                                        onValueChange = { qtyInput = it },
                                        label = "الكمية *",
                                        modifier = Modifier.weight(1f)
                                    )
                                    DecimalTextField(
                                        value = priceInput,
                                        onValueChange = { priceInput = it },
                                        label = "سعر الوحدة (${settings.currencySymbol})",
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                                OutlinedTextField(
                                    value = lineNotesInput,
                                    onValueChange = { lineNotesInput = it },
                                    label = { Text("ملاحظة السطر (اختياري)") },
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth(),
                                    shape = RoundedCornerShape(12.dp),
                                    colors = bravoTextFieldColors()
                                )
                                Button(
                                    onClick = {
                                        val item = pickerItem
                                        val qty = qtyInput.toDoubleOrNull()
                                        val price = if (priceInput.isBlank()) null else priceInput.toDoubleOrNull()
                                        when {
                                            item == null -> {
                                                feedback = "يرجى اختيار صنف أولاً"
                                                feedbackError = true
                                            }
                                            qty == null || qty <= 0.0 -> {
                                                feedback = "يرجى إدخال كمية صحيحة أكبر من صفر"
                                                feedbackError = true
                                            }
                                            priceInput.isNotBlank() && (price == null || price < 0.0) -> {
                                                feedback = "سعر الوحدة غير صالح"
                                                feedbackError = true
                                            }
                                            lines.any { it.item.id == item.id } -> {
                                                feedback = "الصنف مضاف بالفعل في هذا المستند"
                                                feedbackError = true
                                            }
                                            else -> {
                                                lines = lines + SupplyUiLine(item, qty, price, lineNotesInput.trim())
                                                pickerItem = null
                                                qtyInput = ""
                                                priceInput = ""
                                                lineNotesInput = ""
                                                feedback = ""
                                            }
                                        }
                                    },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = 48.dp)
                                        .testTag("supply_add_line_btn"),
                                    shape = RoundedCornerShape(12.dp),
                                    colors = ButtonDefaults.buttonColors(containerColor = colors.primaryButton, contentColor = Color.White)
                                ) {
                                    Icon(Icons.Default.Add, contentDescription = null)
                                    Spacer(Modifier.width(6.dp))
                                    Text("إضافة الصنف إلى القائمة", fontWeight = FontWeight.SemiBold)
                                }
                            }
                        }

                        if (lines.isNotEmpty()) {
                            item {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    OnyxSectionHeader(
                                        title = "أصناف التوريد (${lines.size})",
                                        modifier = Modifier.weight(1f)
                                    )
                                    if (grandTotal > 0.0) {
                                        StatusBadge(
                                            text = "الإجمالي: ${DateTimeUtils.formatCurrency(grandTotal, settings.currencySymbol)}",
                                            containerColor = colors.greenContainer,
                                            contentColor = colors.green
                                        )
                                    }
                                }
                            }

                            itemsIndexed(lines, key = { _, l -> l.item.id }) { idx, line ->
                                val lineTotal = (line.unitPrice ?: 0.0) * line.quantity
                                Card(
                                    modifier = Modifier.fillMaxWidth(),
                                    shape = RoundedCornerShape(14.dp),
                                    colors = CardDefaults.cardColors(containerColor = colors.surface),
                                    border = BorderStroke(1.dp, colors.border)
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(IntrinsicSize.Min),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .width(4.dp)
                                                .fillMaxHeight()
                                                .background(colors.green)
                                        )
                                        Row(
                                            modifier = Modifier
                                                .weight(1f)
                                                .padding(12.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Column(
                                                modifier = Modifier.weight(1f),
                                                verticalArrangement = Arrangement.spacedBy(2.dp)
                                            ) {
                                                Text(
                                                    text = "${idx + 1}. ${line.item.name} (${line.item.code})",
                                                    style = MaterialTheme.typography.titleSmall,
                                                    color = colors.navyText,
                                                    fontWeight = FontWeight.Bold
                                                )
                                                Text(
                                                    text = buildString {
                                                        append("الكمية: ${DateTimeUtils.formatQty(line.quantity)} ${line.item.unit}")
                                                        line.unitPrice?.let {
                                                            append("  •  السعر: ${DateTimeUtils.formatCurrency(it, settings.currencySymbol)}")
                                                            append("  •  الإجمالي: ${DateTimeUtils.formatCurrency(lineTotal, settings.currencySymbol)}")
                                                        }
                                                    },
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = colors.muted
                                                )
                                                if (line.notes.isNotBlank()) {
                                                    Text(line.notes, style = MaterialTheme.typography.labelSmall, color = colors.muted)
                                                }
                                            }
                                            IconButton(
                                                onClick = { lines = lines.filterNot { it.item.id == line.item.id } },
                                                modifier = Modifier.minimumInteractiveComponentSize()
                                            ) {
                                                Icon(Icons.Default.Delete, contentDescription = "إزالة الصنف", tint = colors.red)
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        item {
                            val draftInputs = lines.map {
                                DraftLineInput(
                                    itemId = it.item.id,
                                    quantity = it.quantity,
                                    unitPrice = it.unitPrice,
                                    notes = it.notes
                                )
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                OutlinedButton(
                                    enabled = !isSubmitting && selectedWarehouse != null && lines.isNotEmpty(),
                                    onClick = {
                                        scope.launch {
                                            isSubmitting = true
                                            try {
                                                val savedId = viewModel.saveDraft(
                                                    documentId = currentDocId,
                                                    documentNumber = docNumber,
                                                    documentType = DocumentType.SUPPLY,
                                                    warehouseId = selectedWarehouse!!.id,
                                                    partyName = supplierName,
                                                    invoiceNumber = invoiceNumber,
                                                    notes = notes,
                                                    documentDate = docDate,
                                                    lines = draftInputs
                                                )
                                                currentDocId = savedId
                                                lastApprovedDocId = savedId
                                                feedback = "تم حفظ مسودة التوريد رقم $docNumber بنجاح"
                                                feedbackError = false
                                            } catch (e: Exception) {
                                                feedback = e.message ?: "تعذر حفظ المسودة"
                                                feedbackError = true
                                            } finally {
                                                isSubmitting = false
                                            }
                                        }
                                    },
                                    modifier = Modifier.weight(1f).heightIn(min = 50.dp).testTag("supply_save_draft_btn"),
                                    shape = RoundedCornerShape(12.dp),
                                    border = BorderStroke(1.dp, colors.navyAccent.copy(alpha = 0.45f)),
                                    colors = ButtonDefaults.outlinedButtonColors(contentColor = colors.navyText)
                                ) {
                                    Icon(Icons.Default.Save, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("حفظ كمسودة", fontWeight = FontWeight.SemiBold)
                                }

                                if (activeUser.canApproveDocuments) {
                                    Button(
                                        enabled = !isSubmitting && selectedWarehouse != null && lines.isNotEmpty(),
                                        onClick = {
                                            scope.launch {
                                                isSubmitting = true
                                                try {
                                                    val approvedId = viewModel.saveAndApprove(
                                                        documentId = currentDocId,
                                                        documentNumber = docNumber,
                                                        documentType = DocumentType.SUPPLY,
                                                        warehouseId = selectedWarehouse!!.id,
                                                        partyName = supplierName,
                                                        invoiceNumber = invoiceNumber,
                                                        notes = notes,
                                                        documentDate = docDate,
                                                        lines = draftInputs
                                                    )
                                                    lastApprovedDocId = approvedId
                                                    currentDocId = 0L
                                                    docNumber = viewModel.generateDocumentNumber(DocumentType.SUPPLY)
                                                    supplierName = ""
                                                    invoiceNumber = ""
                                                    notes = ""
                                                    lines = emptyList()
                                                    feedback = "تم اعتماد مستند التوريد وإضافة الأرصدة للمخزن بنجاح"
                                                    feedbackError = false
                                                } catch (e: Exception) {
                                                    feedback = e.message ?: "تعذر اعتماد مستند التوريد"
                                                    feedbackError = true
                                                } finally {
                                                    isSubmitting = false
                                                }
                                            }
                                        },
                                        modifier = Modifier.weight(1f).heightIn(min = 50.dp).testTag("supply_approve_btn"),
                                        shape = RoundedCornerShape(12.dp),
                                        colors = ButtonDefaults.buttonColors(containerColor = colors.greenButton, contentColor = Color.White)
                                    ) {
                                        Icon(Icons.Default.CheckCircle, contentDescription = null, modifier = Modifier.size(18.dp))
                                        Spacer(Modifier.width(6.dp))
                                        Text("حفظ واعتماد", fontWeight = FontWeight.Bold)
                                    }
                                }
                            }
                            if (!activeUser.canApproveDocuments) {
                                Spacer(Modifier.height(6.dp))
                                Text(
                                    text = "حسابك الحالي يسمح بحفظ المسودات فقط؛ يتطلب الاعتماد صلاحية مشرف أو مدير.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = colors.muted
                                )
                            }
                        }
                    }
                } else {
                    // Supply Operations Log Tab
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxSize()
                            .widthIn(max = 880.dp)
                            .align(Alignment.TopCenter)
                            .padding(horizontal = 16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        contentPadding = PaddingValues(top = 12.dp, bottom = 32.dp)
                    ) {
                        if (feedback.isNotBlank()) {
                            item { FeedbackBanner(feedback, feedbackError) { feedback = "" } }
                        }

                        item {
                            OnyxSectionCard(
                                title = "تصفية عمليات التوريد",
                                icon = Icons.Default.Search,
                                accentColor = colors.navyAccent
                            ) {
                                BravoSearchField(
                                    value = logSearch,
                                    onValueChange = { logSearch = it },
                                    label = "بحث برقم التوريد أو المورد أو الفاتورة أو الصنف"
                                )
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    listOf(
                                        null to "الكل",
                                        DocumentStatus.APPROVED to "معتمد",
                                        DocumentStatus.DRAFT to "مسودة",
                                        DocumentStatus.CANCELLED to "ملغي"
                                    ).forEach { (status, label) ->
                                        FilterChip(
                                            selected = logStatusFilter == status,
                                            onClick = { logStatusFilter = status },
                                            label = { Text(label, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                                            colors = onyxFilterChipColors(),
                                            modifier = Modifier.weight(1f)
                                        )
                                    }
                                }
                            }
                        }

                        if (filteredSupplyDocs.isEmpty()) {
                            item {
                                BravoEmptyState(
                                    icon = Icons.Default.History,
                                    title = "لا توجد عمليات توريد مطابقة",
                                    message = "أنشئ مستند توريد جديداً أو عدّل معايير البحث."
                                )
                            }
                        } else {
                            items(filteredSupplyDocs, key = { it.document.id }) { docWithLines ->
                                DocumentOperationLogCard(
                                    docWithLines = docWithLines,
                                    itemMap = itemMap,
                                    warehouseMap = warehouseMap,
                                    settings = settings,
                                    isPdfBusy = pdfController.isBusy,
                                    onViewDetails = { activeDetailDoc = docWithLines },
                                    onPreviewAndPrint = { pdfController.openPreviewAndPrint(docWithLines) },
                                    onSharePdf = { pdfController.sharePdf(docWithLines) }
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    activeDetailDoc?.let { detail ->
        DocumentDetailVoucherDialog(
            detail = detail,
            movements = detailMovements,
            itemMap = itemMap,
            warehouseMap = warehouseMap,
            settings = settings,
            activeUser = activeUser,
            isPdfBusy = pdfController.isBusy,
            onPreviewAndPrint = pdfController.openPreviewAndPrint,
            onSharePdf = pdfController.sharePdf,
            onDismiss = { activeDetailDoc = null },
            onEditDraft = if (detail.document.status == DocumentStatus.DRAFT) {
                { _, id ->
                    scope.launch { loadDraftIntoForm(id) }
                }
            } else null,
            onApproveDraft = if (detail.document.status == DocumentStatus.DRAFT && activeUser.canApproveDocuments) {
                { target ->
                    scope.launch {
                        try {
                            viewModel.approveExistingDraft(target.document.id)
                            activeDetailDoc = null
                            feedback = "تم اعتماد مستند التوريد ${target.document.documentNumber} بنجاح"
                            feedbackError = false
                        } catch (e: Exception) {
                            activeDetailDoc = null
                            feedback = e.message ?: "تعذر اعتماد المستند"
                            feedbackError = true
                        }
                    }
                }
            } else null,
            onDeleteDraft = if (detail.document.status == DocumentStatus.DRAFT) {
                { target ->
                    scope.launch {
                        try {
                            viewModel.deleteDraft(target.document.id)
                            activeDetailDoc = null
                            feedback = "تم حذف المسودة ${target.document.documentNumber}"
                            feedbackError = false
                        } catch (e: Exception) {
                            activeDetailDoc = null
                            feedback = e.message ?: "تعذر حذف المسودة"
                            feedbackError = true
                        }
                    }
                }
            } else null
        )
    }
}
