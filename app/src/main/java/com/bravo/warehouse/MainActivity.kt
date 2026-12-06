package com.bravo.warehouse

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.input.KeyboardOptions
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import com.bravo.warehouse.data.model.DocumentType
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

class MainActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        val app = application as BravoWarehouseApplication

        setContent {

            val viewModel: BravoWarehouseViewModel = viewModel(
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

            var showExitDialog by remember {
                mutableStateOf(false)
            }

            CompositionLocalProvider(
                LocalLayoutDirection provides LayoutDirection.Rtl
            ) {

                BravoWarehouseTheme {

                    if (!unlocked && activeUser.pinCode.isNotBlank()) {

                        PinLockScreen(
                            correctPin = activeUser.pinCode.trim(),
                            onUnlocked = {
                                unlocked = true
                            }
                        )

                    } else {

                        val navController = rememberNavController()

                        val backStackEntry by
                            navController.currentBackStackEntryAsState()

                        val destination = backStackEntry?.destination

                        var showModulesSheet by remember {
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

                        BackHandler {
                            val navigatedBack =
                                navController.popBackStack()

                            if (!navigatedBack) {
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
                                        if (currentHubTab != null) {
                                            Modifier.consumeWindowInsets(
                                                WindowInsets.navigationBars
                                            )
                                        } else {
                                            Modifier
                                        }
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
                                            onNavigate = {
                                                route ->
                                                navController.navigate(route)
                                            }
                                        )
                                    }

                                    composable<BravoRoute.Items> {
                                        ItemsScreen(
                                            viewModel = viewModel,
                                            items = items,
                                            balances = balances,
                                            settings = settings,
                                            activeUser = activeUser,
                                            onBack = {
                                                navController.popBackStack()
                                            }
                                        )
                                    }

                                    composable<BravoRoute.Warehouses> {
                                        WarehousesScreen(
                                            viewModel = viewModel,
                                            warehouses = warehouses,
                                            balances = balances,
                                            activeUser = activeUser,
                                            onBack = {
                                                navController.popBackStack()
                                            }
                                        )
                                    }

                                    composable<BravoRoute.Supply> { entry ->
                                        val route =
                                            entry.toRoute<BravoRoute.Supply>()

                                        SupplyScreen(
                                            draftId = route.draftId,
                                            viewModel = viewModel,
                                            activeItems = activeItems,
                                            activeWarehouses = activeWarehouses,
                                            settings = settings,
                                            activeUser = activeUser,
                                            onBack = {
                                                navController.popBackStack()
                                            }
                                        )
                                    }

                                    composable<BravoRoute.Dispatch> { entry ->
                                        val route =
                                            entry.toRoute<BravoRoute.Dispatch>()

                                        DispatchScreen(
                                            draftId = route.draftId,
                                            viewModel = viewModel,
                                            activeItems = activeItems,
                                            activeWarehouses = activeWarehouses,
                                            settings = settings,
                                            activeUser = activeUser,
                                            onBack = {
                                                navController.popBackStack()
                                            }
                                        )
                                    }

                                    composable<BravoRoute.Transfer> { entry ->
                                        val route =
                                            entry.toRoute<BravoRoute.Transfer>()

                                        TransferScreen(
                                            draftId = route.draftId,
                                            viewModel = viewModel,
                                            activeItems = activeItems,
                                            activeWarehouses = activeWarehouses,
                                            settings = settings,
                                            activeUser = activeUser,
                                            onBack = {
                                                navController.popBackStack()
                                            }
                                        )
                                    }

                                    composable<BravoRoute.Returns> { entry ->
                                        val route =
                                            entry.toRoute<BravoRoute.Returns>()

                                        ReturnsScreen(
                                            draftId = route.draftId,
                                            viewModel = viewModel,
                                            activeItems = activeItems,
                                            warehouses = warehouses,
                                            settings = settings,
                                            activeUser = activeUser,
                                            onBack = {
                                                navController.popBackStack()
                                            }
                                        )
                                    }

                                    composable<BravoRoute.Stocktaking> { entry ->
                                        val route =
                                            entry.toRoute<BravoRoute.Stocktaking>()

                                        StocktakingScreen(
                                            draftId = route.draftId,
                                            viewModel = viewModel,
                                            activeItems = activeItems,
                                            activeWarehouses = activeWarehouses,
                                            settings = settings,
                                            activeUser = activeUser,
                                            onBack = {
                                                navController.popBackStack()
                                            }
                                        )
                                    }

                                    composable<BravoRoute.Documents> {
                                        DocumentsScreen(
                                            viewModel = viewModel,
                                            documents = documents,
                                            items = items,
                                            warehouses = warehouses,
                                            settings = settings,
                                            activeUser = activeUser,
                                            onEditDraft = {
                                                docType,
                                                docId ->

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
                                            items = items,
                                            warehouses = warehouses,
                                            balances = balances,
                                            movements = movements,
                                            documents = documents,
                                            settings = settings,
                                            activeUser = activeUser,
                                            onBack = {
                                                navController.popBackStack()
                                            }
                                        )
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
                                            auditLogs = auditLogs,
                                            settings = settings,
                                            onBack = {
                                                navController.popBackStack()
                                            }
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
                                                navigateToHub(BravoRoute.Dashboard)

                                            OnyxTopTab.DOCUMENTS ->
                                                navigateToHub(BravoRoute.Documents)

                                            OnyxTopTab.ITEMS ->
                                                navigateToHub(BravoRoute.Items)

                                            OnyxTopTab.REPORTS ->
                                                navigateToHub(BravoRoute.Reports)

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

@Composable
private fun PinLockScreen(
    correctPin: String,
    onUnlocked: () -> Unit
) {

    var pin by rememberSaveable {
        mutableStateOf("")
    }

    var error by remember {
        mutableStateOf(false)
    }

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
                    if (it.length <= 12 && it.all(Char::isDigit)) {
                        pin = it
                        error = false
                    }
                },
                label = {
                    Text("رمز PIN")
                },
                singleLine = true,
                isError = error,
                visualTransformation = PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(
                    keyboardType = KeyboardType.NumberPassword
                ),
                modifier = Modifier.padding(top = 16.dp)
            )

            if (error) {
                Text(
                    text = "الرمز غير صحيح",
                    color = MaterialTheme.colorScheme.error,
                    modifier = Modifier.padding(top = 8.dp)
                )
            }

            Button(
                enabled = pin.isNotBlank(),
                onClick = {
                    if (pin.trim() == correctPin) {
                        onUnlocked()
                    } else {
                        error = true
                        pin = ""
                    }
                },
                modifier = Modifier.padding(top = 16.dp)
            ) {
                Text("دخول")
            }
        }
    }
}
