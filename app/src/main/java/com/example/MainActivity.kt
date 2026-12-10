package com.example

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ReceiptLong
import androidx.compose.material.icons.automirrored.outlined.ReceiptLong
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.EditNote
import androidx.compose.material.icons.filled.Storefront
import androidx.compose.material.icons.outlined.BarChart
import androidx.compose.material.icons.outlined.EditNote
import androidx.compose.material.icons.outlined.Storefront
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.core.content.IntentCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.ui.StrukKuViewModel
import com.example.ui.screens.BuatStrukScreen
import com.example.ui.screens.PengaturanScreen
import com.example.ui.screens.PratinjauStrukScreen
import com.example.ui.screens.RekapScreen
import com.example.ui.screens.RiwayatScreen
import com.example.ui.screens.ScanStrukScreen
import com.example.ui.theme.StrukKuTheme

private const val ROUTE_BUAT_STRUK = "buat_struk"
private const val ROUTE_RIWAYAT = "riwayat"
private const val ROUTE_REKAP = "rekap"
private const val ROUTE_PENGATURAN = "pengaturan"
private const val ROUTE_PRATINJAU = "pratinjau"
private const val ROUTE_SCAN_STRUK = "scan_struk"

private data class BottomNavTab(
    val route: String,
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector
)

