package com.bravo.warehouse.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.bravo.warehouse.data.dao.DocumentWithLines
import com.bravo.warehouse.data.entity.FactorySettingsEntity
import com.bravo.warehouse.data.entity.ItemEntity
import com.bravo.warehouse.data.entity.StockMovementEntity
import com.bravo.warehouse.data.entity.UserEntity
import com.bravo.warehouse.data.entity.WarehouseEntity
import com.bravo.warehouse.data.model.DocumentStatus
import com.bravo.warehouse.data.model.DocumentType
import com.bravo.warehouse.ui.components.BravoDateSelectorField
import com.bravo.warehouse.ui.components.BravoDropdownSelector
import com.bravo.warehouse.ui.components.BravoEmptyState
import com.bravo.warehouse.ui.components.BravoSearchField
import com.bravo.warehouse.ui.components.BravoTopBar
import com.bravo.warehouse.ui.components.DocumentDetailVoucherDialog
import com.bravo.warehouse.ui.components.DocumentOperationLogCard
import com.bravo.warehouse.ui.components.FeedbackBanner
import com.bravo.warehouse.ui.components.OnyxSectionCard
import com.bravo.warehouse.ui.components.OnyxSectionHeader
import com.bravo.warehouse.ui.components.bravoTextFieldColors
import com.bravo.warehouse.ui.components.onyxFilterChipColors
import com.bravo.warehouse.ui.components.rememberSingleDocumentPdfController
import com.bravo.warehouse.ui.theme.BravoTheme
import com.bravo.warehouse.ui.viewmodel.BravoWarehouseViewModel
import kotlinx.coroutines.launch

