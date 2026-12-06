package com.bravo.warehouse.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.AssignmentReturn
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Save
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
import com.bravo.warehouse.data.entity.DocumentEntity
import com.bravo.warehouse.data.entity.FactorySettingsEntity
import com.bravo.warehouse.data.entity.ItemEntity
import com.bravo.warehouse.data.entity.UserEntity
import com.bravo.warehouse.data.entity.WarehouseEntity
import com.bravo.warehouse.data.model.DocumentStatus
import com.bravo.warehouse.data.model.DocumentType
import com.bravo.warehouse.data.repository.DraftLineInput
import com.bravo.warehouse.ui.components.BravoDateSelectorField
import com.bravo.warehouse.ui.components.BravoDropdownSelector
import com.bravo.warehouse.ui.components.BravoEmptyState
import com.bravo.warehouse.ui.components.BravoTopBar
import com.bravo.warehouse.ui.components.DecimalTextField
import com.bravo.warehouse.ui.components.FeedbackBanner
import com.bravo.warehouse.ui.components.OnyxSectionCard
import com.bravo.warehouse.ui.components.OnyxSectionHeader
import com.bravo.warehouse.ui.components.StatusBadge
import com.bravo.warehouse.ui.components.bravoTextFieldColors
import com.bravo.warehouse.ui.components.onyxFilterChipColors
import com.bravo.warehouse.ui.theme.BravoTheme
import com.bravo.warehouse.ui.viewmodel.BravoWarehouseViewModel
import com.bravo.warehouse.util.DateTimeUtils
import kotlinx.coroutines.launch

private data class ReturnUiLine(
    val item: ItemEntity,
    val quantity: Double,
    val maxReturnable: Double,
    val notes: String = ""
)