class MainActivity : ComponentActivity() {
    private var pendingSharedImageUri by mutableStateOf<Uri?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        if (savedInstanceState == null) {
            pendingSharedImageUri = extractSharedImageUri(intent)
        }
        setContent {
            StrukKuTheme {
                StrukKuApp(
                    sharedImageUri = pendingSharedImageUri,
                    onSharedImageHandled = { pendingSharedImageUri = null }
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        extractSharedImageUri(intent)?.let { uri ->
            pendingSharedImageUri = uri
        }
    }

    private fun extractSharedImageUri(intent: Intent?): Uri? {
        if (intent?.action != Intent.ACTION_SEND) return null
        val type = intent.type ?: ""
        if (!type.startsWith("image/") && type != "*/*") return null
        val streamUri = IntentCompat.getParcelableExtra(intent, Intent.EXTRA_STREAM, Uri::class.java)
        if (streamUri != null) return streamUri
        val clipCount = intent.clipData?.itemCount ?: 0
        return if (clipCount > 0) intent.clipData?.getItemAt(0)?.uri else null
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StrukKuApp(
    sharedImageUri: Uri? = null,
    onSharedImageHandled: () -> Unit = {},
    viewModel: StrukKuViewModel = viewModel()
) {
    val navController = rememberNavController()
    val snackbarHostState = remember { SnackbarHostState() }

    val storeProfile by viewModel.storeProfile.collectAsStateWithLifecycle()
    val formState by viewModel.formState.collectAsStateWithLifecycle()
    val scanState by viewModel.scanState.collectAsStateWithLifecycle()
    val previewTx by viewModel.previewTransaction.collectAsStateWithLifecycle()
    val historyFilter by viewModel.historyFilter.collectAsStateWithLifecycle()
    val filteredTransactions by viewModel.filteredTransactions.collectAsStateWithLifecycle()
    val dailyRecap by viewModel.dailyRecap.collectAsStateWithLifecycle()
    val printerState by viewModel.printerState.collectAsStateWithLifecycle()
    val uiNotice by viewModel.uiNotice.collectAsStateWithLifecycle()

    LaunchedEffect(sharedImageUri) {
        sharedImageUri?.let { uri ->
            viewModel.resetScanState()
            viewModel.scanReceiptUri(uri)
            navController.navigate(ROUTE_SCAN_STRUK) {
                launchSingleTop = true
            }
            onSharedImageHandled()
        }
    }

    LaunchedEffect(uiNotice) {
        uiNotice?.let { msg ->
            snackbarHostState.showSnackbar(msg)
            viewModel.consumeNotice()
        }
    }

    val tabs = remember {
        listOf(
            BottomNavTab(
                route = ROUTE_BUAT_STRUK,
                label = "Buat Struk",
                selectedIcon = Icons.Filled.EditNote,
                unselectedIcon = Icons.Outlined.EditNote
            ),
            BottomNavTab(
                route = ROUTE_RIWAYAT,
                label = "Riwayat",
                selectedIcon = Icons.AutoMirrored.Filled.ReceiptLong,
                unselectedIcon = Icons.AutoMirrored.Outlined.ReceiptLong
            ),
            BottomNavTab(
                route = ROUTE_REKAP,
                label = "Rekap",
                selectedIcon = Icons.Filled.BarChart,
                unselectedIcon = Icons.Outlined.BarChart
            ),
            BottomNavTab(
                route = ROUTE_PENGATURAN,
                label = "Toko & Printer",
                selectedIcon = Icons.Filled.Storefront,
                unselectedIcon = Icons.Outlined.Storefront
            )
        )
    }

    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = navBackStackEntry?.destination?.route ?: ROUTE_BUAT_STRUK
    val showChrome = currentRoute != ROUTE_PRATINJAU && currentRoute != ROUTE_SCAN_STRUK

    val isExpandedWidth = LocalConfiguration.current.screenWidthDp >= 720

    val navigateTab: (String) -> Unit = { targetRoute ->
        navController.navigate(targetRoute) {
            popUpTo(navController.graph.findStartDestination().id) {
                saveState = true
            }
            launchSingleTop = true
            restoreState = true
        }
    }

    Scaffold(
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
        topBar = {
            if (showChrome) {
                val activeTab = tabs.firstOrNull { it.route == currentRoute }
                TopAppBar(
                    title = {
                        Text(
                            text = if (activeTab != null) "StrukKu • ${activeTab.label}" else "StrukKu",
                            fontWeight = FontWeight.Bold
                        )
                    },
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = MaterialTheme.colorScheme.surface,
                        titleContentColor = MaterialTheme.colorScheme.onSurface
                    )
                )
            }
        },
        bottomBar = {
            if (showChrome && !isExpandedWidth) {
                NavigationBar(
                    windowInsets = WindowInsets.navigationBars,
                    containerColor = MaterialTheme.colorScheme.surface
                ) {
                    tabs.forEach { tab ->
                        val selected = currentRoute == tab.route
                        NavigationBarItem(
                            selected = selected,
                            onClick = { navigateTab(tab.route) },
                            icon = {
                                Icon(
                                    imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                    contentDescription = tab.label
                                )
                            },
                            label = { Text(tab.label, maxLines = 1) },
                            modifier = Modifier.testTag("nav_${tab.route}")
                        )
                    }
                }
            }
        }
    ) { innerPadding ->
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            if (showChrome && isExpandedWidth) {
                NavigationRail(
                    containerColor = MaterialTheme.colorScheme.surface
                ) {
                    tabs.forEach { tab ->
                        val selected = currentRoute == tab.route
                        NavigationRailItem(
                            selected = selected,
                            onClick = { navigateTab(tab.route) },
                            icon = {
                                Icon(
                                    imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                    contentDescription = tab.label
                                )
                            },
                            label = { Text(tab.label) },
                            modifier = Modifier.testTag("rail_${tab.route}")
                        )
                    }
                }
            }

            Box(modifier = Modifier.weight(1f)) {
                NavHost(
                    navController = navController,
                    startDestination = ROUTE_BUAT_STRUK
                ) {
                    composable(ROUTE_BUAT_STRUK) {
                        BuatStrukScreen(
                            formState = formState,
                            storeProfile = storeProfile,
                            onSelectType = viewModel::selectTransactionType,
                            onProviderChange = viewModel::updateProviderName,
                            onRecipientChange = viewModel::updateRecipientName,
                            onAccountNumberChange = viewModel::updateAccountNumber,
                            onNominalChange = viewModel::updateNominalInput,
                            onAdminFeeChange = viewModel::updateAdminFeeInput,
                            onReferenceChange = viewModel::updateReferenceNumber,
                            onRefreshTimeAndRef = viewModel::regenerateReferenceAndTime,
                            onResetForm = viewModel::resetFormForNewTransaction,
                            onOpenPreview = {
                                if (viewModel.preparePreviewFromForm()) {
                                    viewModel.clearPrinterMessages()
                                    navController.navigate(ROUTE_PRATINJAU)
                                }
                            },
                            onOpenScan = {
                                viewModel.resetScanState()
                                navController.navigate(ROUTE_SCAN_STRUK)
                            },
                            onOpenSettings = { navigateTab(ROUTE_PENGATURAN) }
                        )
                    }

                    composable(ROUTE_SCAN_STRUK) {
                        ScanStrukScreen(
                            scanState = scanState,
                            onCreateCameraUri = viewModel::createTempCameraUri,
                            onImageSelected = viewModel::scanReceiptUri,
                            onTypeChange = viewModel::updateScanType,
                            onProviderChange = viewModel::updateScanProvider,
                            onRecipientChange = viewModel::updateScanRecipient,
                            onAccountChange = viewModel::updateScanAccount,
                            onNominalChange = viewModel::updateScanNominal,
                            onAdminFeeChange = viewModel::updateScanAdminFee,
                            onReferenceChange = viewModel::updateScanReference,
                            onConvertToReceiptPreview = {
                                if (viewModel.applyScanToFormAndPreview()) {
                                    viewModel.clearPrinterMessages()
                                    navController.navigate(ROUTE_PRATINJAU) {
                                        popUpTo(ROUTE_BUAT_STRUK)
                                    }
                                }
                            },
                            onApplyToFormOnly = {
                                viewModel.applyScanToFormOnly()
                                navController.popBackStack()
                            },
                            onBack = { navController.popBackStack() }
                        )
                    }

                    composable(ROUTE_RIWAYAT) {
                        RiwayatScreen(
                            transactions = filteredTransactions,
                            filterState = historyFilter,
                            onSearchQueryChange = viewModel::updateSearchQuery,
                            onDateFilterChange = viewModel::updateDateFilter,
                            onCustomDateSelected = viewModel::updateHistorySelectedDate,
                            onTypeFilterChange = viewModel::updateHistoryTypeFilter,
                            onOpenTransaction = { tx ->
                                viewModel.openHistoryTransactionPreview(tx)
                                viewModel.clearPrinterMessages()
                                navController.navigate(ROUTE_PRATINJAU)
                            },
                            onDeleteTransaction = viewModel::deleteTransaction,
                            onExportFeedback = viewModel::postNotice
                        )
                    }

                    composable(ROUTE_REKAP) {
                        RekapScreen(
                            recap = dailyRecap,
                            storeProfile = storeProfile,
                            printerState = printerState,
                            bluetoothManager = viewModel.bluetoothManager,
                            onShiftDate = viewModel::shiftRecapDate,
                            onSelectDate = viewModel::setRecapDate,
                            onPrintRecap = viewModel::printDailyRecap,
                            onOpenSettings = { navigateTab(ROUTE_PENGATURAN) },
                            onRefreshBluetooth = viewModel::refreshBluetoothStatus
                        )
                    }

                    composable(ROUTE_PENGATURAN) {
                        PengaturanScreen(
                            storeProfile = storeProfile,
                            printerState = printerState,
                            bluetoothManager = viewModel.bluetoothManager,
                            onSaveStoreProfile = viewModel::saveStoreProfile,
                            onPaperWidthChange = viewModel::setPaperWidth,
                            onSelectPrinter = viewModel::selectPrinter,
                            onRefreshBluetooth = viewModel::refreshBluetoothStatus,
                            onStartScan = viewModel::startPrinterScan,
                            onStopScan = viewModel::stopPrinterScan,
                            onTestPrint = viewModel::printTestReceipt
                        )
                    }

                    composable(ROUTE_PRATINJAU) {
                        PratinjauStrukScreen(
                            transaction = previewTx,
                            storeProfile = storeProfile,
                            printerState = printerState,
                            bluetoothManager = viewModel.bluetoothManager,
                            onPaperWidthChange = viewModel::setPaperWidth,
                            onPrintClick = viewModel::printCurrentPreviewTransaction,
                            onSaveOnlyClick = { viewModel.savePreviewTransactionOnly() },
                            onDeleteClick = viewModel::deleteTransaction,
                            onOpenPrinterSettings = { navigateTab(ROUTE_PENGATURAN) },
                            onRefreshBluetooth = viewModel::refreshBluetoothStatus,
                            onShareError = viewModel::postNotice,
                            onBack = { navController.popBackStack() }
                        )
                    }
                }
            }
        }
    }
}