@Composable
fun DocumentsScreen(
    viewModel: BravoWarehouseViewModel,
    documents: List<DocumentWithLines>,
    items: List<ItemEntity>,
    warehouses: List<WarehouseEntity>,
    settings: FactorySettingsEntity,
    activeUser: UserEntity,
    onEditDraft: (documentType: String, documentId: Long) -> Unit,
    onBack: () -> Unit
) {
    val colors = BravoTheme.colors
    val scope = rememberCoroutineScope()
    var search by remember { mutableStateOf("") }
    var selectedType by remember { mutableStateOf<String?>(null) }
    var selectedStatus by remember { mutableStateOf<String?>(null) }
    var selectedWarehouse by remember { mutableStateOf<WarehouseEntity?>(null) }
    var fromDate by remember { mutableStateOf<Long?>(null) }
    var toDate by remember { mutableStateOf<Long?>(null) }

    var activeDetailDoc by remember { mutableStateOf<DocumentWithLines?>(null) }
    var detailMovements by remember { mutableStateOf<List<StockMovementEntity>>(emptyList()) }
    var cancelTargetDoc by remember { mutableStateOf<DocumentWithLines?>(null) }

    var feedback by remember { mutableStateOf("") }
    var feedbackError by remember { mutableStateOf(false) }

    val itemMap = remember(items) { items.associateBy { it.id } }
    val warehouseMap = remember(warehouses) { warehouses.associateBy { it.id } }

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

    val filtered = remember(documents, search, selectedType, selectedStatus, selectedWarehouse, fromDate, toDate, itemMap) {
        documents.filter { docWithLines ->
            val d = docWithLines.document
            val matchesType = selectedType == null || d.documentType == selectedType
            val matchesStatus = selectedStatus == null || d.status == selectedStatus
            val matchesWarehouse = selectedWarehouse == null ||
                d.warehouseId == selectedWarehouse!!.id ||
                d.destinationWarehouseId == selectedWarehouse!!.id
            val matchesFrom = fromDate == null || d.documentDate >= fromDate!!
            val matchesTo = toDate == null || d.documentDate <= (toDate!! + 86_399_999L)
            val matchesSearch = search.isBlank() ||
                d.documentNumber.contains(search, ignoreCase = true) ||
                d.partyName.contains(search, ignoreCase = true) ||
                d.department.contains(search, ignoreCase = true) ||
                d.invoiceNumber.contains(search, ignoreCase = true) ||
                d.notes.contains(search, ignoreCase = true) ||
                docWithLines.lines.any { l ->
                    val item = itemMap[l.itemId]
                    item?.name?.contains(search, ignoreCase = true) == true ||
                        item?.code?.contains(search, ignoreCase = true) == true
                }
            matchesType && matchesStatus && matchesWarehouse && matchesFrom && matchesTo && matchesSearch
        }
    }

    LaunchedEffect(activeDetailDoc) {
        val doc = activeDetailDoc
        detailMovements = if (doc != null) viewModel.getMovementsForDocument(doc.document.id) else emptyList()
    }

    Scaffold(
        containerColor = colors.background,
        contentWindowInsets = WindowInsets.safeDrawing,
        topBar = {
            BravoTopBar(
                title = "إدارة المستندات",
                subtitle = "${filtered.size} مستند",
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
                        title = "بحث وتصفية المستندات",
                        subtitle = "فرز حسب الحالة أو النوع أو المخزن أو الفترة",
                        icon = Icons.Default.Search,
                        accentColor = colors.navyAccent
                    ) {
                        BravoSearchField(
                            value = search,
                            onValueChange = { search = it },
                            label = "بحث برقم المستند أو الجهة أو الصنف"
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            listOf(
                                null to "الكل",
                                DocumentStatus.DRAFT to "مسودة",
                                DocumentStatus.APPROVED to "معتمد",
                                DocumentStatus.CANCELLED to "ملغي"
                            ).forEach { (status, label) ->
                                FilterChip(
                                    selected = selectedStatus == status,
                                    onClick = { selectedStatus = status },
                                    label = { Text(label, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                                    colors = onyxFilterChipColors(),
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                        BravoDropdownSelector(
                            label = "نوع المستند",
                            selectedText = selectedType?.let { DocumentType.label(it) } ?: "جميع الأنواع",
                            options = DocumentType.ALL,
                            optionLabel = { DocumentType.label(it) },
                            onSelect = { selectedType = it },
                            includeClearOption = "جميع الأنواع",
                            onClear = { selectedType = null }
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

                item {
                    OnyxSectionHeader(title = "قائمة المستندات (${filtered.size})")
                }

                if (filtered.isEmpty()) {
                    item {
                        BravoEmptyState(
                            icon = Icons.Default.Description,
                            title = "لا توجد مستندات مطابقة",
                            message = "أنشئ مستندات جديدة من الشاشات التشغيلية أو عدّل عوامل التصفية."
                        )
                    }
                } else {
                    items(filtered, key = { it.document.id }) { docWithLines ->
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
            onEditDraft = onEditDraft,
            onApproveDraft = { target ->
                scope.launch {
                    try {
                        viewModel.approveExistingDraft(target.document.id)
                        activeDetailDoc = null
                        feedback = "تم اعتماد المستند ${target.document.documentNumber} بنجاح"
                        feedbackError = false
                    } catch (e: Exception) {
                        activeDetailDoc = null
                        feedback = e.message ?: "تعذر اعتماد المستند"
                        feedbackError = true
                    }
                }
            },
            onDeleteDraft = { target ->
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
            },
            onCancelApproved = { target ->
                cancelTargetDoc = target
                activeDetailDoc = null
            }
        )
    }

    cancelTargetDoc?.let { target ->
        var reason by remember { mutableStateOf("") }
        var reasonErr by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { cancelTargetDoc = null },
            containerColor = colors.surface,
            title = { Text("تأكيد إلغاء ${target.document.documentNumber}", color = colors.red, fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "سيتم إنشاء قيود مخزنية عكسية وإبطال المستند دون حذفه من السجل، مع التحقق من عدم كسر الأرصدة.",
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.muted
                    )
                    OutlinedTextField(
                        value = reason,
                        onValueChange = { reason = it; reasonErr = "" },
                        label = { Text("سبب الإلغاء *") },
                        minLines = 2,
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp),
                        colors = bravoTextFieldColors()
                    )
                    if (reasonErr.isNotBlank()) {
                        Text(reasonErr, color = colors.red, style = MaterialTheme.typography.bodySmall)
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (reason.isBlank()) {
                            reasonErr = "يرجى كتابة سبب الإلغاء"
                        } else {
                            scope.launch {
                                try {
                                    viewModel.cancelApprovedDocument(target.document.id, reason)
                                    cancelTargetDoc = null
                                    feedback = "تم إلغاء المستند وتسجيل القيود العكسية بنجاح"
                                    feedbackError = false
                                } catch (e: Exception) {
                                    reasonErr = e.message ?: "تعذر إلغاء المستند"
                                }
                            }
                        }
                    },
                    shape = RoundedCornerShape(10.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = colors.redButton, contentColor = Color.White)
                ) {
                    Text("تأكيد الإلغاء")
                }
            },
            dismissButton = {
                TextButton(onClick = { cancelTargetDoc = null }) { Text("تراجع", color = colors.navyText) }
            }
        )
    }
}
