package com.bravo.warehouse.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.PlaylistAddCheck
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
import com.bravo.warehouse.ui.components.OnyxKpiSummaryRow
import com.bravo.warehouse.ui.components.OnyxSectionCard
import com.bravo.warehouse.ui.components.OnyxSectionHeader
import com.bravo.warehouse.ui.components.StatusBadge
import com.bravo.warehouse.ui.components.bravoTextFieldColors
import com.bravo.warehouse.ui.theme.BravoTheme
import com.bravo.warehouse.ui.viewmodel.BravoWarehouseViewModel
import com.bravo.warehouse.util.DateTimeUtils
import kotlinx.coroutines.launch
import kotlin.math.abs

private data class StocktakingUiLine(
    val item: ItemEntity,
    val systemQuantity: Double,
    val actualText: String
) {
    val actualValue: Double? get() = actualText.trim().toDoubleOrNull()
}

@Composable
fun StocktakingScreen(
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
    var selectedWarehouse by remember { mutableStateOf<WarehouseEntity?>(null) }
    var notes by remember { mutableStateOf("") }
    var lines by remember { mutableStateOf<List<StocktakingUiLine>>(emptyList()) }
    var manualCandidates by remember { mutableStateOf<List<ItemEntity>>(emptyList()) }
    var pickerItem by remember { mutableStateOf<ItemEntity?>(null) }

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
                selectedWarehouse = viewModel.getWarehouseById(loaded.document.warehouseId)
                lines = loaded.lines.mapNotNull { l ->
                    val item = viewModel.getItemById(l.itemId) ?: return@mapNotNull null
                    val liveSys = viewModel.getBalance(item.id, loaded.document.warehouseId)
                    val actual = l.actualQuantity ?: l.quantity
                    StocktakingUiLine(
                        item = item,
                        systemQuantity = liveSys,
                        actualText = DateTimeUtils.formatQty(actual).replace(",", "")
                    )
                }
            }
        } else if (docNumber.isBlank()) {
            docNumber = viewModel.generateDocumentNumber(DocumentType.STOCKTAKING)
        }
    }

    LaunchedEffect(activeWarehouses) {
        if (selectedWarehouse == null && activeWarehouses.isNotEmpty() && draftId == 0L) {
            selectedWarehouse = activeWarehouses.firstOrNull { it.isDefault } ?: activeWarehouses.first()
        }
    }

    LaunchedEffect(selectedWarehouse, activeItems) {
        val wh = selectedWarehouse
        manualCandidates = if (wh != null) {
            viewModel.getManualStocktakingCandidatesForWarehouse(wh.id)
        } else {
            emptyList()
        }
        if (pickerItem != null && manualCandidates.none { it.id == pickerItem?.id }) {
            pickerItem = null
        }
    }

    val summary = remember(lines) {
        var surplusItems = 0
        var deficitItems = 0
        var matchedItems = 0
        lines.forEach { l ->
            val act = l.actualValue ?: l.systemQuantity
            val diff = act - l.systemQuantity
            when {
                diff > 0.000001 -> surplusItems++
                diff < -0.000001 -> deficitItems++
                else -> matchedItems++
            }
        }
        Triple(surplusItems, deficitItems, matchedItems)
    }

    Scaffold(
        containerColor = colors.background,
        contentWindowInsets = WindowInsets.safeDrawing,
        topBar = {
            BravoTopBar(
                title = if (currentDocId > 0L) "مراجعة مسودة جرد" else "الجرد والتسويات المخزنية",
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

                if (activeWarehouses.isEmpty() || activeItems.isEmpty()) {
                    item {
                        BravoEmptyState(
                            icon = Icons.AutoMirrored.Filled.PlaylistAddCheck,
                            title = "البيانات الأساسية غير مكتملة",
                            message = "يجب وجود مخزن نشط وصنف نشط واحد على الأقل لإجراء الجرد."
                        )
                    }
                }

                item {
                    OnyxSectionCard(
                        title = "إعداد جلسة الجرد",
                        subtitle = "معزول حسب المخزن المحدد بدقة",
                        icon = Icons.AutoMirrored.Filled.PlaylistAddCheck,
                        accentColor = colors.navyLightAccent
                    ) {
                        OutlinedTextField(
                            value = docNumber,
                            onValueChange = { docNumber = it },
                            label = { Text("رقم مستند الجرد *") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth().testTag("stocktaking_doc_number"),
                            shape = RoundedCornerShape(12.dp),
                            colors = bravoTextFieldColors()
                        )
                        BravoDateSelectorField(
                            label = "تاريخ الجرد",
                            timestamp = docDate,
                            dateFormat = settings.dateFormat,
                            onDateSelected = { docDate = it }
                        )
                        BravoDropdownSelector(
                            label = "المخزن المراد جرده *",
                            selectedText = selectedWarehouse?.let { "${it.name} (${it.code})" } ?: "",
                            options = activeWarehouses,
                            optionLabel = { "${it.name} (${it.code})" },
                            onSelect = { wh ->
                                selectedWarehouse = wh
                                pickerItem = null
                                scope.launch {
                                    val eligibleIds = viewModel
                                        .getManualStocktakingCandidatesForWarehouse(wh.id)
                                        .map { it.id }
                                        .toSet()
                                    lines = lines
                                        .filter { it.item.id in eligibleIds }
                                        .map { line ->
                                            val oldSysText = DateTimeUtils.formatQty(line.systemQuantity).replace(",", "")
                                            val bal = viewModel.getBalance(line.item.id, wh.id)
                                            val newSysText = DateTimeUtils.formatQty(bal).replace(",", "")
                                            line.copy(
                                                systemQuantity = bal,
                                                actualText = if (line.actualText == oldSysText) newSysText else line.actualText
                                            )
                                        }
                                }
                            }
                        )
                        OutlinedTextField(
                            value = notes,
                            onValueChange = { notes = it },
                            label = { Text("ملاحظات لجنة الجرد") },
                            minLines = 2,
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(12.dp),
                            colors = bravoTextFieldColors()
                        )

                        Button(
                            enabled = selectedWarehouse != null && activeItems.isNotEmpty(),
                            onClick = {
                                val wh = selectedWarehouse ?: return@Button
                                scope.launch {
                                    val warehouseItems = viewModel.getStocktakingItemsForWarehouse(wh.id)
                                    if (warehouseItems.isEmpty()) {
                                        lines = emptyList()
                                        feedback = "لا توجد أصناف ذات رصيد أو حركة مسجلة في «${wh.name}»"
                                        feedbackError = false
                                    } else {
                                        val newLines = warehouseItems.map { (item, sysBal) ->
                                            val existing = lines.firstOrNull { it.item.id == item.id }
                                            StocktakingUiLine(
                                                item = item,
                                                systemQuantity = sysBal,
                                                actualText = existing?.actualText ?: DateTimeUtils.formatQty(sysBal).replace(",", "")
                                            )
                                        }
                                        lines = newLines
                                        feedback = "تم تحميل ${newLines.size} صنفاً من مخزن «${wh.name}» بأرصدتها الدفترية الحالية"
                                        feedbackError = false
                                    }
                                }
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .testTag("stocktaking_load_all_btn"),
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = colors.primaryButton, contentColor = Color.White)
                        ) {
                            Icon(Icons.AutoMirrored.Filled.PlaylistAddCheck, contentDescription = null)
                            Spacer(Modifier.width(6.dp))
                            Text("تحميل أصناف المخزن المحدد", fontWeight = FontWeight.SemiBold)
                        }
                    }
                }

                item {
                    OnyxSectionCard(
                        title = "إضافة صنف منفرد للجرد",
                        subtitle = "الأصناف المرتبطة بالمخزن المحدد فقط",
                        icon = Icons.Default.Add,
                        accentColor = colors.navyAccent
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(modifier = Modifier.weight(1f)) {
                                BravoDropdownSelector(
                                    label = "اختر الصنف",
                                    selectedText = pickerItem?.let { "${it.code} - ${it.name}" } ?: "",
                                    options = manualCandidates.filter { item -> lines.none { it.item.id == item.id } },
                                    optionLabel = { "${it.code} - ${it.name} (${it.unit})" },
                                    onSelect = { pickerItem = it }
                                )
                            }
                            FilledTonalButton(
                                enabled = pickerItem != null && selectedWarehouse != null,
                                onClick = {
                                    val wh = selectedWarehouse ?: return@FilledTonalButton
                                    val it = pickerItem ?: return@FilledTonalButton
                                    scope.launch {
                                        val bal = viewModel.getBalance(it.id, wh.id)
                                        lines = lines + StocktakingUiLine(
                                            item = it,
                                            systemQuantity = bal,
                                            actualText = DateTimeUtils.formatQty(bal).replace(",", "")
                                        )
                                        pickerItem = null
                                    }
                                },
                                modifier = Modifier.heightIn(min = 52.dp),
                                shape = RoundedCornerShape(12.dp),
                                colors = ButtonDefaults.filledTonalButtonColors(
                                    containerColor = colors.surfaceVariant,
                                    contentColor = colors.navyText
                                )
                            ) {
                                Icon(Icons.Default.Add, contentDescription = "إضافة")
                            }
                        }
                    }
                }

                if (lines.isNotEmpty()) {
                    item {
                        OnyxKpiSummaryRow(
                            items = listOf(
                                Triple("زيادة", summary.first.toString(), colors.green),
                                Triple("عجز", summary.second.toString(), colors.red),
                                Triple("مطابق", summary.third.toString(), colors.navyAccent)
                            )
                        )
                    }

                    item {
                        OnyxSectionHeader(title = "قائمة الجرد (${lines.size} صنف)")
                    }

                    itemsIndexed(lines, key = { _, l -> l.item.id }) { idx, line ->
                        val actual = line.actualValue
                        val diff = if (actual != null) actual - line.systemQuantity else null
                        val lineAccent = when {
                            diff == null -> colors.amber
                            diff > 0.000001 -> colors.green
                            diff < -0.000001 -> colors.red
                            else -> colors.navyAccent
                        }
                        Card(
                            modifier = Modifier.fillMaxWidth(),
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
                                        .background(lineAccent)
                                )
                                Column(
                                    modifier = Modifier
                                        .weight(1f)
                                        .padding(12.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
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
                                                text = "الكمية الدفترية: ${DateTimeUtils.formatQty(line.systemQuantity)} ${line.item.unit}",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = colors.muted
                                            )
                                        }
                                        if (diff != null) {
                                            val (txt, bg, fg) = when {
                                                diff > 0.000001 -> Triple("زيادة +${DateTimeUtils.formatQty(diff)}", colors.greenContainer, colors.green)
                                                diff < -0.000001 -> Triple("عجز -${DateTimeUtils.formatQty(abs(diff))}", colors.redContainer, colors.red)
                                                else -> Triple("مطابق", colors.surfaceVariant, colors.navyText)
                                            }
                                            StatusBadge(txt, bg, fg)
                                        } else {
                                            StatusBadge("أدخل الفعلي", colors.amberContainer, colors.amber)
                                        }
                                        IconButton(
                                            onClick = { lines = lines.filterNot { it.item.id == line.item.id } },
                                            modifier = Modifier.minimumInteractiveComponentSize()
                                        ) {
                                            Icon(Icons.Default.Delete, contentDescription = "حذف السطر", tint = colors.red)
                                        }
                                    }
                                    DecimalTextField(
                                        value = line.actualText,
                                        onValueChange = { newVal ->
                                            lines = lines.map {
                                                if (it.item.id == line.item.id) it.copy(actualText = newVal) else it
                                            }
                                        },
                                        label = "الكمية الفعلية (${line.item.unit}) *"
                                    )
                                }
                            }
                        }
                    }
                }

                item {
                    val allValid = lines.isNotEmpty() && lines.all { it.actualValue != null && it.actualValue!! >= 0.0 }
                    val draftInputs = lines.mapNotNull { l ->
                        val actual = l.actualValue ?: return@mapNotNull null
                        DraftLineInput(
                            itemId = l.item.id,
                            quantity = actual,
                            actualQuantity = actual
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        OutlinedButton(
                            enabled = !isSubmitting && selectedWarehouse != null && allValid,
                            onClick = {
                                scope.launch {
                                    isSubmitting = true
                                    try {
                                        val savedId = viewModel.saveDraft(
                                            documentId = currentDocId,
                                            documentNumber = docNumber,
                                            documentType = DocumentType.STOCKTAKING,
                                            warehouseId = selectedWarehouse!!.id,
                                            notes = notes,
                                            documentDate = docDate,
                                            lines = draftInputs
                                        )
                                        currentDocId = savedId
                                        feedback = "تم حفظ مسودة الجرد رقم $docNumber للمراجعة"
                                        feedbackError = false
                                    } catch (e: Exception) {
                                        feedback = e.message ?: "تعذر حفظ المسودة"
                                        feedbackError = true
                                    } finally {
                                        isSubmitting = false
                                    }
                                }
                            },
                            modifier = Modifier.weight(1f).heightIn(min = 50.dp).testTag("stocktaking_save_draft_btn"),
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, colors.navyAccent.copy(alpha = 0.45f)),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = colors.navyText)
                        ) {
                            Icon(Icons.Default.Save, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("حفظ للمراجعة", fontWeight = FontWeight.SemiBold)
                        }

                        if (activeUser.canApproveDocuments) {
                            Button(
                                enabled = !isSubmitting && selectedWarehouse != null && allValid,
                                onClick = {
                                    scope.launch {
                                        isSubmitting = true
                                        try {
                                            viewModel.saveAndApprove(
                                                documentId = currentDocId,
                                                documentNumber = docNumber,
                                                documentType = DocumentType.STOCKTAKING,
                                                warehouseId = selectedWarehouse!!.id,
                                                notes = notes,
                                                documentDate = docDate,
                                                lines = draftInputs
                                            )
                                            currentDocId = 0L
                                            docNumber = viewModel.generateDocumentNumber(DocumentType.STOCKTAKING)
                                            notes = ""
                                            lines = emptyList()
                                            feedback = "تم اعتماد الجرد وتسجيل حركات تسوية الفروقات بنجاح"
                                            feedbackError = false
                                        } catch (e: Exception) {
                                            feedback = e.message ?: "تعذر اعتماد الجرد"
                                            feedbackError = true
                                        } finally {
                                            isSubmitting = false
                                        }
                                    }
                                },
                                modifier = Modifier.weight(1f).heightIn(min = 50.dp).testTag("stocktaking_approve_btn"),
                                shape = RoundedCornerShape(12.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = colors.greenButton, contentColor = Color.White)
                            ) {
                                Icon(Icons.Default.CheckCircle, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("اعتماد الجرد", fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }
        }
    }
}
