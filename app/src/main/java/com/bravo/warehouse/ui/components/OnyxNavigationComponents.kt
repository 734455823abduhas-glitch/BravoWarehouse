package com.bravo.warehouse.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.AssignmentReturn
import androidx.compose.material.icons.automirrored.filled.CallMade
import androidx.compose.material.icons.automirrored.filled.CallReceived
import androidx.compose.material.icons.automirrored.filled.CompareArrows
import androidx.compose.material.icons.automirrored.filled.PlaylistAddCheck
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.filled.Assessment
import androidx.compose.material.icons.filled.Backup
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Dashboard
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Factory
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.bravo.warehouse.ui.navigation.BravoRoute
import com.bravo.warehouse.ui.theme.BravoTheme

enum class OnyxTopTab(
    val label: String,
    val icon: ImageVector,
    val testTag: String
) {
    DASHBOARD("الرئيسية", Icons.Default.Dashboard, "nav_tab_dashboard"),
    DOCUMENTS("المستندات", Icons.Default.Description, "nav_tab_documents"),
    ITEMS("الأصناف", Icons.Default.Inventory2, "nav_tab_items"),
    REPORTS("التقارير", Icons.Default.Assessment, "nav_tab_reports"),
    MORE("الأقسام", Icons.Default.Apps, "nav_tab_more")
}

private data class OnyxModuleShortcut(
    val title: String,
    val icon: ImageVector,
    val accent: Color,
    val route: BravoRoute
)

@Composable
fun OnyxBottomNavigationBar(
    selectedTab: OnyxTopTab,
    onSelectTab: (OnyxTopTab) -> Unit,
    onOpenModulesSheet: () -> Unit
) {
    val colors = BravoTheme.colors
    Surface(
        color = colors.surface,
        shadowElevation = 6.dp,
        border = BorderStroke(1.dp, colors.border)
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(2.dp)
                    .background(colors.divider)
            )
            NavigationBar(
                containerColor = colors.surface,
                tonalElevation = 0.dp,
                windowInsets = WindowInsets.navigationBars
            ) {
                OnyxTopTab.entries.forEach { tab ->
                    val selected = selectedTab == tab
                    NavigationBarItem(
                        selected = selected,
                        onClick = {
                            if (tab == OnyxTopTab.MORE) {
                                onOpenModulesSheet()
                            } else {
                                onSelectTab(tab)
                            }
                        },
                        icon = {
                            Icon(
                                imageVector = tab.icon,
                                contentDescription = tab.label,
                                modifier = Modifier.size(22.dp)
                            )
                        },
                        label = {
                            Text(
                                text = tab.label,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        },
                        colors = NavigationBarItemDefaults.colors(
                            selectedIconColor = colors.red,
                            selectedTextColor = colors.navyText,
                            indicatorColor = colors.redContainer,
                            unselectedIconColor = colors.muted,
                            unselectedTextColor = colors.muted
                        ),
                        modifier = Modifier.testTag(tab.testTag)
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun OnyxModulesBottomSheet(
    onNavigate: (BravoRoute) -> Unit,
    onDismiss: () -> Unit
) {
    val colors = BravoTheme.colors
    val shortcuts = listOf(
        OnyxModuleShortcut("لوحة التحكم", Icons.Default.Dashboard, colors.navyAccent, BravoRoute.Dashboard),
        OnyxModuleShortcut("التوريد", Icons.AutoMirrored.Filled.CallReceived, colors.green, BravoRoute.Supply()),
        OnyxModuleShortcut("الصرف", Icons.AutoMirrored.Filled.CallMade, colors.red, BravoRoute.Dispatch()),
        OnyxModuleShortcut("التحويلات", Icons.AutoMirrored.Filled.CompareArrows, colors.navyAccent, BravoRoute.Transfer()),
        OnyxModuleShortcut("المرتجعات", Icons.AutoMirrored.Filled.AssignmentReturn, colors.amber, BravoRoute.Returns()),
        OnyxModuleShortcut("الجرد", Icons.AutoMirrored.Filled.PlaylistAddCheck, colors.navyLightAccent, BravoRoute.Stocktaking()),
        OnyxModuleShortcut("المستندات", Icons.Default.Description, colors.navyAccent, BravoRoute.Documents),
        OnyxModuleShortcut("الأصناف", Icons.Default.Inventory2, colors.green, BravoRoute.Items),
        OnyxModuleShortcut("المخازن", Icons.Default.Factory, colors.navyLightAccent, BravoRoute.Warehouses),
        OnyxModuleShortcut("التقارير", Icons.Default.Assessment, colors.red, BravoRoute.Reports),
        OnyxModuleShortcut("النسخ الاحتياطي", Icons.Default.Backup, colors.green, BravoRoute.Backup),
        OnyxModuleShortcut("سجل التدقيق", Icons.Default.History, colors.amber, BravoRoute.AuditLog),
        OnyxModuleShortcut("الإعدادات", Icons.Default.Settings, colors.navyAccent, BravoRoute.Settings)
    )

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = colors.surface,
        dragHandle = { BottomSheetDefaults.DragHandle(color = colors.border) }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .width(4.dp)
                            .height(20.dp)
                            .clip(RoundedCornerShape(2.dp))
                            .background(colors.red)
                    )
                    Text(
                        text = "أقسام نظام Bravo Warehouse",
                        style = MaterialTheme.typography.titleMedium,
                        color = colors.navyText,
                        fontWeight = FontWeight.Bold
                    )
                }
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier.minimumInteractiveComponentSize()
                ) {
                    Icon(Icons.Default.Close, contentDescription = "إغلاق", tint = colors.muted)
                }
            }

            LazyVerticalGrid(
                columns = GridCells.Fixed(3),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 420.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(shortcuts) { item ->
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 84.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .clickable {
                                onDismiss()
                                onNavigate(item.route)
                            },
                        shape = RoundedCornerShape(14.dp),
                        color = colors.background,
                        border = BorderStroke(1.dp, colors.border)
                    ) {
                        Column(
                            modifier = Modifier.padding(10.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(36.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(item.accent.copy(alpha = 0.14f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = item.icon,
                                    contentDescription = item.title,
                                    tint = item.accent,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                            Spacer(Modifier.height(6.dp))
                            Text(
                                text = item.title,
                                style = MaterialTheme.typography.labelMedium,
                                color = colors.onSurface,
                                fontWeight = FontWeight.SemiBold,
                                textAlign = TextAlign.Center,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }
    }
}
