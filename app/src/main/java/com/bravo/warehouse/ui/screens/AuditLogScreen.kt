package com.bravo.warehouse.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.bravo.warehouse.data.entity.AuditLogEntity
import com.bravo.warehouse.data.entity.FactorySettingsEntity
import com.bravo.warehouse.data.model.AuditAction
import com.bravo.warehouse.ui.components.BravoEmptyState
import com.bravo.warehouse.ui.components.BravoSearchField
import com.bravo.warehouse.ui.components.BravoTopBar
import com.bravo.warehouse.ui.components.OnyxSectionCard
import com.bravo.warehouse.ui.components.OnyxSectionHeader
import com.bravo.warehouse.ui.components.StatusBadge
import com.bravo.warehouse.ui.theme.BravoTheme
import com.bravo.warehouse.util.DateTimeUtils

@Composable
fun AuditLogScreen(
    auditLogs: List<AuditLogEntity>,
    settings: FactorySettingsEntity,
    onBack: () -> Unit
) {
    val colors = BravoTheme.colors
    var search by remember { mutableStateOf("") }

    val filtered = remember(auditLogs, search) {
        if (search.isBlank()) auditLogs
        else auditLogs.filter {
            it.details.contains(search, ignoreCase = true) ||
                it.performedBy.contains(search, ignoreCase = true) ||
                (it.documentNumber?.contains(search, ignoreCase = true) == true) ||
                AuditAction.label(it.action).contains(search, ignoreCase = true)
        }
    }

    Scaffold(
        containerColor = colors.background,
        contentWindowInsets = WindowInsets.safeDrawing,
        topBar = {
            BravoTopBar(
                title = "سجل تدقيق العمليات",
                subtitle = "${filtered.size} سجل",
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
                item {
                    OnyxSectionCard(
                        title = "البحث في سجل التدقيق",
                        icon = Icons.Default.Search,
                        accentColor = colors.navyAccent
                    ) {
                        BravoSearchField(
                            value = search,
                            onValueChange = { search = it },
                            label = "بحث في سجل التدقيق"
                        )
                    }
                }

                item {
                    OnyxSectionHeader(title = "السجلات المسجلة (${filtered.size})")
                }

                if (filtered.isEmpty()) {
                    item {
                        BravoEmptyState(
                            icon = Icons.Default.History,
                            title = "لا توجد سجلات مطابقة",
                            message = "سيتم توثيق جميع العمليات الحرجة والاعتمادات تلقائياً هنا."
                        )
                    }
                } else {
                    items(filtered, key = { it.id }) { log ->
                        val (badgeBg, badgeFg) = when {
                            log.action.contains("CANCEL", ignoreCase = true) ||
                                log.action.contains("DELETE", ignoreCase = true) ||
                                log.action.contains("DISABLE", ignoreCase = true) -> colors.redContainer to colors.red
                            log.action.contains("APPROVE", ignoreCase = true) ||
                                log.action.contains("BACKUP", ignoreCase = true) ||
                                log.action.contains("RESTORE", ignoreCase = true) -> colors.greenContainer to colors.green
                            else -> colors.surfaceVariant to colors.navyText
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
                                        .background(badgeFg)
                                )
                                Column(
                                    modifier = Modifier
                                        .weight(1f)
                                        .padding(12.dp),
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        StatusBadge(
                                            text = AuditAction.label(log.action),
                                            containerColor = badgeBg,
                                            contentColor = badgeFg
                                        )
                                        Text(
                                            text = DateTimeUtils.formatDateTime(log.timestamp, settings.dateFormat, settings.timeFormat),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = colors.muted
                                        )
                                    }
                                    Text(
                                        text = log.details,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = colors.navyText,
                                        fontWeight = FontWeight.Medium
                                    )
                                    Text(
                                        text = buildString {
                                            append("بواسطة: ${log.performedBy}")
                                            log.documentNumber?.let { append(" • مستند: $it") }
                                        },
                                        style = MaterialTheme.typography.labelSmall,
                                        color = colors.muted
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
