package com.bravo.warehouse.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Factory
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.StarOutline
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.bravo.warehouse.data.dao.ItemWarehouseBalanceTuple
import com.bravo.warehouse.data.entity.UserEntity
import com.bravo.warehouse.data.entity.WarehouseEntity
import com.bravo.warehouse.ui.components.BravoEmptyState
import com.bravo.warehouse.ui.components.BravoSearchField
import com.bravo.warehouse.ui.components.BravoTopBar
import com.bravo.warehouse.ui.components.FeedbackBanner
import com.bravo.warehouse.ui.components.OnyxKpiSummaryRow
import com.bravo.warehouse.ui.components.OnyxSectionCard
import com.bravo.warehouse.ui.components.StatusBadge
import com.bravo.warehouse.ui.components.bravoTextFieldColors
import com.bravo.warehouse.ui.components.onyxFilterChipColors
import com.bravo.warehouse.ui.theme.BravoTheme
import com.bravo.warehouse.ui.viewmodel.BravoWarehouseViewModel
import com.bravo.warehouse.util.DateTimeUtils
import kotlinx.coroutines.launch

@Composable
fun WarehousesScreen(
    viewModel: BravoWarehouseViewModel,
    warehouses: List<WarehouseEntity>,
    balances: List<ItemWarehouseBalanceTuple>,
    activeUser: UserEntity,
    onBack: () -> Unit
) {
    val colors = BravoTheme.colors
    val scope = rememberCoroutineScope()
    var search by remember { mutableStateOf("") }
    var filterMode by remember { mutableIntStateOf(2) } // All by default
    var editingWarehouse by remember { mutableStateOf<WarehouseEntity?>(null) }
    var showFormDialog by remember { mutableStateOf(false) }
    var warehouseToDelete by remember { mutableStateOf<WarehouseEntity?>(null) }
    var feedback by remember { mutableStateOf("") }
    var feedbackError by remember { mutableStateOf(false) }

    val balanceByWarehouse = remember(balances) {
        balances.groupBy { it.warehouseId }.mapValues { (_, list) -> list.sumOf { it.balance } }
    }

    val filtered = remember(warehouses, search, filterMode) {
        warehouses.filter { w ->
            val matchesStatus = when (filterMode) {
                0 -> w.isActive
                1 -> !w.isActive
                else -> true
            }
            val matchesSearch = search.isBlank() ||
                w.name.contains(search, ignoreCase = true) ||
                w.code.contains(search, ignoreCase = true) ||
                w.location.contains(search, ignoreCase = true)
            matchesStatus && matchesSearch
        }
    }

    Scaffold(
        containerColor = colors.background,
        contentWindowInsets = WindowInsets.safeDrawing,
        topBar = {
            BravoTopBar(
                title = "إدارة المخازن",
                subtitle = "${warehouses.count { it.isActive }} نشط • ${warehouses.count { !it.isActive }} معطل",
                onBack = onBack
            )
        },
        floatingActionButton = {
            if (activeUser.canManageMasterData) {
                FloatingActionButton(
                    onClick = {
                        editingWarehouse = null
                        showFormDialog = true
                    },
                    containerColor = colors.redButton,
                    contentColor = Color.White,
                    modifier = Modifier.testTag("add_warehouse_fab")
                ) {
                    Icon(Icons.Default.Add, contentDescription = "إضافة مخزن")
                }
            }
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
                contentPadding = PaddingValues(top = 12.dp, bottom = 88.dp)
            ) {
                if (feedback.isNotBlank()) {
                    item {
                        FeedbackBanner(
                            message = feedback,
                            isError = feedbackError,
                            onDismiss = { feedback = "" }
                        )
                    }
                }

                item {
                    OnyxKpiSummaryRow(
                        items = listOf(
                            Triple("إجمالي المخازن", warehouses.size.toString(), colors.navyAccent),
                            Triple("المخازن النشطة", warehouses.count { it.isActive }.toString(), colors.green),
                            Triple("المخازن المعطلة", warehouses.count { !it.isActive }.toString(), colors.red)
                        )
                    )
                }

                item {
                    OnyxSectionCard(
                        title = "بحث وتصفية المخازن",
                        icon = Icons.Default.Search,
                        accentColor = colors.navyAccent
                    ) {
                        BravoSearchField(
                            value = search,
                            onValueChange = { search = it },
                            label = "بحث باسم المخزن أو الكود أو الموقع"
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            listOf("النشطة", "المعطلة", "الكل").forEachIndexed { idx, label ->
                                FilterChip(
                                    selected = filterMode == idx,
                                    onClick = { filterMode = idx },
                                    label = { Text(label, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                                    colors = onyxFilterChipColors(),
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                    }
                }

                if (filtered.isEmpty()) {
                    item {
                        BravoEmptyState(
                            icon = Icons.Default.Factory,
                            title = "لا توجد مخازن مطابقة",
                            message = if (warehouses.isEmpty()) "اضغط على زر (+) لإضافة أول مخزن للمصنع." else "لا توجد نتائج مطابقة للبحث."
                        )
                    }
                } else {
                    items(filtered, key = { it.id }) { warehouse ->
                        val stockQty = balanceByWarehouse[warehouse.id] ?: 0.0
                        val cardAccent = when {
                            warehouse.isDefault -> colors.navyAccent
                            warehouse.isActive -> colors.green
                            else -> colors.red
                        }
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(16.dp),
                            colors = CardDefaults.cardColors(containerColor = colors.surface),
                            border = BorderStroke(1.dp, if (warehouse.isDefault) colors.navyAccent else colors.border)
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
                                                text = warehouse.name,
                                                style = MaterialTheme.typography.titleMedium,
                                                color = colors.navyText,
                                                fontWeight = FontWeight.Bold
                                            )
                                            Text(
                                                text = "الكود: ${warehouse.code}" +
                                                    if (warehouse.location.isNotBlank()) "  •  ${warehouse.location}" else "",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = colors.muted
                                            )
                                        }
                                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                            if (warehouse.isDefault) {
                                                StatusBadge(
                                                    text = "افتراضي",
                                                    containerColor = colors.surfaceVariant,
                                                    contentColor = colors.navyText
                                                )
                                            }
                                            StatusBadge(
                                                text = if (warehouse.isActive) "نشط" else "معطل",
                                                containerColor = if (warehouse.isActive) colors.greenContainer else colors.redContainer,
                                                contentColor = if (warehouse.isActive) colors.green else colors.red
                                            )
                                        }
                                    }

                                    Text(
                                        text = "إجمالي الكميات بالمخزن: ${DateTimeUtils.formatQty(stockQty)}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = colors.navyText,
                                        fontWeight = FontWeight.SemiBold
                                    )

                                    if (warehouse.description.isNotBlank()) {
                                        Text(
                                            text = warehouse.description,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = colors.muted
                                        )
                                    }

                                    if (activeUser.canManageMasterData) {
                                        HorizontalDivider(color = colors.divider)
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            OutlinedButton(
                                                onClick = {
                                                    editingWarehouse = warehouse
                                                    showFormDialog = true
                                                },
                                                modifier = Modifier.weight(1f).heightIn(min = 44.dp),
                                                contentPadding = PaddingValues(horizontal = 6.dp),
                                                shape = RoundedCornerShape(10.dp),
                                                border = BorderStroke(1.dp, colors.border),
                                                colors = ButtonDefaults.outlinedButtonColors(contentColor = colors.navyText)
                                            ) {
                                                Icon(Icons.Default.Edit, contentDescription = null, modifier = Modifier.size(15.dp))
                                                Spacer(Modifier.width(4.dp))
                                                Text("تعديل", style = MaterialTheme.typography.labelMedium, maxLines = 1)
                                            }

                                            if (warehouse.isActive && !warehouse.isDefault) {
                                                OutlinedButton(
                                                    onClick = {
                                                        scope.launch {
                                                            try {
                                                                viewModel.setDefaultWarehouse(warehouse.id)
                                                                feedback = "تم تعيين «${warehouse.name}» كمخزن افتراضي"
                                                                feedbackError = false
                                                            } catch (e: Exception) {
                                                                feedback = e.message ?: "تعذر التعيين"
                                                                feedbackError = true
                                                            }
                                                        }
                                                    },
                                                    modifier = Modifier.weight(1f).heightIn(min = 44.dp),
                                                    contentPadding = PaddingValues(horizontal = 6.dp),
                                                    shape = RoundedCornerShape(10.dp),
                                                    border = BorderStroke(1.dp, colors.border),
                                                    colors = ButtonDefaults.outlinedButtonColors(contentColor = colors.navyText)
                                                ) {
                                                    Icon(Icons.Default.StarOutline, contentDescription = null, modifier = Modifier.size(15.dp))
                                                    Spacer(Modifier.width(4.dp))
                                                    Text("افتراضي", style = MaterialTheme.typography.labelMedium, maxLines = 1)
                                                }
                                            } else if (warehouse.isDefault) {
                                                OutlinedButton(
                                                    onClick = {},
                                                    enabled = false,
                                                    modifier = Modifier.weight(1f).heightIn(min = 44.dp),
                                                    contentPadding = PaddingValues(horizontal = 6.dp),
                                                    shape = RoundedCornerShape(10.dp),
                                                    colors = ButtonDefaults.outlinedButtonColors(disabledContentColor = colors.muted)
                                                ) {
                                                    Icon(Icons.Default.Star, contentDescription = null, modifier = Modifier.size(15.dp))
                                                    Spacer(Modifier.width(4.dp))
                                                    Text("افتراضي", style = MaterialTheme.typography.labelMedium, maxLines = 1)
                                                }
                                            }

                                            OutlinedButton(
                                                onClick = {
                                                    scope.launch {
                                                        try {
                                                            viewModel.toggleWarehouseActive(warehouse.id, !warehouse.isActive)
                                                            feedback = if (warehouse.isActive) "تم تعطيل المخزن" else "تمت إعادة تفعيل المخزن"
                                                            feedbackError = false
                                                        } catch (e: Exception) {
                                                            feedback = e.message ?: "تعذر تغيير الحالة"
                                                            feedbackError = true
                                                        }
                                                    }
                                                },
                                                modifier = Modifier.weight(1f).heightIn(min = 44.dp),
                                                contentPadding = PaddingValues(horizontal = 6.dp),
                                                shape = RoundedCornerShape(10.dp),
                                                border = BorderStroke(1.dp, (if (warehouse.isActive) colors.red else colors.green).copy(alpha = 0.4f)),
                                                colors = ButtonDefaults.outlinedButtonColors(
                                                    contentColor = if (warehouse.isActive) colors.red else colors.green
                                                )
                                            ) {
                                                Icon(
                                                    imageVector = if (warehouse.isActive) Icons.Default.Block else Icons.Default.CheckCircle,
                                                    contentDescription = null,
                                                    modifier = Modifier.size(15.dp)
                                                )
                                                Spacer(Modifier.width(4.dp))
                                                Text(if (warehouse.isActive) "تعطيل" else "تفعيل", style = MaterialTheme.typography.labelMedium, maxLines = 1)
                                            }

                                            IconButton(
                                                onClick = { warehouseToDelete = warehouse },
                                                modifier = Modifier.minimumInteractiveComponentSize()
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Default.DeleteOutline,
                                                    contentDescription = "حذف المخزن",
                                                    tint = colors.red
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
        }
    }

    if (showFormDialog) {
        WarehouseFormDialog(
            initial = editingWarehouse,
            onDismiss = { showFormDialog = false },
            onSave = { code, name, location, desc, isDefault, onError ->
                scope.launch {
                    try {
                        viewModel.saveWarehouse(
                            id = editingWarehouse?.id ?: 0L,
                            code = code,
                            name = name,
                            location = location,
                            description = desc,
                            isDefault = isDefault
                        )
                        showFormDialog = false
                        feedback = if (editingWarehouse == null) "تمت إضافة المخزن بنجاح" else "تم تحديث بيانات المخزن"
                        feedbackError = false
                    } catch (e: Exception) {
                        onError(e.message ?: "تعذر حفظ المخزن")
                    }
                }
            }
        )
    }

    warehouseToDelete?.let { w ->
        AlertDialog(
            onDismissRequest = { warehouseToDelete = null },
            containerColor = colors.surface,
            title = { Text("حذف المخزن", color = colors.navyText, fontWeight = FontWeight.Bold) },
            text = {
                Text(
                    "هل تريد حذف مخزن «${w.name}» نهائياً؟ (يُسمح بالحذف فقط إذا لم تكن عليه أي حركات أو مستندات).",
                    color = colors.onSurface
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        val id = w.id
                        warehouseToDelete = null
                        scope.launch {
                            try {
                                viewModel.deleteWarehouse(id)
                                feedback = "تم حذف المخزن نهائياً"
                                feedbackError = false
                            } catch (e: Exception) {
                                feedback = e.message ?: "لا يمكن حذف هذا المخزن"
                                feedbackError = true
                            }
                        }
                    },
                    colors = ButtonDefaults.textButtonColors(contentColor = colors.red)
                ) { Text("حذف") }
            },
            dismissButton = {
                TextButton(onClick = { warehouseToDelete = null }) { Text("إلغاء", color = colors.navyText) }
            }
        )
    }
}

@Composable
private fun WarehouseFormDialog(
    initial: WarehouseEntity?,
    onDismiss: () -> Unit,
    onSave: (String, String, String, String, Boolean, (String) -> Unit) -> Unit
) {
    val colors = BravoTheme.colors
    var code by remember(initial) { mutableStateOf(initial?.code ?: "") }
    var name by remember(initial) { mutableStateOf(initial?.name ?: "") }
    var location by remember(initial) { mutableStateOf(initial?.location ?: "") }
    var description by remember(initial) { mutableStateOf(initial?.description ?: "") }
    var isDefault by remember(initial) { mutableStateOf(initial?.isDefault ?: false) }
    var errorText by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = colors.surface,
        title = {
            Text(
                text = if (initial == null) "إضافة مخزن جديد" else "تعديل المخزن",
                color = colors.navyText,
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 420.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = code,
                    onValueChange = { code = it; errorText = "" },
                    label = { Text("كود المخزن (فريد) *") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                    colors = bravoTextFieldColors()
                )
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it; errorText = "" },
                    label = { Text("اسم المخزن *") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                    colors = bravoTextFieldColors()
                )
                OutlinedTextField(
                    value = location,
                    onValueChange = { location = it },
                    label = { Text("الموقع / العنبر") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                    colors = bravoTextFieldColors()
                )
                OutlinedTextField(
                    value = description,
                    onValueChange = { description = it },
                    label = { Text("ملاحظات") },
                    minLines = 2,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                    colors = bravoTextFieldColors()
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("تعيين كمخزن افتراضي", style = MaterialTheme.typography.bodyMedium, color = colors.onSurface)
                    Switch(
                        checked = isDefault,
                        onCheckedChange = { isDefault = it },
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = Color.White,
                            checkedTrackColor = colors.primaryButton,
                            uncheckedThumbColor = colors.muted,
                            uncheckedTrackColor = colors.surfaceVariant,
                            uncheckedBorderColor = colors.border
                        )
                    )
                }
                if (errorText.isNotBlank()) {
                    Text(errorText, color = colors.red, style = MaterialTheme.typography.bodySmall)
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    when {
                        code.isBlank() -> errorText = "يرجى إدخال كود المخزن"
                        name.isBlank() -> errorText = "يرجى إدخال اسم المخزن"
                        else -> onSave(code, name, location, description, isDefault) { errorText = it }
                    }
                },
                shape = RoundedCornerShape(10.dp),
                colors = ButtonDefaults.buttonColors(containerColor = colors.primaryButton, contentColor = Color.White)
            ) { Text("حفظ") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("إلغاء", color = colors.navyText) }
        }
    )
}
