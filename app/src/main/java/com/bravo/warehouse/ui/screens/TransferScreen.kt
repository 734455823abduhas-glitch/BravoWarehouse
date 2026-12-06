package com.bravo.warehouse.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.CompareArrows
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
import androidx.compose.ui.unit.dp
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
import com.bravo.warehouse.ui.theme.BravoTheme
import com.bravo.warehouse.ui.viewmodel.BravoWarehouseViewModel
import com.bravo.warehouse.util.DateTimeUtils
import kotlinx.coroutines.launch

private data class TransferUiLine(
    val item: ItemEntity,
    val quantity: Double,
    val notes: String = ""
)

@Composable
fun TransferScreen(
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
    var currentDocId by remember { mutableLongStateOf(draftId) }
    var docNumber by remember { mutableStateOf("") }
    var docDate by remember { mutableLongStateOf(System.currentTimeMillis()) }
    var sourceWarehouse by remember { mutableStateOf<WarehouseEntity?>(null) }
    var destWarehouse by remember { mutableStateOf<WarehouseEntity?>(null) }
    var notes by remember { mutableStateOf("") }
    var lines by remember { mutableStateOf<List<TransferUiLine>>(emptyList()) }

    var pickerItem by remember { mutableStateOf<ItemEntity?>(null) }
    var sourceBalance by remember { mutableStateOf<Double?>(null) }
    var qtyInput by remember { mutableStateOf("") }
    var lineNotesInput by remember { mutableStateOf("") }

    var feedback by remember { mutableStateOf("") }
    var feedbackError by remember { mutableStateOf(false) }
    var isSubmitting by remember { mutableStateOf(false) }

    LaunchedEffect(draftId) {
        if (draftId > 0L) {
            val loaded = viewModel.getDocumentWithLines(draftId)
            if (loaded != null && loaded.document.status == DocumentStatus.DRAFT) {
                currentDocId = loaded.document.id
                docNumber = loaded.document.documentNumber
                docDate = loaded.document.documentDate
                notes = loaded.document.notes
                sourceWarehouse = viewModel.getWarehouseById(loaded.document.warehouseId)
                destWarehouse = loaded.document.destinationWarehouseId?.let { viewModel.getWarehouseById(it) }
                lines = loaded.lines.mapNotNull { l ->
                    val item = viewModel.getItemById(l.itemId) ?: return@mapNotNull null
                    TransferUiLine(item = item, quantity = l.quantity, notes = l.notes)
                }
            }
        } else if (docNumber.isBlank()) {
            docNumber = viewModel.generateDocumentNumber(DocumentType.TRANSFER)
        }
    }

    LaunchedEffect(activeWarehouses) {
        if (draftId == 0L && activeWarehouses.isNotEmpty()) {
            if (sourceWarehouse == null) {
                sourceWarehouse = activeWarehouses.firstOrNull { it.isDefault } ?: activeWarehouses.first()
            }
            if (destWarehouse == null && activeWarehouses.size >= 2) {
                destWarehouse = activeWarehouses.firstOrNull { it.id != sourceWarehouse?.id }
            }
        }
    }

    LaunchedEffect(sourceWarehouse, pickerItem) {
        val src = sourceWarehouse
        val it = pickerItem
        sourceBalance = if (src != null && it != null) viewModel.getBalance(it.id, src.id) else null
    }

    Scaffold(
        containerColor = colors.background,
        contentWindowInsets = WindowInsets.safeDrawing,
        topBar = {
            BravoTopBar(
                title = if (currentDocId > 0L) "تعديل مسودة تحويل" else "تحويل ذري بين المخازن",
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

                if (activeWarehouses.size < 2) {
                    item {
                        BravoEmptyState(
                            icon = Icons.AutoMirrored.Filled.CompareArrows,
                            title = "مطلوب مخزنان نشطان على الأقل",
                            message = "أضف مخزناً ثانياً من شاشة إدارة المخازن لإجراء عمليات التحويل بين المخازن."
                        )
                    }
                }

                item {
                    OnyxSectionCard(
                        title = "بيانات مستند التحويل",
                        subtitle = "نقل متزامن (صرف من المصدر + استلام في الوجهة)",
                        icon = Icons.AutoMirrored.Filled.CompareArrows,
                        accentColor = colors.navyAccent
                    ) {
                        if (sourceWarehouse != null && destWarehouse != null) {
                            StatusBadge(
                                text = "المسار: ${sourceWarehouse!!.name} ⬅ ${destWarehouse!!.name}",
                                containerColor = colors.surfaceVariant,
                                contentColor = colors.navyText
                            )
                        }
                        OutlinedTextField(
                            value = docNumber,
                            onValueChange = { docNumber = it },
                            label = { Text("رقم مستند التحويل *") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth().testTag("transfer_doc_number"),
                            shape = RoundedCornerShape(12.dp),
                            colors = bravoTextFieldColors()
                        )
                        BravoDateSelectorField(
                            label = "تاريخ التحويل",
                            timestamp = docDate,
                            dateFormat = settings.dateFormat,
                            onDateSelected = { docDate = it }
                        )
                        BravoDropdownSelector(
                            label = "المخزن المصدر *",
                            selectedText = sourceWarehouse?.let { "${it.name} (${it.code})" } ?: "",
                            options = activeWarehouses,
                            optionLabel = { "${it.name} (${it.code})" },
                            onSelect = { selected ->
                                sourceWarehouse = selected
                                if (destWarehouse?.id == selected.id) {
                                    destWarehouse = activeWarehouses.firstOrNull { it.id != selected.id }
                                }
                            }
                        )
                        BravoDropdownSelector(
                            label = "المخزن الوجهة *",
                            selectedText = destWarehouse?.let { "${it.name} (${it.code})" } ?: "",
                            options = activeWarehouses.filter { it.id != sourceWarehouse?.id },
                            optionLabel = { "${it.name} (${it.code})" },
                            onSelect = { destWarehouse = it }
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
                        title = "إضافة صنف للتحويل",
                        subtitle = "يتم التحقق من توفر الكمية في المخزن المصدر",
                        icon = Icons.Default.Add,
                        accentColor = colors.navyAccent
                    ) {
                        BravoDropdownSelector(
                            label = "اختر الصنف *",
                            selectedText = pickerItem?.let { "${it.code} - ${it.name} (${it.unit})" } ?: "",
                            options = activeItems.filter { item -> lines.none { it.item.id == item.id } },
                            optionLabel = { "${it.code} - ${it.name} (${it.unit})" },
                            onSelect = { pickerItem = it }
                        )
                        if (pickerItem != null && sourceBalance != null) {
                            val bal = sourceBalance!!
                            StatusBadge(
                                text = "المتاح في مخزن المصدر: ${DateTimeUtils.formatQty(bal)} ${pickerItem!!.unit}",
                                containerColor = if (bal > 0.0) colors.greenContainer else colors.redContainer,
                                contentColor = if (bal > 0.0) colors.green else colors.red
                            )
                        }
                        DecimalTextField(
                            value = qtyInput,
                            onValueChange = { qtyInput = it },
                            label = "الكمية المحولة *"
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
                                val bal = sourceBalance ?: 0.0
                                when {
                                    sourceWarehouse == null -> {
                                        feedback = "يرجى تحديد مخزن المصدر"
                                        feedbackError = true
                                    }
                                    item == null -> {
                                        feedback = "يرجى اختيار صنف"
                                        feedbackError = true
                                    }
                                    qty == null || qty <= 0.0 -> {
                                        feedback = "الكمية يجب أن تكون أكبر من صفر"
                                        feedbackError = true
                                    }
                                    qty > bal + 0.000001 -> {
                                        feedback = "الكمية المطلوبة تتجاوز رصيد مخزن المصدر (${DateTimeUtils.formatQty(bal)})"
                                        feedbackError = true
                                    }
                                    lines.any { it.item.id == item.id } -> {
                                        feedback = "الصنف مضاف بالفعل"
                                        feedbackError = true
                                    }
                                    else -> {
                                        lines = lines + TransferUiLine(item, qty, lineNotesInput.trim())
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
                                .testTag("transfer_add_line_btn"),
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = colors.primaryButton, contentColor = Color.White)
                        ) {
                            Icon(Icons.Default.Add, contentDescription = null)
                            Spacer(Modifier.width(6.dp))
                            Text("إضافة الصنف للقائمة", fontWeight = FontWeight.SemiBold)
                        }
                    }
                }

                if (lines.isNotEmpty()) {
                    item {
                        OnyxSectionHeader(title = "أصناف التحويل (${lines.size})")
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
                                        .background(colors.navyAccent)
                                )
                                Row(
                                    modifier = Modifier
                                        .weight(1f)
                                        .padding(12.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = "${idx + 1}. ${line.item.name} (${line.item.code})",
                                            style = MaterialTheme.typography.titleSmall,
                                            color = colors.navyText,
                                            fontWeight = FontWeight.Bold
                                        )
                                        Text(
                                            text = "الكمية المحولة: ${DateTimeUtils.formatQty(line.quantity)} ${line.item.unit}",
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
                                        Icon(Icons.Default.Delete, contentDescription = "إزالة", tint = colors.red)
                                    }
                                }
                            }
                        }
                    }
                }

                item {
                    val draftInputs = lines.map { DraftLineInput(itemId = it.item.id, quantity = it.quantity, notes = it.notes) }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        OutlinedButton(
                            enabled = !isSubmitting && sourceWarehouse != null && destWarehouse != null && lines.isNotEmpty(),
                            onClick = {
                                scope.launch {
                                    isSubmitting = true
                                    try {
                                        val savedId = viewModel.saveDraft(
                                            documentId = currentDocId,
                                            documentNumber = docNumber,
                                            documentType = DocumentType.TRANSFER,
                                            warehouseId = sourceWarehouse!!.id,
                                            destinationWarehouseId = destWarehouse!!.id,
                                            notes = notes,
                                            documentDate = docDate,
                                            lines = draftInputs
                                        )
                                        currentDocId = savedId
                                        feedback = "تم حفظ مسودة التحويل رقم $docNumber"
                                        feedbackError = false
                                    } catch (e: Exception) {
                                        feedback = e.message ?: "تعذر حفظ المسودة"
                                        feedbackError = true
                                    } finally {
                                        isSubmitting = false
                                    }
                                }
                            },
                            modifier = Modifier.weight(1f).heightIn(min = 50.dp).testTag("transfer_save_draft_btn"),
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
                                enabled = !isSubmitting && sourceWarehouse != null && destWarehouse != null && lines.isNotEmpty(),
                                onClick = {
                                    scope.launch {
                                        isSubmitting = true
                                        try {
                                            viewModel.saveAndApprove(
                                                documentId = currentDocId,
                                                documentNumber = docNumber,
                                                documentType = DocumentType.TRANSFER,
                                                warehouseId = sourceWarehouse!!.id,
                                                destinationWarehouseId = destWarehouse!!.id,
                                                notes = notes,
                                                documentDate = docDate,
                                                lines = draftInputs
                                            )
                                            currentDocId = 0L
                                            docNumber = viewModel.generateDocumentNumber(DocumentType.TRANSFER)
                                            notes = ""
                                            lines = emptyList()
                                            feedback = "تم تنفيذ التحويل الذري (صرف + استلام) في معاملة واحدة بنجاح"
                                            feedbackError = false
                                        } catch (e: Exception) {
                                            feedback = e.message ?: "تعذر تنفيذ التحويل"
                                            feedbackError = true
                                        } finally {
                                            isSubmitting = false
                                        }
                                    }
                                },
                                modifier = Modifier.weight(1f).heightIn(min = 50.dp).testTag("transfer_approve_btn"),
                                shape = RoundedCornerShape(12.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = colors.primaryButton, contentColor = Color.White)
                            ) {
                                Icon(Icons.Default.CheckCircle, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("تنفيذ واعتماد", fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }
        }
    }
}