@Composable
fun ReturnsScreen(
    draftId: Long,
    viewModel: BravoWarehouseViewModel,
    activeItems: List<ItemEntity>,
    warehouses: List<WarehouseEntity>,
    settings: FactorySettingsEntity,
    activeUser: UserEntity,
    onBack: () -> Unit
) {
    val colors = BravoTheme.colors
    val scope = rememberCoroutineScope()
    var currentDocId by remember { mutableLongStateOf(draftId) }
    var returnType by remember { mutableStateOf(DocumentType.RETURN_SUPPLY) }
    var docNumber by remember { mutableStateOf("") }
    var docDate by remember { mutableLongStateOf(System.currentTimeMillis()) }
    var selectedRefDoc by remember { mutableStateOf<DocumentEntity?>(null) }
    var notes by remember { mutableStateOf("") }
    var remainingMap by remember { mutableStateOf<Map<Long, Double>>(emptyMap()) }
    var lines by remember { mutableStateOf<List<ReturnUiLine>>(emptyList()) }

    var pickerItem by remember { mutableStateOf<ItemEntity?>(null) }
    var currentWhBalance by remember { mutableStateOf<Double?>(null) }
    var qtyInput by remember { mutableStateOf("") }
    var lineNotesInput by remember { mutableStateOf("") }

    var feedback by remember { mutableStateOf("") }
    var feedbackError by remember { mutableStateOf(false) }
    var isSubmitting by remember { mutableStateOf(false) }

    val sourceType = if (returnType == DocumentType.RETURN_SUPPLY) DocumentType.SUPPLY else DocumentType.DISPATCH
    val approvedCandidates by remember(sourceType) {
        viewModel.observeApprovedDocumentsByType(sourceType)
    }.collectAsStateWithLifecycle(initialValue = emptyList())

    LaunchedEffect(draftId) {
        if (draftId > 0L) {
            val loaded = viewModel.getDocumentWithLines(draftId)
            if (loaded != null && loaded.document.status == DocumentStatus.DRAFT) {
                currentDocId = loaded.document.id
                returnType = loaded.document.documentType
                docNumber = loaded.document.documentNumber
                docDate = loaded.document.documentDate
                notes = loaded.document.notes
                loaded.document.referenceDocumentId?.let { refId ->
                    val refDoc = viewModel.getDocumentWithLines(refId)?.document
                    selectedRefDoc = refDoc
                    val rem = viewModel.getReturnableRemainingMap(refId)
                    remainingMap = rem
                    lines = loaded.lines.mapNotNull { l ->
                        val item = viewModel.getItemById(l.itemId) ?: return@mapNotNull null
                        ReturnUiLine(
                            item = item,
                            quantity = l.quantity,
                            maxReturnable = rem[l.itemId] ?: l.quantity,
                            notes = l.notes
                        )
                    }
                }
            }
        } else if (docNumber.isBlank()) {
            docNumber = viewModel.generateDocumentNumber(returnType)
        }
    }

    LaunchedEffect(selectedRefDoc) {
        val ref = selectedRefDoc
        if (ref != null) {
            remainingMap = viewModel.getReturnableRemainingMap(ref.id)
        } else {
            remainingMap = emptyMap()
        }
    }

    LaunchedEffect(selectedRefDoc, pickerItem, returnType) {
        val ref = selectedRefDoc
        val it = pickerItem
        currentWhBalance = if (ref != null && it != null && returnType == DocumentType.RETURN_SUPPLY) {
            viewModel.getBalance(it.id, ref.warehouseId)
        } else null
    }

    val refWarehouse = warehouses.firstOrNull { it.id == selectedRefDoc?.warehouseId }
    val returnableItems = remember(remainingMap, activeItems, lines) {
        activeItems.filter { item ->
            (remainingMap[item.id] ?: 0.0) > 0.000001 && lines.none { it.item.id == item.id }
        }
    }

    Scaffold(
        containerColor = colors.background,
        contentWindowInsets = WindowInsets.safeDrawing,
        topBar = {
            BravoTopBar(
                title = if (currentDocId > 0L) "تعديل مسودة مرتجع" else "مستند مرتجعات",
                subtitle = if (docNumber.isNotBlank()) "رقم: $docNumber" else null,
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
                verticalArrangement = Arrangement.spacedBy(12.dp),
                contentPadding = PaddingValues(top = 12.dp, bottom = 32.dp)
            ) {
                if (feedback.isNotBlank()) {
                    item { FeedbackBanner(feedback, feedbackError) { feedback = "" } }
                }

                item {
                    OnyxSectionCard(
                        title = "نوع المرتجع والمستند الأصلي",
                        subtitle = "ربط المرتجع بمستند توريد أو صرف معتمد",
                        icon = Icons.AutoMirrored.Filled.AssignmentReturn,
                        accentColor = colors.amber
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            FilterChip(
                                selected = returnType == DocumentType.RETURN_SUPPLY,
                                enabled = currentDocId == 0L,
                                onClick = {
                                    if (returnType != DocumentType.RETURN_SUPPLY) {
                                        returnType = DocumentType.RETURN_SUPPLY
                                        selectedRefDoc = null
                                        lines = emptyList()
                                        pickerItem = null
                                        scope.launch { docNumber = viewModel.generateDocumentNumber(DocumentType.RETURN_SUPPLY) }
                                    }
                                },
                                label = { Text("مرتجع توريد (للمورد)", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                                colors = onyxFilterChipColors(),
                                modifier = Modifier.weight(1f)
                            )
                            FilterChip(
                                selected = returnType == DocumentType.RETURN_DISPATCH,
                                enabled = currentDocId == 0L,
                                onClick = {
                                    if (returnType != DocumentType.RETURN_DISPATCH) {
                                        returnType = DocumentType.RETURN_DISPATCH
                                        selectedRefDoc = null
                                        lines = emptyList()
                                        pickerItem = null
                                        scope.launch { docNumber = viewModel.generateDocumentNumber(DocumentType.RETURN_DISPATCH) }
                                    }
                                },
                                label = { Text("مرتجع صرف (للمخزن)", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                                colors = onyxFilterChipColors(),
                                modifier = Modifier.weight(1f)
                            )
                        }

                        OutlinedTextField(
                            value = docNumber,
                            onValueChange = { docNumber = it },
                            label = { Text("رقم مستند المرتجع *") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth().testTag("returns_doc_number"),
                            shape = RoundedCornerShape(12.dp),
                            colors = bravoTextFieldColors()
                        )
                        BravoDateSelectorField(
                            label = "تاريخ المرتجع",
                            timestamp = docDate,
                            dateFormat = settings.dateFormat,
                            onDateSelected = { docDate = it }
                        )

                        if (approvedCandidates.isEmpty()) {
                            BravoEmptyState(
                                icon = Icons.AutoMirrored.Filled.AssignmentReturn,
                                title = "لا توجد مستندات أصلية معتمدة",
                                message = if (returnType == DocumentType.RETURN_SUPPLY) {
                                    "يجب وجود مستند توريد معتمد أولاً لربط مرتجع التوريد به."
                                } else {
                                    "يجب وجود مستند صرف معتمد أولاً لربط مرتجع الصرف به."
                                }
                            )
                        } else {
                            BravoDropdownSelector(
                                label = if (returnType == DocumentType.RETURN_SUPPLY) "مستند التوريد الأصلي *" else "مستند الصرف الأصلي *",
                                selectedText = selectedRefDoc?.let { "${it.documentNumber} • ${it.partyName}" } ?: "",
                                options = approvedCandidates,
                                optionLabel = {
                                    "${it.documentNumber} • ${it.partyName} (${DateTimeUtils.formatDate(it.documentDate, settings.dateFormat)})"
                                },
                                onSelect = { ref ->
                                    selectedRefDoc = ref
                                    lines = emptyList()
                                    pickerItem = null
                                    qtyInput = ""
                                }
                            )
                        }

                        selectedRefDoc?.let { ref ->
                            StatusBadge(
                                text = "المخزن: ${refWarehouse?.name ?: "#${ref.warehouseId}"} • الجهة: ${ref.partyName}",
                                containerColor = colors.amberContainer,
                                contentColor = colors.amber
                            )
                        }

                        OutlinedTextField(
                            value = notes,
                            onValueChange = { notes = it },
                            label = { Text("سبب / ملاحظات المرتجع") },
                            minLines = 2,
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(12.dp),
                            colors = bravoTextFieldColors()
                        )
                    }
                }

                if (selectedRefDoc != null) {
                    item {
                        OnyxSectionCard(
                            title = "اختيار الأصناف المرتجعة",
                            subtitle = "الكمية المتبقية القابلة للإرجاع من المستند",
                            icon = Icons.Default.Add,
                            accentColor = colors.navyAccent
                        ) {
                            if (returnableItems.isEmpty() && lines.isEmpty()) {
                                Text(
                                    text = "تم إرجاع كامل الكميات المتاحة في هذا المستند مسبقاً.",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = colors.red
                                )
                            } else {
                                BravoDropdownSelector(
                                    label = "الصنف القابل للإرجاع *",
                                    selectedText = pickerItem?.let { "${it.code} - ${it.name}" } ?: "",
                                    options = returnableItems,
                                    optionLabel = {
                                        val maxR = remainingMap[it.id] ?: 0.0
                                        "${it.name} (متبقي: ${DateTimeUtils.formatQty(maxR)} ${it.unit})"
                                    },
                                    onSelect = { pickerItem = it }
                                )

                                pickerItem?.let { item ->
                                    val maxR = remainingMap[item.id] ?: 0.0
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        StatusBadge(
                                            text = "المتبقي من المستند: ${DateTimeUtils.formatQty(maxR)} ${item.unit}",
                                            containerColor = colors.greenContainer,
                                            contentColor = colors.green
                                        )
                                        currentWhBalance?.let { bal ->
                                            StatusBadge(
                                                text = "بالمخزن: ${DateTimeUtils.formatQty(bal)}",
                                                containerColor = if (bal > 0) colors.greenContainer else colors.redContainer,
                                                contentColor = if (bal > 0) colors.green else colors.red
                                            )
                                        }
                                    }
                                }

                                DecimalTextField(
                                    value = qtyInput,
                                    onValueChange = { qtyInput = it },
                                    label = "الكمية المرتجعة *"
                                )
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
                                        val maxR = item?.let { remainingMap[it.id] ?: 0.0 } ?: 0.0
                                        val whBal = currentWhBalance
                                        when {
                                            item == null -> {
                                                feedback = "يرجى اختيار صنف"
                                                feedbackError = true
                                            }
                                            qty == null || qty <= 0.0 -> {
                                                feedback = "الكمية يجب أن تكون أكبر من صفر"
                                                feedbackError = true
                                            }
                                            qty > maxR + 0.000001 -> {
                                                feedback = "كمية المرتجع تتجاوز المتبقي بالمستند الأصلي (${DateTimeUtils.formatQty(maxR)})"
                                                feedbackError = true
                                            }
                                            returnType == DocumentType.RETURN_SUPPLY && whBal != null && qty > whBal + 0.000001 -> {
                                                feedback = "الرصيد الحالي بالمخزن (${DateTimeUtils.formatQty(whBal)}) لا يكفي لإرجاع الكمية للمورد"
                                                feedbackError = true
                                            }
                                            else -> {
                                                lines = lines + ReturnUiLine(item, qty, maxR, lineNotesInput.trim())
                                                pickerItem = null
                                                qtyInput = ""
                                                lineNotesInput = ""
                                                feedback = ""
                                            }
                                        }
                                    },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = 48.dp)
                                        .testTag("returns_add_line_btn"),
                                    shape = RoundedCornerShape(12.dp),
                                    colors = ButtonDefaults.buttonColors(containerColor = colors.primaryButton, contentColor = Color.White)
                                ) {
                                    Icon(Icons.Default.Add, contentDescription = null)
                                    Spacer(Modifier.width(6.dp))
                                    Text("إضافة للمرتجع", fontWeight = FontWeight.SemiBold)
                                }
                            }
                        }
                    }
                }

                if (lines.isNotEmpty()) {
                    item {
                        OnyxSectionHeader(title = "أصناف المرتجع (${lines.size})")
                    }
                    itemsIndexed(lines, key = { _, l -> l.item.id }) { idx, line ->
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
                                        .background(colors.amber)
                                )
                                Row(
                                    modifier = Modifier
                                        .weight(1f)
                                        .padding(12.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = "${idx + 1}. ${line.item.name}",
                                            style = MaterialTheme.typography.titleSmall,
                                            color = colors.navyText,
                                            fontWeight = FontWeight.Bold
                                        )
                                        Text(
                                            text = "الكمية المرتجعة: ${DateTimeUtils.formatQty(line.quantity)} ${line.item.unit} (الحد الأقصى: ${DateTimeUtils.formatQty(line.maxReturnable)})",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = colors.muted
                                        )
                                    }
                                    IconButton(
                                        onClick = { lines = lines.filterNot { it.item.id == line.item.id } },
                                        modifier = Modifier.minimumInteractiveComponentSize()
                                    ) {
                                        Icon(Icons.Default.Delete, contentDescription = "إزالة", tint = colors.red)
                                    }
                                }
                            }
                        }
                    }
                }

                item {
                    val ref = selectedRefDoc
                    val draftInputs = lines.map { DraftLineInput(itemId = it.item.id, quantity = it.quantity, notes = it.notes) }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        OutlinedButton(
                            enabled = !isSubmitting && ref != null && lines.isNotEmpty(),
                            onClick = {
                                scope.launch {
                                    isSubmitting = true
                                    try {
                                        val savedId = viewModel.saveDraft(
                                            documentId = currentDocId,
                                            documentNumber = docNumber,
                                            documentType = returnType,
                                            warehouseId = ref!!.warehouseId,
                                            referenceDocumentId = ref.id,
                                            partyName = ref.partyName,
                                            department = ref.department,
                                            invoiceNumber = ref.invoiceNumber,
                                            notes = notes,
                                            documentDate = docDate,
                                            lines = draftInputs
                                        )
                                        currentDocId = savedId
                                        feedback = "تم حفظ مسودة المرتجع رقم $docNumber"
                                        feedbackError = false
                                    } catch (e: Exception) {
                                        feedback = e.message ?: "تعذر حفظ المسودة"
                                        feedbackError = true
                                    } finally {
                                        isSubmitting = false
                                    }
                                }
                            },
                            modifier = Modifier.weight(1f).heightIn(min = 50.dp).testTag("returns_save_draft_btn"),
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
                                enabled = !isSubmitting && ref != null && lines.isNotEmpty(),
                                onClick = {
                                    scope.launch {
                                        isSubmitting = true
                                        try {
                                            viewModel.saveAndApprove(
                                                documentId = currentDocId,
                                                documentNumber = docNumber,
                                                documentType = returnType,
                                                warehouseId = ref!!.warehouseId,
                                                referenceDocumentId = ref.id,
                                                partyName = ref.partyName,
                                                department = ref.department,
                                                invoiceNumber = ref.invoiceNumber,
                                                notes = notes,
                                                documentDate = docDate,
                                                lines = draftInputs
                                            )
                                            currentDocId = 0L
                                            docNumber = viewModel.generateDocumentNumber(returnType)
                                            selectedRefDoc = null
                                            notes = ""
                                            lines = emptyList()
                                            feedback = "تم اعتماد مستند المرتجع وتحديث الأرصدة بنجاح"
                                            feedbackError = false
                                        } catch (e: Exception) {
                                            feedback = e.message ?: "تعذر اعتماد مستند المرتجع"
                                            feedbackError = true
                                        } finally {
                                            isSubmitting = false
                                        }
                                    }
                                },
                                modifier = Modifier.weight(1f).heightIn(min = 50.dp).testTag("returns_approve_btn"),
                                shape = RoundedCornerShape(12.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = colors.amberButton, contentColor = Color.White)
                            ) {
                                Icon(Icons.Default.CheckCircle, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("حفظ واعتماد", fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }
        }
    }
}
