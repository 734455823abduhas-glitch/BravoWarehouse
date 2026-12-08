package com.bravo.warehouse

import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricManager.Authenticators.BIOMETRIC_STRONG
import androidx.biometric.BiometricPrompt
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Fingerprint
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import com.bravo.warehouse.data.model.DocumentType
import com.bravo.warehouse.data.security.PinAttemptLimiter
import com.bravo.warehouse.ui.components.BiometricLoginSettingsDialog
import com.bravo.warehouse.ui.components.OnyxBottomNavigationBar
import com.bravo.warehouse.ui.components.OnyxModulesBottomSheet
import com.bravo.warehouse.ui.components.OnyxTopTab
import com.bravo.warehouse.ui.navigation.BravoRoute
import com.bravo.warehouse.ui.screens.AuditLogScreen
import com.bravo.warehouse.ui.screens.BackupScreen
import com.bravo.warehouse.ui.screens.DashboardScreen
import com.bravo.warehouse.ui.screens.DispatchScreen
import com.bravo.warehouse.ui.screens.DocumentsScreen
import com.bravo.warehouse.ui.screens.ItemsScreen
import com.bravo.warehouse.ui.screens.ReportsScreen
import com.bravo.warehouse.ui.screens.ReturnsScreen
import com.bravo.warehouse.ui.screens.SettingsScreen
import com.bravo.warehouse.ui.screens.StocktakingScreen
import com.bravo.warehouse.ui.screens.SupplyScreen
import com.bravo.warehouse.ui.screens.TransferScreen
import com.bravo.warehouse.ui.screens.WarehousesScreen
import com.bravo.warehouse.ui.theme.BravoWarehouseTheme
import com.bravo.warehouse.ui.viewmodel.BravoWarehouseViewModel
import com.bravo.warehouse.util.FingerprintLoginPreferences
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

