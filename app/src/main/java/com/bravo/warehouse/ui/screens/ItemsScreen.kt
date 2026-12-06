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
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.filled.Search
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
import com.bravo.warehouse.data.entity.FactorySettingsEntity
import com.bravo.warehouse.data.entity.ItemEntity
import com.bravo.warehouse.data.entity.UserEntity
import com.bravo.warehouse.ui.components.BravoEmptyState
import com.bravo.warehouse.ui.components.BravoSearchField
import com.bravo.warehouse.ui.components.BravoTopBar
import com.bravo.warehouse.ui.components.DecimalTextField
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
fun ItemsScreen(
    viewModel: BravoWarehouseViewModel,
    items: List<ItemEntity>,
    balances: List<ItemWarehouseBalanceTuple>,
    settings: FactorySettingsEntity,
    activeUser: UserEntity,
    onBack: () -> Unit
) {
    val colors = BravoTheme.colors
    val scope = rememberCoroutineScope()
    var search by remember { mutableStateOf("") }
    var filterMode by remember { mutableIntStateOf(0) } // 0: Active, 1: Inactive, 2: All
    var editingItem by remember { mutableStateOf<ItemEntity?>(null) }
    var showFormDialog by remember { mutableStateOf(false) }
    var feedback by remember { mutableStateOf("") }
    var feedbackError by remember { mutableStateOf(false) }

    val balanceByItem = remember(balances) {
        balances.groupBy { it.itemId }.mapValues { (_, list) -> list.sumOf { it.balance } }
    }

    val lowCount = remember(items, balanceByItem) {
        items.count { item ->
            item.isActive && item.reorderLevel > 0.0 && (balanceByItem[item.id] ?: 0.0) <= item.reorderLevel
        }
    }

    val filtered = remember(items, search, filterMode) {
        items.filter { item ->
            val matchesStatus = when (filterMode) {
                0 -> item.isActive
                1 -> !item.isActive
                else -> true
            }
            val matchesQuery = search.isBlank() ||
                item.name.contains(search, ignoreCase = true) ||
                item.code.contains(search, ignoreCase = true) ||
                item.category.contains(search, ignoreCase = true)
            matchesStatus && matchesQuery
        }
    }

    Scaffold(
        containerColor = colors.background,
        contentWindowInsets = WindowInsets.safeDrawing,
        topBar = {
            BravoTopBar(
                title = "إدارة الأصناف",
                subtitle = "${items.count { it.isActive }} نشط • ${items.count { !it.isActive }} معطل",
                onBack = onBack
            )
        },
        floatingActionButton = {
            if (activeUser.canManageMasterData) {
                FloatingActionButton(
                    onClick = {
                        editingItem = null
                        showFormDialog = true
                    },
                    containerColor = colors.redButton,
                    contentColor = Color.White,
                    modifier = Modifier.testTag("add_item_fab")
                ) {
                    Icon(Icons.Default.Add, contentDescription = "إضافة صنف")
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
                            Triple("إجمالي الأصناف", items.size.toString(), colors.navyAccent),
                            Triple("الأصناف النشطة", items.count { it.isActive }.toString(), colors.green),
                            Triple("منخفضة المخزون", lowCount.toString(), if (lowCount > 0) colors.red else colors.muted)
                        )
                    )
                }

                item {
                    OnyxSectionCard(
                        title = "بحث وتصفية الأصناف",
                        icon = Icons.Default.Search,
                        accentColor = colors.navyAccent
                    ) {
                        BravoSearchField(
                            value = search,
                            onValueChange = { search = it },
                            label = "بحث بكود الصنف أو اسمه أو الفئة"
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
                            icon = Icons.Default.Inventory2,
                            title = "لا توجد أصناف مطابقة",
                            message = if (items.isEmpty()) "اضغط على زر (+) لإضافة أول صنف في المصنع." else "جرّب تعديل نص البحث أو تصفية الحالة."
                        )
                    }
                } else {
                    items(filtered, key = { it.id }) { item ->
                        val totalBal = balanceByItem[item.id] ?: 0.0
                        val isLow = item.isActive && item.reorderLevel > 0.0 && totalBal <= item.reorderLevel
                        val cardAccent = when {
                            !item.isActive -> colors.red
                            isLow -> colors.amber
                            else -> colors.green
                        }
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(16.dp),
                            colors = CardDefaults.cardColors(containerColor = colors.surface),
                            border = BorderStroke(1.dp, if (isLow) colors.amber else colors.border)
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(IntrinsicSize.Min)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .width(5.dp)
                                        .fillMaxHeight()
                                        .background(cardAccent)
                                )
                                Column(
                                    modifier = Modifier
                                        .weight(1f)
                                        .padding(14.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = item.name,
                                                style = MaterialTheme.typography.titleMedium,
                                                color = colors.navyText,
                                                fontWeight = FontWeight.Bold
                                            )
                                            Text(
                                                text = "الكود: ${item.code}  •  الوحدة: ${item.unit}",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = colors.muted
                                            )
                                        }
                                        StatusBadge(
                                            text = if (item.isActive) "نشط" else "معطل",
                                            containerColor = if (item.isActive) colors.greenContainer else colors.redContainer,
                                            contentColor = if (item.isActive) colors.green else colors.red
                                        )
                                    }

                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        StatusBadge(
                                            text = "الرصيد: ${DateTimeUtils.formatQty(totalBal)} ${item.unit}",
                                            containerColor = if (isLow) colors.amberContainer else colors.surfaceVariant,
                                            contentColor = if (isLow) colors.amber else colors.onSurface
                                        )
                                        StatusBadge(
                                            text = "حد الطلب: ${DateTimeUtils.formatQty(item.reorderLevel)}",
                                            containerColor = colors.background,
                                            contentColor = colors.muted
                                        )
                                        item.costPrice?.let { cost ->
                                            StatusBadge(
                                                text = DateTimeUtils.formatCurrency(cost, settings.currencySymbol),
                                                containerColor = colors.background,
                                                contentColor = colors.navyText
                                            )
                                        }
                                    }

                                    if (item.category.isNotBlank() || item.description.isNotBlank()) {
                                        Text(
                                            text = listOfNotNull(
                                                item.category.takeIf { it.isNotBlank() }?.let { "الفئة: $it" },
                                                item.description.takeIf { it.isNotBlank() }
                                            ).joinToString("  •  "),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = colors.muted
                                        )
                                    }

                                    if (activeUser.canManageMasterData) {
                                        HorizontalDivider(color = colors.divider)
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            OutlinedButton(
                                                onClick = {
                                                    editingItem = item
                                                    showFormDialog = true
                                                },
                                                modifier = Modifier.weight(1f).heightIn(min = 44.dp),
                                                shape = RoundedCornerShape(10.dp),
                                                border = BorderStroke(1.dp, colors.border),
                                                colors = ButtonDefaults.outlinedButtonColors(contentColor = colors.navyText)
                                            ) {
                                                Icon(Icons.Default.Edit, contentDescription = null, modifier = Modifier.size(16.dp))
                                                Spacer(Modifier.width(4.dp))
                                                Text("تعديل")
                                            }
                                            OutlinedButton(
                                                onClick = {
                                                    scope.launch {
                                                        try {
                                                            viewModel.toggleItemActive(item.id, !item.isActive)
                                                            feedback = if (item.isActive) "تم تعطيل الصنف «${item.name}»" else "تمت إعادة تفعيل الصنف «${item.name}»"
                                                            feedbackError = false
                                                        } catch (e: Exception) {
                                                            feedback = e.message ?: "تعذر تغيير حالة الصنف"
                                                            feedbackError = true
                                                        }
                                                    }
                                                },
                                                modifier = Modifier.weight(1f).heightIn(min = 44.dp),
                                                shape = RoundedCornerShape(10.dp),
                                                border = BorderStroke(1.dp, (if (item.isActive) colors.red else colors.green).copy(alpha = 0.4f)),
                                                colors = ButtonDefaults.outlinedButtonColors(
                                                    contentColor = if (item.isActive) colors.red else colors.green
                                                )
                                            ) {
                                                Icon(
                                                    imageVector = if (item.isActive) Icons.Default.Block else Icons.Default.CheckCircle,
                                                    contentDescription = null,
                                                    modifier = Modifier.size(16.dp)
                                                )
                                                Spacer(Modifier.width(4.dp))
                                                Text(if (item.isActive) "تعطيل" else "إعادة تفعيل")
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
        ItemFormDialog(
            initial = editingItem,
            currencySymbol = settings.currencySymbol,
            onDismiss = { showFormDialog = false },
            onSave = { code, name, category, unit, reorder, cost, desc, onError ->
                scope.launch {
                    try {
                        viewModel.saveItem(
                            id = editingItem?.id ?: 0L,
                            code = code,
                            name = name,
                            category = category,
                            unit = unit,
                            reorderLevel = reorder,
                            costPrice = cost,
                            description = desc
                        )
                        showFormDialog = false
                        feedback = if (editingItem == null) "تمت إضافة الصنف بنجاح" else "تم تعديل الصنف بنجاح"
                        feedbackError = false
                    } catch (e: Exception) {
                        onError(e.message ?: "تعذر حفظ الصنف")
                    }
                }
            }
        )
    }
}

@Composable
private fun ItemFormDialog(
    initial: ItemEntity?,
    currencySymbol: String,
    onDismiss: () -> Unit,
    onSave: (String, String, String, String, Double, Double?, String, (String) -> Unit) -> Unit
) {
    val colors = BravoTheme.colors
    var code by remember(initial) { mutableStateOf(initial?.code ?: "") }
    var name by remember(initial) { mutableStateOf(initial?.name ?: "") }
    var category by remember(initial) { mutableStateOf(initial?.category ?: "مواد خام") }
    var unit by remember(initial) { mutableStateOf(initial?.unit ?: "كجم") }
    var reorder by remember(initial) { mutableStateOf(initial?.reorderLevel?.let { DateTimeUtils.formatQty(it) } ?: "0") }
    var cost by remember(initial) { mutableStateOf(initial?.costPrice?.toString() ?: "") }
    var description by remember(initial) { mutableStateOf(initial?.description ?: "") }
    var errorText by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = colors.surface,
        title = {
            Text(
                text = if (initial == null) "إضافة صنف جديد" else "تعديل بيانات الصنف",
                color = colors.navyText,
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 440.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = code,
                    onValueChange = { code = it; errorText = "" },
                    label = { Text("كود الصنف (فريد) *") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                    colors = bravoTextFieldColors()
                )
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it; errorText = "" },
                    label = { Text("اسم الصنف *") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                    colors = bravoTextFieldColors()
                )
                OutlinedTextField(
                    value = category,
                    onValueChange = { category = it },
                    label = { Text("التصنيف / الفئة") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                    colors = bravoTextFieldColors()
                )
                OutlinedTextField(
                    value = unit,
                    onValueChange = { unit = it; errorText = "" },
                    label = { Text("وحدة القياس *") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                    colors = bravoTextFieldColors()
                )
                DecimalTextField(
                    value = reorder,
                    onValueChange = { reorder = it; errorText = "" },
                    label = "حد إعادة الطلب"
                )
                DecimalTextField(
                    value = cost,
                    onValueChange = { cost = it; errorText = "" },
                    label = "التكلفة التقديرية ($currencySymbol) - اختياري"
                )
                OutlinedTextField(
                    value = description,
                    onValueChange = { description = it },
                    label = { Text("الوصف") },
                    minLines = 2,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                    colors = bravoTextFieldColors()
                )
                if (errorText.isNotBlank()) {
                    Text(errorText, color = colors.red, style = MaterialTheme.typography.bodySmall)
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val reorderVal = reorder.trim().ifBlank { "0" }.toDoubleOrNull()
                    val costVal = if (cost.isBlank()) null else cost.trim().toDoubleOrNull()
                    when {
                        code.isBlank() -> errorText = "يرجى إدخال كود الصنف"
                        name.isBlank() -> errorText = "يرجى إدخال اسم الصنف"
                        unit.isBlank() -> errorText = "يرجى إدخال وحدة القياس"
                        reorderVal == null || reorderVal < 0.0 -> errorText = "حد إعادة الطلب غير صالح"
                        cost.isNotBlank() && (costVal == null || costVal < 0.0) -> errorText = "قيمة التكلفة غير صالحة"
                        else -> onSave(code, name, category, unit, reorderVal, costVal, description) { err ->
                            errorText = err
                        }
                    }
                },
                shape = RoundedCornerShape(10.dp),
                colors = ButtonDefaults.buttonColors(containerColor = colors.primaryButton, contentColor = Color.White)
            ) {
                Text("حفظ")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("إلغاء", color = colors.navyText) }
        }
    )
}
