package com.bravo.warehouse.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Backup
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Factory
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.bravo.warehouse.data.entity.FactorySettingsEntity
import com.bravo.warehouse.data.entity.UserEntity
import com.bravo.warehouse.data.entity.WarehouseEntity
import com.bravo.warehouse.data.model.UserRole
import com.bravo.warehouse.ui.components.BravoDropdownSelector
import com.bravo.warehouse.ui.components.BravoTopBar
import com.bravo.warehouse.ui.components.FactoryLogoImage
import com.bravo.warehouse.ui.components.FeedbackBanner
import com.bravo.warehouse.ui.components.OnyxSectionCard
import com.bravo.warehouse.ui.components.StatusBadge
import com.bravo.warehouse.ui.components.bravoTextFieldColors
import com.bravo.warehouse.ui.theme.BravoTheme
import com.bravo.warehouse.ui.viewmodel.BravoWarehouseViewModel
import kotlinx.coroutines.launch

@Composable
fun SettingsScreen(
    viewModel: BravoWarehouseViewModel,
    settings: FactorySettingsEntity,
    users: List<UserEntity>,
    activeUser: UserEntity,
    warehouses: List<WarehouseEntity>,
    onNavigateWarehouses: () -> Unit,
    onNavigateBackup: () -> Unit,
    onNavigateAuditLog: () -> Unit,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val colors = BravoTheme.colors
    val isDarkMode by viewModel.isDarkMode.collectAsStateWithLifecycle()

    var factoryName by remember(settings.factoryName) { mutableStateOf(settings.factoryName) }
    var dateFormat by remember(settings.dateFormat) { mutableStateOf(settings.dateFormat) }
    var timeFormat by remember(settings.timeFormat) { mutableStateOf(settings.timeFormat) }
    var currencySymbol by remember(settings.currencySymbol) { mutableStateOf(settings.currencySymbol) }
    var stagnantDays by remember(settings.stagnantDaysThreshold) { mutableStateOf(settings.stagnantDaysThreshold.toString()) }

    var switchCandidate by remember { mutableStateOf<UserEntity?>(null) }
    var showUserForm by remember { mutableStateOf(false) }
    var editingUser by remember { mutableStateOf<UserEntity?>(null) }

    var feedback by remember { mutableStateOf("") }
    var feedbackError by remember { mutableStateOf(false) }

    val logoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                try {
                    viewModel.saveCustomLogo(context, uri)
                    feedback = "تم تحديث شعار المصنع بنجاح"
                    feedbackError = false
                } catch (e: Exception) {
                    feedback = e.message ?: "تعذر حفظ الشعار"
                    feedbackError = true
                }
            }
        }
    }

    val defaultWarehouse = warehouses.firstOrNull { it.isDefault }

    Scaffold(
        containerColor = colors.background,
        contentWindowInsets = WindowInsets.safeDrawing,
        topBar = {
            BravoTopBar(
                title = "إعدادات المصنع والنظام",
                subtitle = "المستخدم الحالي: ${activeUser.fullName}",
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
                        title = "مظهر التطبيق",
                        subtitle = "اختر بين الوضع الفاتح والوضع الداكن",
                        icon = Icons.Default.DarkMode,
                        accentColor = colors.navyAccent
                    ) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = colors.background,
                            border = BorderStroke(1.dp, colors.border),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .clickable { viewModel.setDarkMode(!isDarkMode) }
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 14.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.DarkMode,
                                    contentDescription = null,
                                    tint = colors.navyAccent
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "الوضع الداكن",
                                        style = MaterialTheme.typography.titleSmall,
                                        color = colors.navyText,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        text = if (isDarkMode) {
                                            "مفعّل — مظهر داكن مريح للعين"
                                        } else {
                                            "معطّل — الوضع الفاتح الافتراضي"
                                        },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = colors.muted
                                    )
                                }
                                Switch(
                                    checked = isDarkMode,
                                    onCheckedChange = { viewModel.setDarkMode(it) },
                                    colors = SwitchDefaults.colors(
                                        checkedThumbColor = Color.White,
                                        checkedTrackColor = colors.primaryButton,
                                        uncheckedThumbColor = colors.muted,
                                        uncheckedTrackColor = colors.surfaceVariant,
                                        uncheckedBorderColor = colors.border
                                    ),
                                    modifier = Modifier.testTag("settings_dark_mode_switch")
                                )
                            }
                        }
                    }
                }

                item {
                    OnyxSectionCard(
                        title = "هوية المصنع والتقارير",
                        subtitle = "الاسم والشعار وصيغ التاريخ والعملة",
                        icon = Icons.Default.Factory,
                        accentColor = colors.navyAccent
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            FactoryLogoImage(logoPath = settings.logoPath, size = 64.dp)
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                OutlinedButton(
                                    enabled = activeUser.canManageBackupAndSettings,
                                    onClick = {
                                        logoPicker.launch(
                                            PickVisualMediaRequest(
                                                ActivityResultContracts.PickVisualMedia.ImageOnly
                                            )
                                        )
                                    },
                                    modifier = Modifier.fillMaxWidth().heightIn(min = 44.dp),
                                    shape = RoundedCornerShape(10.dp),
                                    border = BorderStroke(1.dp, colors.border),
                                    colors = ButtonDefaults.outlinedButtonColors(
                                        contentColor = colors.navyText
                                    )
                                ) {
                                    Icon(Icons.Default.Image, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("اختيار شعار مخصص")
                                }
                                if (settings.logoPath.isNotBlank() && activeUser.canManageBackupAndSettings) {
                                    TextButton(
                                        onClick = {
                                            scope.launch {
                                                try {
                                                    viewModel.clearCustomLogo(context)
                                                    feedback = "تمت استعادة الشعار الافتراضي للمصنع"
                                                    feedbackError = false
                                                } catch (e: Exception) {
                                                    feedback = e.message ?: "تعذر حذف الشعار"
                                                    feedbackError = true
                                                }
                                            }
                                        }
                                    ) {
                                        Text("استعادة الشعار الافتراضي", color = colors.red)
                                    }
                                }
                            }
                        }

                        OutlinedTextField(
                            value = factoryName,
                            onValueChange = { factoryName = it },
                            enabled = activeUser.canManageBackupAndSettings,
                            label = { Text("اسم المصنع *") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(12.dp),
                            colors = bravoTextFieldColors()
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Box(modifier = Modifier.weight(1f)) {
                                BravoDropdownSelector(
                                    label = "صيغة التاريخ",
                                    selectedText = dateFormat,
                                    options = listOf("dd/MM/yyyy", "yyyy-MM-dd", "dd-MM-yyyy"),
                                    optionLabel = { it },
                                    enabled = activeUser.canManageBackupAndSettings,
                                    onSelect = { dateFormat = it }
                                )
                            }
                            Box(modifier = Modifier.weight(1f)) {
                                BravoDropdownSelector(
                                    label = "نظام الوقت",
                                    selectedText = if (timeFormat == "12") "12 ساعة" else "24 ساعة",
                                    options = listOf("24", "12"),
                                    optionLabel = { if (it == "12") "12 ساعة" else "24 ساعة" },
                                    enabled = activeUser.canManageBackupAndSettings,
                                    onSelect = { timeFormat = it }
                                )
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedTextField(
                                value = currencySymbol,
                                onValueChange = { currencySymbol = it },
                                enabled = activeUser.canManageBackupAndSettings,
                                label = { Text("رمز العملة") },
                                singleLine = true,
                                modifier = Modifier.weight(1f),
                                shape = RoundedCornerShape(12.dp),
                                colors = bravoTextFieldColors()
                            )
                            OutlinedTextField(
                                value = stagnantDays,
                                onValueChange = { if (it.all(Char::isDigit)) stagnantDays = it },
                                enabled = activeUser.canManageBackupAndSettings,
                                label = { Text("أيام الركود") },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                modifier = Modifier.weight(1f),
                                shape = RoundedCornerShape(12.dp),
                                colors = bravoTextFieldColors()
                            )
                        }

                        if (activeUser.canManageBackupAndSettings) {
                            Button(
                                onClick = {
                                    scope.launch {
                                        try {
                                            viewModel.updateSettings(
                                                factoryName = factoryName,
                                                dateFormat = dateFormat,
                                                timeFormat = timeFormat,
                                                currencySymbol = currencySymbol,
                                                stagnantDaysThreshold = stagnantDays.toIntOrNull() ?: 30
                                            )
                                            feedback = "تم حفظ إعدادات المصنع بنجاح"
                                            feedbackError = false
                                        } catch (e: Exception) {
                                            feedback = e.message ?: "تعذر حفظ الإعدادات"
                                            feedbackError = true
                                        }
                                    }
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp)
                                    .testTag("settings_save_btn"),
                                shape = RoundedCornerShape(12.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = colors.primaryButton,
                                    contentColor = Color.White
                                )
                            ) {
                                Icon(Icons.Default.Save, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("حفظ إعدادات المصنع", fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }

                item {
                    OnyxSectionCard(
                        title = "الإدارة السريعة",
                        subtitle = "المخزن الافتراضي الحالي: ${defaultWarehouse?.name ?: "غير محدد بعد"}",
                        icon = Icons.Default.Settings,
                        accentColor = colors.navyLightAccent
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedButton(
                                onClick = onNavigateWarehouses,
                                modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                                shape = RoundedCornerShape(10.dp),
                                border = BorderStroke(1.dp, colors.border),
                                colors = ButtonDefaults.outlinedButtonColors(contentColor = colors.navyText)
                            ) {
                                Icon(Icons.Default.Factory, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("المخازن والافتراضي")
                            }
                            OutlinedButton(
                                onClick = onNavigateBackup,
                                modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                                shape = RoundedCornerShape(10.dp),
                                border = BorderStroke(1.dp, colors.border),
                                colors = ButtonDefaults.outlinedButtonColors(contentColor = colors.navyText)
                            ) {
                                Icon(Icons.Default.Backup, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("النسخ الاحتياطي")
                            }
                        }
                        OutlinedButton(
                            onClick = onNavigateAuditLog,
                            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(1.dp, colors.border),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = colors.navyText)
                        ) {
                            Icon(Icons.Default.History, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("عرض سجل تدقيق العمليات")
                        }
                    }
                }

                item {
                    OnyxSectionCard(
                        title = "المستخدمون والصلاحيات",
                        subtitle = "${users.size} مستخدم مسجل",
                        icon = Icons.Default.Person,
                        accentColor = colors.red,
                        trailing = if (activeUser.role == UserRole.ADMIN) {
                            {
                                FilledTonalButton(
                                    onClick = {
                                        editingUser = null
                                        showUserForm = true
                                    },
                                    colors = ButtonDefaults.filledTonalButtonColors(
                                        containerColor = colors.surfaceVariant,
                                        contentColor = colors.navyText
                                    )
                                ) {
                                    Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("مستخدم جديد")
                                }
                            }
                        } else null
                    ) {
                        users.forEach { u ->
                            val isCurrent = u.id == activeUser.id
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = if (isCurrent) colors.greenContainer.copy(alpha = 0.7f) else colors.background,
                                border = BorderStroke(1.dp, if (isCurrent) colors.green else colors.border)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth().padding(10.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(Icons.Default.Person, contentDescription = null, tint = colors.navyAccent)
                                    Spacer(Modifier.width(8.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = "${u.fullName} (@${u.username})",
                                            style = MaterialTheme.typography.titleSmall,
                                            color = colors.navyText,
                                            fontWeight = FontWeight.Bold
                                        )
                                        Text(
                                            text = UserRole.label(u.role) + if (!u.isActive) " • معطل" else "",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = if (u.isActive) colors.muted else colors.red
                                        )
                                    }

                                    if (isCurrent) {
                                        StatusBadge("النشط", colors.greenContainer, colors.green)
                                    } else if (u.isActive) {
                                        TextButton(
                                            onClick = {
                                                if (u.pinCode.isBlank()) {
                                                    feedback = "هذا الحساب لا يحتوي على رمز PIN. يجب تعيين رمز له أولاً."
                                                    feedbackError = true
                                                } else {
                                                    switchCandidate = u
                                                }
                                            }
                                        ) {
                                            Text("تفعيل", color = colors.navyText, fontWeight = FontWeight.SemiBold)
                                        }
                                    }

                                    if (activeUser.role == UserRole.ADMIN) {
                                        IconButton(
                                            onClick = {
                                                editingUser = u
                                                showUserForm = true
                                            },
                                            modifier = Modifier.minimumInteractiveComponentSize()
                                        ) {
                                            Icon(
                                                Icons.Default.Edit,
                                                contentDescription = "تعديل المستخدم",
                                                tint = colors.navyAccent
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

    switchCandidate?.let { candidate ->
        var pinInput by remember(candidate.id) { mutableStateOf("") }
        var pinErr by remember(candidate.id) { mutableStateOf("") }

        AlertDialog(
            onDismissRequest = { switchCandidate = null },
            containerColor = colors.surface,
            title = {
                Text(
                    "تفعيل حساب ${candidate.fullName}",
                    color = colors.navyText,
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = pinInput,
                        onValueChange = { pinInput = it; pinErr = "" },
                        label = { Text("أدخل رمز PIN") },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp),
                        colors = bravoTextFieldColors()
                    )
                    if (pinErr.isNotBlank()) {
                        Text(pinErr, color = colors.red, style = MaterialTheme.typography.bodySmall)
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        scope.launch {
                            try {
                                viewModel.switchActiveUser(
                                    context,
                                    candidate.id,
                                    pinInput
                                )
                                switchCandidate = null
                                feedback = "تم التبديل إلى حساب ${candidate.fullName}"
                                feedbackError = false
                            } catch (e: Exception) {
                                pinErr = e.message ?: "رمز الدخول غير صحيح"
                            }
                        }
                    },
                    shape = RoundedCornerShape(10.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = colors.primaryButton,
                        contentColor = Color.White
                    )
                ) {
                    Text("دخول")
                }
            },
            dismissButton = {
                TextButton(onClick = { switchCandidate = null }) {
                    Text("إلغاء", color = colors.navyText)
                }
            }
        )
    }

    if (showUserForm) {
        UserFormDialog(
            initial = editingUser,
            onDismiss = { showUserForm = false },
            onSave = { username, fullName, role, pin, master, approve, cancel, export, backup, active, onErr ->
                scope.launch {
                    try {
                        viewModel.saveUser(
                            id = editingUser?.id ?: 0L,
                            username = username,
                            fullName = fullName,
                            role = role,
                            pinCode = pin,
                            canManageMasterData = master,
                            canApproveDocuments = approve,
                            canCancelDocuments = cancel,
                            canExportReports = export,
                            canManageBackupAndSettings = backup,
                            isActive = active
                        )
                        showUserForm = false
                        feedback = "تم حفظ بيانات المستخدم بنجاح"
                        feedbackError = false
                    } catch (e: Exception) {
                        onErr(e.message ?: "تعذر حفظ المستخدم")
                    }
                }
            }
        )
    }
}

@Composable
private fun UserFormDialog(
    initial: UserEntity?,
    onDismiss: () -> Unit,
    onSave: (
        username: String,
        fullName: String,
        role: String,
        pinCode: String,
        canMaster: Boolean,
        canApprove: Boolean,
        canCancel: Boolean,
        canExport: Boolean,
        canBackup: Boolean,
        isActive: Boolean,
        onError: (String) -> Unit
    ) -> Unit
) {
    val colors = BravoTheme.colors
    var username by remember(initial) { mutableStateOf(initial?.username ?: "") }
    var fullName by remember(initial) { mutableStateOf(initial?.fullName ?: "") }
    var role by remember(initial) { mutableStateOf(initial?.role ?: UserRole.OPERATOR) }

    // لا نعرض قيمة PIN المخزنة. الفراغ يعني الاحتفاظ بالرمز الحالي.
    var pinCode by remember(initial) { mutableStateOf("") }

    var canMaster by remember(initial) { mutableStateOf(initial?.canManageMasterData ?: true) }
    var canApprove by remember(initial) { mutableStateOf(initial?.canApproveDocuments ?: true) }
    var canCancel by remember(initial) { mutableStateOf(initial?.canCancelDocuments ?: false) }
    var canExport by remember(initial) { mutableStateOf(initial?.canExportReports ?: true) }
    var canBackup by remember(initial) { mutableStateOf(initial?.canManageBackupAndSettings ?: false) }
    var isActive by remember(initial) { mutableStateOf(initial?.isActive ?: true) }
    var errText by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = colors.surface,
        title = {
            Text(
                if (initial == null) "إضافة مستخدم" else "تعديل صلاحيات المستخدم",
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
                    value = username,
                    onValueChange = { username = it; errText = "" },
                    label = { Text("اسم المستخدم *") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                    colors = bravoTextFieldColors()
                )

                OutlinedTextField(
                    value = fullName,
                    onValueChange = { fullName = it; errText = "" },
                    label = { Text("الاسم الكامل *") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                    colors = bravoTextFieldColors()
                )

                BravoDropdownSelector(
                    label = "الدور الوظيفي",
                    selectedText = UserRole.label(role),
                    options = UserRole.ALL,
                    optionLabel = { UserRole.label(it) },
                    onSelect = { selected ->
                        role = selected
                        when (selected) {
                            UserRole.ADMIN -> {
                                canMaster = true
                                canApprove = true
                                canCancel = true
                                canExport = true
                                canBackup = true
                            }
                            UserRole.MANAGER -> {
                                canMaster = true
                                canApprove = true
                                canCancel = true
                                canExport = true
                                canBackup = false
                            }
                            UserRole.OPERATOR -> {
                                canMaster = true
                                canApprove = true
                                canCancel = false
                                canExport = true
                                canBackup = false
                            }
                            UserRole.VIEWER -> {
                                canMaster = false
                                canApprove = false
                                canCancel = false
                                canExport = true
                                canBackup = false
                            }
                        }
                    }
                )

                OutlinedTextField(
                    value = pinCode,
                    onValueChange = {
                        if (it.all(Char::isDigit) && it.length <= 12) {
                            pinCode = it
                            errText = ""
                        }
                    },
                    label = { Text("رمز PIN") },
                    placeholder = {
                        Text(
                            if (initial == null) "أدخل 4 إلى 12 رقماً" 
                            else "اتركه فارغاً للإبقاء على الرمز الحالي"
                        )
                    },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                    colors = bravoTextFieldColors()
                )

                PermissionRow("إدارة الأصناف والمخازن", canMaster) { canMaster = it }
                PermissionRow("اعتماد المستندات", canApprove) { canApprove = it }
                PermissionRow("إلغاء وعكس المستندات", canCancel) { canCancel = it }
                PermissionRow("تصدير وطباعة التقارير", canExport) { canExport = it }
                PermissionRow("الإعدادات والنسخ الاحتياطي", canBackup) { canBackup = it }

                if (initial?.id != 1L) {
                    PermissionRow("الحساب نشط", isActive) { isActive = it }
                }

                if (errText.isNotBlank()) {
                    Text(errText, color = colors.red, style = MaterialTheme.typography.bodySmall)
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onSave(
                        username,
                        fullName,
                        role,
                        pinCode,
                        canMaster,
                        canApprove,
                        canCancel,
                        canExport,
                        canBackup,
                        isActive
                    ) {
                        errText = it
                    }
                },
                shape = RoundedCornerShape(10.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = colors.primaryButton,
                    contentColor = Color.White
                )
            ) {
                Text("حفظ")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("إلغاء", color = colors.navyText)
            }
        }
    )
}

@Composable
private fun PermissionRow(
    label: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    val colors = BravoTheme.colors

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            label,
            style = MaterialTheme.typography.bodySmall,
            color = colors.onSurface,
            modifier = Modifier.weight(1f)
        )
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = Color.White,
                checkedTrackColor = colors.primaryButton,
                uncheckedThumbColor = colors.muted,
                uncheckedTrackColor = colors.surfaceVariant,
                uncheckedBorderColor = colors.border
            )
        )
    }
}
