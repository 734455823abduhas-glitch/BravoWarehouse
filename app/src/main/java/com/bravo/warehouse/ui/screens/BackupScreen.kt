package com.bravo.warehouse.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.bravo.warehouse.data.entity.UserEntity
import com.bravo.warehouse.ui.components.BravoTopBar
import com.bravo.warehouse.ui.components.FeedbackBanner
import com.bravo.warehouse.ui.components.OnyxKpiSummaryRow
import com.bravo.warehouse.ui.components.OnyxSectionCard
import com.bravo.warehouse.ui.theme.BravoTheme
import com.bravo.warehouse.ui.viewmodel.BravoWarehouseViewModel
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun BackupScreen(
    viewModel: BravoWarehouseViewModel,
    activeUser: UserEntity,
    itemsCount: Int,
    warehousesCount: Int,
    documentsCount: Int,
    onRestoreComplete: () -> Unit,
    onBack: () -> Unit
) {
    val colors = BravoTheme.colors
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var isBusy by remember { mutableStateOf(false) }
    var pendingRestoreUri by remember { mutableStateOf<Uri?>(null) }
    var feedback by remember { mutableStateOf("") }
    var feedbackError by remember { mutableStateOf(false) }

    val exportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/zip")
    ) { uri ->
        if (uri != null) {
            scope.launch {
                isBusy = true
                try {
                    viewModel.exportBackup(context, uri)
                    feedback = "تم إنشاء وحفظ النسخة الاحتياطية بنجاح مع التحقق SHA-256"
                    feedbackError = false
                } catch (e: Exception) {
                    feedback = e.message ?: "تعذر إنشاء النسخة الاحتياطية"
                    feedbackError = true
                } finally {
                    isBusy = false
                }
            }
        }
    }

    val importLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            pendingRestoreUri = uri
        }
    }

    Scaffold(
        containerColor = colors.background,
        contentWindowInsets = WindowInsets.safeDrawing,
        topBar = {
            BravoTopBar(
                title = "النسخ الاحتياطي والاستعادة",
                subtitle = "حماية البيانات والسلامة المرجعية",
                onBack = onBack
            )
        }
    ) { padding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 880.dp)
                    .align(Alignment.TopCenter)
                    .verticalScroll(rememberScrollState())
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                if (feedback.isNotBlank()) {
                    FeedbackBanner(feedback, feedbackError) { feedback = "" }
                }

                if (isBusy) {
                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth(), color = colors.navyAccent)
                }

                OnyxKpiSummaryRow(
                    items = listOf(
                        Triple("الأصناف", itemsCount.toString(), colors.navyAccent),
                        Triple("المخازن", warehousesCount.toString(), colors.green),
                        Triple("المستندات", documentsCount.toString(), colors.red)
                    )
                )

                OnyxSectionCard(
                    title = "ضمانات سلامة النسخ الاحتياطي",
                    subtitle = "تحقق رقمي متكامل وحفظ ذري لملفات قاعدة البيانات",
                    icon = Icons.Default.VerifiedUser,
                    accentColor = colors.green
                ) {
                    Text(
                        text = "• دمج ملف WAL وإغلاق القاعدة بأمان قبل النسخ\n• توثيق البصمة الرقمية SHA-256 لكل نسخة\n• تضمين شعار المصنع المخصص والإعدادات والمستخدمين\n• فحص PRAGMA integrity_check والتراجع الآمن عند أي خطأ",
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.muted
                    )
                }

                OnyxSectionCard(
                    title = "إجراءات النسخ والاستعادة",
                    subtitle = "تصدير أرشيف ZIP أو استرجاع نسخة سابقة",
                    icon = Icons.Default.CloudDownload,
                    accentColor = colors.navyAccent
                ) {
                    Button(
                        enabled = !isBusy && activeUser.canManageBackupAndSettings,
                        onClick = {
                            val stamp = SimpleDateFormat("yyyyMMdd_HHmm", Locale.US).format(Date())
                            exportLauncher.launch("BravoWarehouse_Backup_$stamp.zip")
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 52.dp)
                            .testTag("backup_export_btn"),
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = colors.primaryButton, contentColor = Color.White)
                    ) {
                        Icon(Icons.Default.CloudDownload, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text("إنشاء وتصدير نسخة احتياطية (ZIP)", fontWeight = FontWeight.Bold)
                    }

                    OutlinedButton(
                        enabled = !isBusy && activeUser.canManageBackupAndSettings,
                        onClick = {
                            importLauncher.launch(arrayOf("application/zip", "application/octet-stream", "*/*"))
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 52.dp)
                            .testTag("backup_import_btn"),
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(1.dp, colors.red.copy(alpha = 0.55f)),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = colors.red)
                    ) {
                        Icon(Icons.Default.Restore, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text("استعادة نسخة احتياطية من ملف", fontWeight = FontWeight.Bold)
                    }

                    if (!activeUser.canManageBackupAndSettings) {
                        Text(
                            text = "ليس لديك صلاحية إدارة النسخ الاحتياطي في الحساب النشط.",
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.red
                        )
                    }
                }
            }
        }
    }

    pendingRestoreUri?.let { uri ->
        AlertDialog(
            onDismissRequest = { pendingRestoreUri = null },
            containerColor = colors.surface,
            title = { Text("تأكيد استعادة النسخة الاحتياطية", color = colors.red, fontWeight = FontWeight.Bold) },
            text = {
                Text(
                    "سيتم التحقق من سلامة الملف واستبدال البيانات الحالية بمحتويات النسخة الاحتياطية وإعادة تشغيل الواجهة.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.muted
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        pendingRestoreUri = null
                        scope.launch {
                            isBusy = true
                            try {
                                viewModel.importBackup(context, uri)
                                onRestoreComplete()
                            } catch (e: Exception) {
                                feedback = e.message ?: "فشلت استعادة النسخة الاحتياطية"
                                feedbackError = true
                            } finally {
                                isBusy = false
                            }
                        }
                    },
                    shape = RoundedCornerShape(10.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = colors.redButton, contentColor = Color.White)
                ) { Text("استعادة الآن") }
            },
            dismissButton = {
                TextButton(onClick = { pendingRestoreUri = null }) { Text("إلغاء", color = colors.navyText) }
            }
        )
    }
}