class MainActivity : FragmentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        val app = application as BravoWarehouseApplication

        setContent {
            val viewModel: BravoWarehouseViewModel = viewModel(
                key = "BravoWarehouseViewModel-${System.identityHashCode(app.container)}",
                factory = BravoWarehouseViewModel.Factory(app.container)
            )

            val items by viewModel.items.collectAsStateWithLifecycle()
            val activeItems by viewModel.activeItems.collectAsStateWithLifecycle()
            val warehouses by viewModel.warehouses.collectAsStateWithLifecycle()
            val activeWarehouses by viewModel.activeWarehouses.collectAsStateWithLifecycle()
            val documents by viewModel.documents.collectAsStateWithLifecycle()
            val movements by viewModel.movements.collectAsStateWithLifecycle()
            val balances by viewModel.balances.collectAsStateWithLifecycle()
            val users by viewModel.users.collectAsStateWithLifecycle()
            val settings by viewModel.settings.collectAsStateWithLifecycle()
            val activeUser by viewModel.activeUser.collectAsStateWithLifecycle()
            val dashboardStats by viewModel.dashboardStats.collectAsStateWithLifecycle()
            val auditLogs by viewModel.auditLogs.collectAsStateWithLifecycle()

            var unlocked by rememberSaveable {
                mutableStateOf(false)
            }

            var biometricRequested by rememberSaveable {
                mutableStateOf(false)
            }

            var biometricEnabled by remember {
                mutableStateOf(
                    FingerprintLoginPreferences.isEnabled(this@MainActivity)
                )
            }

            val biometricAvailable = remember {
                BiometricManager.from(this@MainActivity)
                    .canAuthenticate(BIOMETRIC_STRONG) ==
                    BiometricManager.BIOMETRIC_SUCCESS
            }

            DisposableEffect(this@MainActivity) {
                val observer =
                    androidx.lifecycle.LifecycleEventObserver { _, event ->
                        if (
                            event ==
                            androidx.lifecycle.Lifecycle.Event.ON_RESUME
                        ) {
                            biometricEnabled =
                                FingerprintLoginPreferences.isEnabled(
                                    this@MainActivity
                                )
                        }
                    }

                lifecycle.addObserver(observer)

                onDispose {
                    lifecycle.removeObserver(observer)
                }
            }

            LaunchedEffect(
                unlocked,
                activeUser.id,
                biometricEnabled,
                biometricAvailable
            ) {
                if (
                    !unlocked &&
                    !biometricRequested &&
                    activeUser.id > 0L &&
                    activeUser.pinCode.isNotBlank() &&
                    biometricEnabled &&
                    biometricAvailable
                ) {
                    biometricRequested = true

                    showBiometricPrompt {
                        PinAttemptLimiter.reset(
                            this@MainActivity,
                            activeUser.id
                        )
                        unlocked = true
                    }
                }
            }

            var showExitDialog by rememberSaveable {
                mutableStateOf(false)
            }

            CompositionLocalProvider(
                LocalLayoutDirection provides LayoutDirection.Rtl
            ) {
                BravoWarehouseTheme {

                    when {
                        activeUser.id <= 0L -> {
                            LoadingLoginScreen()
                        }

                        activeUser.pinCode.isBlank() && !unlocked -> {
                            InitialPinSetupScreen(
                                onSave = { pin ->
                                    viewModel.initializeActiveUserPin(pin)
                                    unlocked = true
                                }
                            )
                        }

                        !unlocked -> {
                            PinLockScreen(
                                userId = activeUser.id,
                                biometricAvailable =
                                    biometricEnabled && biometricAvailable,
                                onBiometric = {
                                    showBiometricPrompt {
                                        PinAttemptLimiter.reset(
                                            this@MainActivity,
                                            activeUser.id
                                        )
                                        unlocked = true
                                    }
                                },
                                onVerify = { enteredPin ->
                                    viewModel.switchActiveUser(
                                        this@MainActivity,
                                        activeUser.id,
                                        enteredPin
                                    )
                                },
                                onUnlocked = {
                                    unlocked = true
                                }
                            )
                        }

                        else -> {
                            val navController = rememberNavController()

                            val backStackEntry by
                                navController.currentBackStackEntryAsState()

                            val destination = backStackEntry?.destination

                            var showModulesSheet by remember {
                                mutableStateOf(false)
                            }

                            var showBiometricSettings by remember {
                                mutableStateOf(false)
                            }

                            val currentHubTab = when {
                                destination == null ||
                                    destination.hasRoute<BravoRoute.Dashboard>() ->
                                    OnyxTopTab.DASHBOARD

                                destination.hasRoute<BravoRoute.Documents>() ->
                                    OnyxTopTab.DOCUMENTS

                                destination.hasRoute<BravoRoute.Items>() ->
                                    OnyxTopTab.ITEMS

                                destination.hasRoute<BravoRoute.Reports>() ->
                                    OnyxTopTab.REPORTS

                                destination.hasRoute<BravoRoute.Settings>() ->
                                    OnyxTopTab.MORE

                                else -> null
                            }

                            fun navigateToHub(route: BravoRoute) {
                                navController.navigate(route) {
                                    popUpTo<BravoRoute.Dashboard> {
                                        saveState = true
                                    }
                                    launchSingleTop = true
                                    restoreState = true
                                }
                            }

                            BackHandlerCompat(unlocked) {
                                if (
                                    destination?.hasRoute<BravoRoute.Dashboard>() == true ||
                                    !navController.popBackStack()
                                ) {
                                    showExitDialog = true
                                }
                            }

                            Column(
                                modifier = Modifier.fillMaxSize()
                            ) {
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .then(
                                            if (currentHubTab != null)
                                                Modifier.consumeWindowInsets(
                                                    WindowInsets.navigationBars
                                                )
                                            else Modifier
                                        )
                                ) {
                                    NavHost(
                                        navController = navController,
                                        startDestination = BravoRoute.Dashboard
                                    ) {
                                        composable<BravoRoute.Dashboard> {
                                            DashboardScreen(
                                                stats = dashboardStats,
                                                settings = settings,
                                                activeUser = activeUser,
                                                items = items,
                                                warehouses = warehouses,
                                                documents = documents,
                                                movements = movements,
                                                onNavigate = { route ->
                                                    navController.navigate(route)
                                                }
                                            )
                                        }

                                        composable<BravoRoute.Items> {
                                            ItemsScreen(
                                                viewModel,
                                                items,
                                                balances,
                                                settings,
                                                activeUser
                                            ) {
                                                navController.popBackStack()
                                            }
                                        }

                                        composable<BravoRoute.Warehouses> {
                                            WarehousesScreen(
                                                viewModel,
                                                warehouses,
                                                balances,
                                                activeUser
                                            ) {
                                                navController.popBackStack()
                                            }
                                        }

                                        composable<BravoRoute.Supply> { entry ->
                                            val route =
                                                entry.toRoute<BravoRoute.Supply>()

                                            SupplyScreen(
                                                route.draftId,
                                                viewModel,
                                                activeItems,
                                                activeWarehouses,
                                                settings,
                                                activeUser
                                            ) {
                                                navController.popBackStack()
                                            }
                                        }

                                        composable<BravoRoute.Dispatch> { entry ->
                                            val route =
                                                entry.toRoute<BravoRoute.Dispatch>()

                                            DispatchScreen(
                                                route.draftId,
                                                viewModel,
                                                activeItems,
                                                activeWarehouses,
                                                settings,
                                                activeUser
                                            ) {
                                                navController.popBackStack()
                                            }
                                        }

                                        composable<BravoRoute.Transfer> { entry ->
                                            val route =
                                                entry.toRoute<BravoRoute.Transfer>()

                                            TransferScreen(
                                                route.draftId,
                                                viewModel,
                                                activeItems,
                                                activeWarehouses,
                                                settings,
                                                activeUser
                                            ) {
                                                navController.popBackStack()
                                            }
                                        }

                                        composable<BravoRoute.Returns> { entry ->
                                            val route =
                                                entry.toRoute<BravoRoute.Returns>()

                                            ReturnsScreen(
                                                route.draftId,
                                                viewModel,
                                                activeItems,
                                                warehouses,
                                                settings,
                                                activeUser
                                            ) {
                                                navController.popBackStack()
                                            }
                                        }

                                        composable<BravoRoute.Stocktaking> { entry ->
                                            val route =
                                                entry.toRoute<BravoRoute.Stocktaking>()

                                            StocktakingScreen(
                                                route.draftId,
                                                viewModel,
                                                activeItems,
                                                activeWarehouses,
                                                settings,
                                                activeUser
                                            ) {
                                                navController.popBackStack()
                                            }
                                        }

                                        composable<BravoRoute.Documents> {
                                            DocumentsScreen(
                                                viewModel = viewModel,
                                                documents = documents,
                                                items = items,
                                                warehouses = warehouses,
                                                settings = settings,
                                                activeUser = activeUser,
                                                onEditDraft = { docType, docId ->
                                                    val target = when (docType) {
                                                        DocumentType.SUPPLY ->
                                                            BravoRoute.Supply(docId)

                                                        DocumentType.DISPATCH ->
                                                            BravoRoute.Dispatch(docId)

                                                        DocumentType.TRANSFER ->
                                                            BravoRoute.Transfer(docId)

                                                        DocumentType.RETURN_SUPPLY,
                                                        DocumentType.RETURN_DISPATCH ->
                                                            BravoRoute.Returns(docId)

                                                        DocumentType.STOCKTAKING ->
                                                            BravoRoute.Stocktaking(docId)

                                                        else -> null
                                                    }

                                                    if (target != null) {
                                                        navController.navigate(target)
                                                    }
                                                },
                                                onBack = {
                                                    navController.popBackStack()
                                                }
                                            )
                                        }

                                        composable<BravoRoute.Reports> {
                                            ReportsScreen(
                                                items,
                                                warehouses,
                                                balances,
                                                movements,
                                                documents,
                                                settings,
                                                activeUser
                                            ) {
                                                navController.popBackStack()
                                            }
                                        }

                                        composable<BravoRoute.Settings> {
                                            SettingsScreen(
                                                viewModel = viewModel,
                                                settings = settings,
                                                users = users,
                                                activeUser = activeUser,
                                                warehouses = warehouses,
                                                onNavigateWarehouses = {
                                                    navController.navigate(
                                                        BravoRoute.Warehouses
                                                    )
                                                },
                                                onNavigateBackup = {
                                                    navController.navigate(
                                                        BravoRoute.Backup
                                                    )
                                                },
                                                onNavigateAuditLog = {
                                                    navController.navigate(
                                                        BravoRoute.AuditLog
                                                    )
                                                },
                                                onBack = {
                                                    navController.popBackStack()
                                                }
                                            )
                                        }

                                        composable<BravoRoute.Backup> {
                                            BackupScreen(
                                                viewModel = viewModel,
                                                activeUser = activeUser,
                                                itemsCount = items.size,
                                                warehousesCount = warehouses.size,
                                                documentsCount = documents.size,
                                                onRestoreComplete = {
                                                    app.resetContainer()
                                                    recreate()
                                                },
                                                onBack = {
                                                    navController.popBackStack()
                                                }
                                            )
                                        }

                                        composable<BravoRoute.AuditLog> {
                                            AuditLogScreen(
                                                auditLogs,
                                                settings
                                            ) {
                                                navController.popBackStack()
                                            }
                                        }
                                    }

                                    if (
                                        destination?.hasRoute<BravoRoute.Settings>() == true &&
                                        activeUser.canManageBackupAndSettings
                                    ) {
                                        FloatingActionButton(
                                            onClick = {
                                                showBiometricSettings = true
                                            },
                                            modifier = Modifier
                                                .align(Alignment.BottomEnd)
                                                .padding(16.dp)
                                        ) {
                                            Icon(
                                                Icons.Default.Fingerprint,
                                                contentDescription =
                                                    "إعدادات الدخول بالبصمة"
                                            )
                                        }
                                    }
                                }

                                if (currentHubTab != null) {
                                    OnyxBottomNavigationBar(
                                        selectedTab = currentHubTab,
                                        onSelectTab = { tab ->
                                            when (tab) {
                                                OnyxTopTab.DASHBOARD ->
                                                    navigateToHub(
                                                        BravoRoute.Dashboard
                                                    )

                                                OnyxTopTab.DOCUMENTS ->
                                                    navigateToHub(
                                                        BravoRoute.Documents
                                                    )

                                                OnyxTopTab.ITEMS ->
                                                    navigateToHub(
                                                        BravoRoute.Items
                                                    )

                                                OnyxTopTab.REPORTS ->
                                                    navigateToHub(
                                                        BravoRoute.Reports
                                                    )

                                                OnyxTopTab.MORE ->
                                                    showModulesSheet = true
                                            }
                                        },
                                        onOpenModulesSheet = {
                                            showModulesSheet = true
                                        }
                                    )
                                }
                            }

                            if (showModulesSheet) {
                                OnyxModulesBottomSheet(
                                    onNavigate = { route ->
                                        if (route is BravoRoute.Dashboard) {
                                            navigateToHub(route)
                                        } else {
                                            navController.navigate(route) {
                                                launchSingleTop = true
                                            }
                                        }
                                    },
                                    onDismiss = {
                                        showModulesSheet = false
                                    }
                                )
                            }

                            if (showBiometricSettings) {
                                BiometricLoginSettingsDialog(
                                    hasPinFallback =
                                        activeUser.pinCode.isNotBlank(),
                                    onDismiss = {
                                        showBiometricSettings = false
                                        biometricEnabled =
                                            FingerprintLoginPreferences.isEnabled(
                                                this@MainActivity
                                            )
                                    }
                                )
                            }

                            if (showExitDialog) {
                                AlertDialog(
                                    onDismissRequest = {
                                        showExitDialog = false
                                    },
                                    title = {
                                        Text("تأكيد الخروج")
                                    },
                                    text = {
                                        Text("هل تريد الخروج من التطبيق؟")
                                    },
                                    confirmButton = {
                                        TextButton(
                                            onClick = {
                                                showExitDialog = false
                                                finish()
                                            }
                                        ) {
                                            Text("نعم، خروج")
                                        }
                                    },
                                    dismissButton = {
                                        TextButton(
                                            onClick = {
                                                showExitDialog = false
                                            }
                                        ) {
                                            Text("إلغاء")
                                        }
                                    }
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    private fun showBiometricPrompt(
        onAuthenticated: () -> Unit
    ) {
        if (
            BiometricManager.from(this).canAuthenticate(BIOMETRIC_STRONG) !=
            BiometricManager.BIOMETRIC_SUCCESS
        ) {
            return
        }

        val prompt = BiometricPrompt(
            this,
            mainExecutor,
            object : BiometricPrompt.AuthenticationCallback() {
                override fun onAuthenticationSucceeded(
                    result: BiometricPrompt.AuthenticationResult
                ) {
                    onAuthenticated()
                }
            }
        )

        val promptInfo = BiometricPrompt.PromptInfo.Builder()
            .setTitle("تسجيل الدخول إلى براڤو برو")
            .setSubtitle(
                "استخدم بصمتك للمتابعة، أو اختر استخدام رمز PIN"
            )
            .setNegativeButtonText("استخدام رمز PIN")
            .setAllowedAuthenticators(BIOMETRIC_STRONG)
            .build()

        prompt.authenticate(promptInfo)
    }
}

@Composable
private fun LoadingLoginScreen() {
    Surface(
        modifier = Modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background
    ) {
        Column(
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            CircularProgressIndicator()

            Text(
                text = "جارٍ تحميل بيانات المستخدم...",
                modifier = Modifier.padding(top = 16.dp)
            )
        }
    }
}

@Composable
private fun InitialPinSetupScreen(
    onSave: suspend (String) -> Unit
) {
    var pin by rememberSaveable {
        mutableStateOf("")
    }

    var confirmation by rememberSaveable {
        mutableStateOf("")
    }

    var error by remember {
        mutableStateOf<String?>(null)
    }

    var saving by remember {
        mutableStateOf(false)
    }

    val scope = rememberCoroutineScope()

    Surface(
        modifier = Modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(24.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = "براڤو برو",
                style = MaterialTheme.typography.headlineMedium
            )

            Text(
                text = "إعداد رمز الدخول لأول مرة",
                style = MaterialTheme.typography.titleLarge,
                modifier = Modifier.padding(top = 16.dp)
            )

            Text(
                text = "أنشئ رمزاً من 4 إلى 12 رقماً لحماية حسابك.",
                modifier = Modifier.padding(top = 8.dp)
            )

            OutlinedTextField(
                value = pin,
                onValueChange = {
                    if (it.length <= 12 && it.all(Char::isDigit)) {
                        pin = it
                        error = null
                    }
                },
                label = {
                    Text("رمز PIN الجديد")
                },
                singleLine = true,
                visualTransformation = PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(
                    keyboardType = KeyboardType.NumberPassword
                ),
                modifier = Modifier.padding(top = 16.dp)
            )

            OutlinedTextField(
                value = confirmation,
                onValueChange = {
                    if (it.length <= 12 && it.all(Char::isDigit)) {
                        confirmation = it
                        error = null
                    }
                },
                label = {
                    Text("تأكيد رمز PIN")
                },
                singleLine = true,
                visualTransformation = PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(
                    keyboardType = KeyboardType.NumberPassword
                ),
                modifier = Modifier.padding(top = 12.dp)
            )

            if (error != null) {
                Text(
                    text = error!!,
                    color = MaterialTheme.colorScheme.error,
                    modifier = Modifier.padding(top = 8.dp)
                )
            }

            Button(
                enabled = !saving &&
                    pin.length in 4..12 &&
                    confirmation.length in 4..12,
                onClick = {
                    if (pin != confirmation) {
                        error = "رمزا PIN غير متطابقين"
                        return@Button
                    }

                    saving = true
                    error = null

                    scope.launch {
                        try {
                            onSave(pin)
                        } catch (e: Exception) {
                            error = e.message ?: "تعذر حفظ رمز PIN"
                        } finally {
                            saving = false
                        }
                    }
                },
                modifier = Modifier.padding(top = 20.dp)
            ) {
                Text(
                    if (saving) "جارٍ الحفظ..." else "حفظ ومتابعة"
                )
            }
        }
    }
}

@Composable
private fun PinLockScreen(
    userId: Long,
    biometricAvailable: Boolean,
    onBiometric: () -> Unit,
    onVerify: suspend (String) -> Unit,
    onUnlocked: () -> Unit
) {
    val context = LocalContext.current

    var pin by rememberSaveable(userId) {
        mutableStateOf("")
    }

    var error by remember {
        mutableStateOf<String?>(null)
    }

    var checking by remember {
        mutableStateOf(false)
    }

    var attemptStatus by remember(userId) {
        mutableStateOf(
            PinAttemptLimiter.getStatus(context, userId)
        )
    }

    val scope = rememberCoroutineScope()

    LaunchedEffect(userId) {
        while (true) {
            attemptStatus =
                PinAttemptLimiter.getStatus(context, userId)

            delay(1000)
        }
    }

    val locked = attemptStatus.isLocked

    val remainingSeconds =
        (attemptStatus.remainingLockMillis + 999L) / 1000L

    Surface(
        modifier = Modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(24.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = "براڤو برو",
                style = MaterialTheme.typography.headlineMedium
            )

            Text(
                text = "أدخل رمز الدخول (PIN)",
                style = MaterialTheme.typography.titleLarge,
                modifier = Modifier.padding(top = 16.dp)
            )

            OutlinedTextField(
                value = pin,
                onValueChange = {
                    if (
                        !locked &&
                        it.length <= 12 &&
                        it.all(Char::isDigit)
                    ) {
                        pin = it
                        error = null
                    }
                },
                label = {
                    Text("رمز PIN")
                },
                singleLine = true,
                enabled = !locked && !checking,
                isError = error != null,
                visualTransformation = PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(
                    keyboardType = KeyboardType.NumberPassword
                ),
                modifier = Modifier.padding(top = 16.dp)
            )

            if (locked) {
                Text(
                    text = "تم إيقاف المحاولات مؤقتاً. حاول بعد $remainingSeconds ثانية.",
                    color = MaterialTheme.colorScheme.error,
                    modifier = Modifier.padding(top = 12.dp)
                )
            } else {
                if (error != null) {
                    Text(
                        text = error!!,
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier.padding(top = 8.dp)
                    )
                }

                Text(
                    text = "المحاولات المتبقية: ${attemptStatus.remainingAttempts}",
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.padding(top = 8.dp)
                )
            }

            Button(
                enabled = !locked && !checking && pin.isNotBlank(),
                onClick = {
                    checking = true
                    error = null

                    scope.launch {
                        try {
                            onVerify(pin)

                            attemptStatus =
                                PinAttemptLimiter.getStatus(
                                    context,
                                    userId
                                )

                            onUnlocked()
                        } catch (e: Exception) {
                            pin = ""

                            // تسجيل المحاولة يتم داخل Repository.
                            // نحدّث الحالة فقط لتجنب احتساب الخطأ مرتين.
                            attemptStatus =
                                PinAttemptLimiter.getStatus(
                                    context,
                                    userId
                                )

                            error = if (attemptStatus.isLocked) {
                                "تم تجاوز عدد المحاولات. انتظر دقيقة."
                            } else {
                                e.message
                                    ?: "رمز PIN غير صحيح."
                            }
                        } finally {
                            checking = false
                        }
                    }
                },
                modifier = Modifier.padding(top = 16.dp)
            ) {
                Text(
                    if (checking) "جارٍ التحقق..." else "دخول"
                )
            }

            if (biometricAvailable && !locked) {
                TextButton(
                    onClick = onBiometric,
                    modifier = Modifier.padding(top = 8.dp)
                ) {
                    Icon(
                        Icons.Default.Fingerprint,
                        contentDescription = null
                    )

                    Text(
                        "الدخول بالبصمة",
                        modifier = Modifier.padding(start = 8.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun BackHandlerCompat(
    enabled: Boolean,
    onBack: () -> Unit
) {
    androidx.activity.compose.BackHandler(
        enabled = enabled,
        onBack = onBack
    )
}
