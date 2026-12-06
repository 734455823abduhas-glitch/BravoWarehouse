package com.bravo.warehouse.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.AssignmentReturn
import androidx.compose.material.icons.automirrored.filled.CallMade
import androidx.compose.material.icons.automirrored.filled.CallReceived
import androidx.compose.material.icons.automirrored.filled.CompareArrows
import androidx.compose.material.icons.automirrored.filled.PlaylistAddCheck
import androidx.compose.material.icons.filled.Assessment
import androidx.compose.material.icons.filled.Backup
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Factory
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Timeline
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.bravo.warehouse.data.dao.DocumentWithLines
import com.bravo.warehouse.data.entity.FactorySettingsEntity
import com.bravo.warehouse.data.entity.ItemEntity
import com.bravo.warehouse.data.entity.StockMovementEntity
import com.bravo.warehouse.data.entity.UserEntity
import com.bravo.warehouse.data.entity.WarehouseEntity
import com.bravo.warehouse.data.model.MovementType
import com.bravo.warehouse.data.model.UserRole
import com.bravo.warehouse.ui.components.BravoEmptyState
import com.bravo.warehouse.ui.components.DocumentDetailVoucherDialog
import com.bravo.warehouse.ui.components.FactoryLogoImage
import com.bravo.warehouse.ui.components.FeedbackBanner
import com.bravo.warehouse.ui.components.OnyxSectionCard
import com.bravo.warehouse.ui.components.OnyxSectionHeader
import com.bravo.warehouse.ui.components.StatusBadge
import com.bravo.warehouse.ui.components.rememberSingleDocumentPdfController
import com.bravo.warehouse.ui.navigation.BravoRoute
import com.bravo.warehouse.ui.theme.BravoRed
import com.bravo.warehouse.ui.theme.BravoTheme
import com.bravo.warehouse.ui.viewmodel.DashboardStats
import com.bravo.warehouse.util.DateTimeUtils

private data class DashboardMenuItem(
    val title: String,
    val subtitle: String,
    val icon: ImageVector,
    val accent: Color,
    val route: BravoRoute,
    val testTag: String
)

@Composable
fun DashboardScreen(
    stats: DashboardStats,
    settings: FactorySettingsEntity,
    activeUser: UserEntity,
    items: List<ItemEntity>,
    warehouses: List<WarehouseEntity>,
    documents: List<DocumentWithLines> = emptyList(),
    movements: List<StockMovementEntity> = emptyList(),
    onNavigate: (BravoRoute) -> Unit
) {
    val colors = BravoTheme.colors
    var showLowStockDialog by remember { mutableStateOf(false) }
    var activeDetailDoc by remember { mutableStateOf<DocumentWithLines?>(null) }
    var feedback by remember { mutableStateOf("") }
    var feedbackError by remember { mutableStateOf(false) }

    val itemMap = remember(items) { items.associateBy { it.id } }
    val warehouseMap = remember(warehouses) { warehouses.associateBy { it.id } }
    val docMap = remember(documents) { documents.associateBy { it.document.id } }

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

    val operationMenus = remember(colors) {
        listOf(
            DashboardMenuItem("التوريد", "استلام بضائع ومواد", Icons.AutoMirrored.Filled.CallReceived, colors.green, BravoRoute.Supply(), "menu_supply"),
            DashboardMenuItem("الصرف", "صرف للأقسام والإنتاج", Icons.AutoMirrored.Filled.CallMade, colors.red, BravoRoute.Dispatch(), "menu_dispatch"),
            DashboardMenuItem("التحويلات", "نقل بين المخازن", Icons.AutoMirrored.Filled.CompareArrows, colors.navyAccent, BravoRoute.Transfer(), "menu_transfer"),
            DashboardMenuItem("المرتجعات", "مرتجع توريد وصرف", Icons.AutoMirrored.Filled.AssignmentReturn, colors.amber, BravoRoute.Returns(), "menu_returns"),
            DashboardMenuItem("الجرد", "عد فعلي وتسويات", Icons.AutoMirrored.Filled.PlaylistAddCheck, colors.navyLightAccent, BravoRoute.Stocktaking(), "menu_stocktaking"),
            DashboardMenuItem("المستندات", "مسودات ومعتمدات", Icons.Default.Description, colors.navyAccent, BravoRoute.Documents, "menu_documents")
        )
    }

    val adminMenus = remember(colors) {
        listOf(
            DashboardMenuItem("الأصناف", "دليل الأصناف والأسعار", Icons.Default.Inventory2, colors.green, BravoRoute.Items, "menu_items"),
            DashboardMenuItem("المخازن", "المخازن والافتراضي", Icons.Default.Factory, colors.navyLightAccent, BravoRoute.Warehouses, "menu_warehouses"),
            DashboardMenuItem("التقارير", "تحليل وPDF وExcel", Icons.Default.Assessment, colors.red, BravoRoute.Reports, "menu_reports"),
            DashboardMenuItem("النسخ الاحتياطي", "تصدير واستعادة", Icons.Default.Backup, colors.green, BravoRoute.Backup, "menu_backup"),
            DashboardMenuItem("سجل التدقيق", "مراقبة العمليات", Icons.Default.History, colors.amber, BravoRoute.AuditLog, "menu_audit"),
            DashboardMenuItem("الإعدادات", "المصنع والمستخدمون", Icons.Default.Settings, colors.navyAccent, BravoRoute.Settings, "menu_settings")
        )
    }

    Scaffold(
        containerColor = colors.background,
        contentWindowInsets = WindowInsets.safeDrawing
    ) { padding ->
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
        ) {
            val menuColumns = if (maxWidth >= 600.dp) 3 else 2

            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 960.dp)
                    .align(Alignment.TopCenter)
                    .padding(horizontal = 16.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
                contentPadding = PaddingValues(top = 12.dp, bottom = 24.dp)
            ) {
                if (feedback.isNotBlank()) {
                    item { FeedbackBanner(feedback, feedbackError) { feedback = "" } }
                }

                // Onyx Pro Executive Header Card
                item {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(22.dp),
                        colors = CardDefaults.cardColors(containerColor = Color.Transparent),
                        elevation = CardDefaults.cardElevation(defaultElevation = 4.dp)
                    ) {
                        Column(modifier = Modifier.fillMaxWidth()) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(
                                        Brush.linearGradient(
                                            colors = colors.topBarGradient
                                        )
                                    )
                                    .drawBehind {
                                        val stripeColor = Color.White.copy(alpha = 0.045f)
                                        drawCircle(
                                            color = stripeColor,
                                            radius = size.height * 0.65f,
                                            center = Offset(size.width * 0.08f, size.height * 0.15f)
                                        )
                                        drawCircle(
                                            color = BravoRed.copy(alpha = 0.12f),
                                            radius = size.height * 0.42f,
                                            center = Offset(size.width * 0.94f, size.height * 0.88f)
                                        )
                                    }
                                    .padding(18.dp)
                            ) {
                                Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                                    ) {
                                        FactoryLogoImage(logoPath = settings.logoPath, size = 54.dp)
                                        Column(modifier = Modifier.weight(1f)) {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                                            ) {
                                                Surface(
                                                    shape = RoundedCornerShape(6.dp),
                                                    color = BravoRed
                                                ) {
                                                    Text(
                                                        text = "ONYX ERP",
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = Color.White,
                                                        fontWeight = FontWeight.Bold,
                                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                                    )
                                                }
                                                Text(
                                                    text = "Bravo Warehouse",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = Color.White.copy(alpha = 0.78f),
                                                    fontWeight = FontWeight.Medium
                                                )
                                            }
                                            Spacer(Modifier.height(2.dp))
                                            Text(
                                                text = settings.factoryName,
                                                style = MaterialTheme.typography.titleMedium,
                                                color = Color.White,
                                                fontWeight = FontWeight.Bold,
                                                maxLines = 2,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Text(
                                                text = "${activeUser.fullName} • ${UserRole.label(activeUser.role)}",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = Color.White.copy(alpha = 0.84f),
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                        Surface(
                                            shape = RoundedCornerShape(12.dp),
                                            color = Color.White.copy(alpha = 0.12f),
                                            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.2f))
                                        ) {
                                            IconButton(
                                                onClick = { onNavigate(BravoRoute.Settings) },
                                                modifier = Modifier.minimumInteractiveComponentSize()
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Default.Settings,
                                                    contentDescription = "الإعدادات",
                                                    tint = Color.White
                                                )
                                            }
                                        }
                                    }

                                    HorizontalDivider(color = Color.White.copy(alpha = 0.16f))

                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        HeroStatPill(
                                            label = "الأصناف النشطة",
                                            value = stats.activeItemsCount.toString(),
                                            modifier = Modifier.weight(1f)
                                        )
                                        HeroStatPill(
                                            label = "المخازن النشطة",
                                            value = stats.activeWarehousesCount.toString(),
                                            modifier = Modifier.weight(1f)
                                        )
                                        HeroStatPill(
                                            label = "إجمالي الأرصدة",
                                            value = DateTimeUtils.formatQty(stats.totalStockQuantity),
                                            modifier = Modifier.weight(1f)
                                        )
                                    }

                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        Surface(
                                            modifier = Modifier.weight(1f),
                                            shape = RoundedCornerShape(12.dp),
                                            color = Color.White.copy(alpha = 0.12f),
                                            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.15f))
                                        ) {
                                            Column(modifier = Modifier.padding(10.dp)) {
                                                Text(
                                                    text = "قيمة المخزون المقدرة",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = Color.White.copy(alpha = 0.8f)
                                                )
                                                Text(
                                                    text = if (stats.valuedItemsCount > 0) {
                                                        DateTimeUtils.formatCurrency(stats.totalStockValue, settings.currencySymbol)
                                                    } else {
                                                        "أضف تكلفة الأصناف للاحتساب"
                                                    },
                                                    style = MaterialTheme.typography.titleSmall,
                                                    color = Color.White,
                                                    fontWeight = FontWeight.Bold,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                        }

                                        Surface(
                                            modifier = Modifier
                                                .weight(1f)
                                                .clip(RoundedCornerShape(12.dp))
                                                .clickable { showLowStockDialog = true }
                                                .testTag("dashboard_low_stock_card"),
                                            shape = RoundedCornerShape(12.dp),
                                            color = if (stats.lowStockAlerts.isNotEmpty()) {
                                                colors.redButton
                                            } else {
                                                colors.greenButton.copy(alpha = 0.92f)
                                            },
                                            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.25f))
                                        ) {
                                            Row(
                                                modifier = Modifier.padding(10.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Default.WarningAmber,
                                                    contentDescription = "تنبيهات الحد الأدنى",
                                                    tint = Color.White,
                                                    modifier = Modifier.size(22.dp)
                                                )
                                                Column {
                                                    Text(
                                                        text = "تنبيهات الحد الأدنى",
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = Color.White.copy(alpha = 0.92f)
                                                    )
                                                    Text(
                                                        text = "${stats.lowStockAlerts.size} صنف",
                                                        style = MaterialTheme.typography.titleSmall,
                                                        color = Color.White,
                                                        fontWeight = FontWeight.Bold
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                            // Onyx Crimson bottom signature bar
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(4.dp)
                                    .background(BravoRed)
                            )
                        }
                    }
                }

                // Movement Volume Pulse Summary
                item {
                    OnyxSectionCard(
                        title = "ملخص حركة المخزون التراكمي",
                        subtitle = "مقارنة الوارد والمنصرف والتحويلات المعتمدة",
                        icon = Icons.Default.Timeline,
                        accentColor = colors.navyAccent
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            VolumeChip(
                                title = "إجمالي الوارد",
                                qty = DateTimeUtils.formatQty(stats.totalSupplyQty),
                                bg = colors.greenContainer,
                                fg = colors.green,
                                modifier = Modifier.weight(1f)
                            )
                            VolumeChip(
                                title = "إجمالي المنصرف",
                                qty = DateTimeUtils.formatQty(stats.totalDispatchQty),
                                bg = colors.redContainer,
                                fg = colors.red,
                                modifier = Modifier.weight(1f)
                            )
                            VolumeChip(
                                title = "إجمالي التحويلات",
                                qty = DateTimeUtils.formatQty(stats.totalTransferQty),
                                bg = colors.surfaceVariant,
                                fg = colors.navyText,
                                modifier = Modifier.weight(1f)
                            )
                        }

                        val totalVolume = stats.totalSupplyQty + stats.totalDispatchQty + stats.totalTransferQty
                        if (totalVolume > 0.0) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(7.dp)
                                    .clip(RoundedCornerShape(4.dp))
                                    .background(colors.divider),
                                horizontalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                val supplyWeight = (stats.totalSupplyQty / totalVolume).toFloat().coerceAtLeast(0.02f)
                                val dispatchWeight = (stats.totalDispatchQty / totalVolume).toFloat().coerceAtLeast(0.02f)
                                val transferWeight = (stats.totalTransferQty / totalVolume).toFloat().coerceAtLeast(0.02f)
                                if (stats.totalSupplyQty > 0.0) {
                                    Box(modifier = Modifier.weight(supplyWeight).fillMaxHeight().background(colors.green))
                                }
                                if (stats.totalDispatchQty > 0.0) {
                                    Box(modifier = Modifier.weight(dispatchWeight).fillMaxHeight().background(colors.red))
                                }
                                if (stats.totalTransferQty > 0.0) {
                                    Box(modifier = Modifier.weight(transferWeight).fillMaxHeight().background(colors.navyAccent))
                                }
                            }
                        }
                    }
                }

                // Section 1: Warehouse Operations Grid
                item {
                    OnyxSectionHeader(
                        title = "العمليات المخزنية",
                        subtitle = "حركات التوريد والصرف والتحويلات والجرد"
                    )
                }

                items(operationMenus.chunked(menuColumns)) { rowItems ->
                    DashboardMenuRow(
                        rowItems = rowItems,
                        columns = menuColumns,
                        onNavigate = onNavigate
                    )
                }

                // Section 2: Master Data, Reports & Administration
                item {
                    OnyxSectionHeader(
                        title = "إدارة البيانات والتقارير",
                        subtitle = "الأصناف والمخازن والتقارير والإعدادات"
                    )
                }

                items(adminMenus.chunked(menuColumns)) { rowItems ->
                    DashboardMenuRow(
                        rowItems = rowItems,
                        columns = menuColumns,
                        onNavigate = onNavigate
                    )
                }

                // Recent Stock Movements
                item {
                    OnyxSectionHeader(
                        title = "آخر الحركات المخزنية",
                        subtitle = "اضغط على أي حركة لمعاينة المستند وطباعته",
                        actionLabel = "عرض المستندات",
                        onAction = { onNavigate(BravoRoute.Documents) }
                    )
                }

                if (stats.recentMovements.isEmpty()) {
                    item {
                        BravoEmptyState(
                            icon = Icons.Default.Inventory2,
                            title = "لا توجد حركات مخزنية بعد",
                            message = "ابدأ بإضافة المخازن والأصناف ثم أنشئ أول مستند توريد."
                        )
                    }
                } else {
                    items(stats.recentMovements, key = { it.id }) { mov ->
                        val item = itemMap[mov.itemId]
                        val warehouse = warehouseMap[mov.warehouseId]
                        val linkedDoc = docMap[mov.documentId]
                        val incoming = MovementType.isIncoming(mov.movementType)
                        val accentColor = if (incoming) colors.green else colors.red
                        val containerBg = if (incoming) colors.greenContainer else colors.redContainer

                        Card(
                            modifier = Modifier
                                .fillMaxWidth()
                                .then(
                                    if (linkedDoc != null) {
                                        Modifier.clickable { activeDetailDoc = linkedDoc }
                                    } else {
                                        Modifier
                                    }
                                )
                                .testTag("dashboard_movement_${mov.id}"),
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
                                        .width(5.dp)
                                        .fillMaxHeight()
                                        .background(accentColor)
                                )
                                Row(
                                    modifier = Modifier
                                        .weight(1f)
                                        .padding(12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(38.dp)
                                            .clip(RoundedCornerShape(10.dp))
                                            .background(containerBg),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            text = if (incoming) "+" else "-",
                                            color = accentColor,
                                            style = MaterialTheme.typography.titleMedium,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = item?.name ?: "صنف #${mov.itemId}",
                                            style = MaterialTheme.typography.titleSmall,
                                            color = colors.onSurface,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = "${MovementType.label(mov.movementType)} • ${warehouse?.name ?: ""} • ${mov.documentNumber}",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = colors.muted,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = DateTimeUtils.formatDateTime(mov.movementDate, settings.dateFormat, settings.timeFormat) +
                                                if (linkedDoc != null) " • اضغط للتفاصيل والطباعة" else "",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = if (linkedDoc != null) colors.navyAccent else colors.muted,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    StatusBadge(
                                        text = "${DateTimeUtils.formatQty(mov.quantity)} ${item?.unit ?: ""}",
                                        containerColor = containerBg,
                                        contentColor = accentColor
                                    )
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
            isPdfBusy = pdfController.isBusy,
            onPreviewAndPrint = pdfController.openPreviewAndPrint,
            onSharePdf = pdfController.sharePdf,
            onDismiss = { activeDetailDoc = null }
        )
    }

    if (showLowStockDialog) {
        AlertDialog(
            onDismissRequest = { showLowStockDialog = false },
            containerColor = colors.surface,
            title = {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(32.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(colors.redContainer),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.WarningAmber,
                            contentDescription = null,
                            tint = colors.red,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    Text("تنبيهات حد إعادة الطلب", color = colors.navyText, fontWeight = FontWeight.Bold)
                }
            },
            text = {
                if (stats.lowStockAlerts.isEmpty()) {
                    Text("جميع الأصناف النشطة فوق حد إعادة الطلب.", color = colors.muted)
                } else {
                    LazyColumn(
                        modifier = Modifier.heightIn(max = 360.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(stats.lowStockAlerts, key = { it.item.id }) { alert ->
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = colors.amberContainer,
                                border = BorderStroke(1.dp, colors.amber.copy(alpha = 0.25f))
                            ) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(10.dp)
                                ) {
                                    Text(
                                        text = "${alert.item.code} - ${alert.item.name}",
                                        style = MaterialTheme.typography.titleSmall,
                                        color = colors.onSurface
                                    )
                                    Text(
                                        text = "الرصيد الحالي: ${DateTimeUtils.formatQty(alert.totalBalance)} ${alert.item.unit}  |  الحد الأدنى: ${DateTimeUtils.formatQty(alert.item.reorderLevel)}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = colors.amber
                                    )
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showLowStockDialog = false }) {
                    Text("إغلاق", color = colors.navyText, fontWeight = FontWeight.Bold)
                }
            }
        )
    }
}

@Composable
private fun DashboardMenuRow(
    rowItems: List<DashboardMenuItem>,
    columns: Int,
    onNavigate: (BravoRoute) -> Unit
) {
    val colors = BravoTheme.colors
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        rowItems.forEach { menu ->
            Card(
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 90.dp)
                    .clickable { onNavigate(menu.route) }
                    .testTag(menu.testTag),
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
                            .background(menu.accent.copy(alpha = 0.85f))
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(40.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(menu.accent.copy(alpha = 0.14f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = menu.icon,
                                contentDescription = menu.title,
                                tint = menu.accent,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = menu.title,
                                style = MaterialTheme.typography.titleSmall,
                                color = colors.navyText,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = menu.subtitle,
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.muted,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }
        repeat((columns - rowItems.size).coerceAtLeast(0)) {
            Spacer(modifier = Modifier.weight(1f))
        }
    }
}

@Composable
private fun HeroStatPill(
    label: String,
    value: String,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(12.dp),
        color = Color.White.copy(alpha = 0.14f),
        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.16f))
    ) {
        Column(
            modifier = Modifier.padding(vertical = 10.dp, horizontal = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = value,
                style = MaterialTheme.typography.titleLarge,
                color = Color.White,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = Color.White.copy(alpha = 0.85f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun VolumeChip(
    title: String,
    qty: String,
    bg: Color,
    fg: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(12.dp),
        color = bg,
        border = BorderStroke(0.6.dp, fg.copy(alpha = 0.25f))
    ) {
        Column(
            modifier = Modifier.padding(10.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = qty,
                style = MaterialTheme.typography.titleMedium,
                color = fg,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = title,
                style = MaterialTheme.typography.labelSmall,
                color = fg,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
