package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.BarChart
import androidx.compose.material.icons.outlined.PointOfSale
import androidx.compose.material.icons.outlined.ReceiptLong
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.TableRestaurant
import androidx.compose.material.icons.rounded.BarChart
import androidx.compose.material.icons.rounded.PointOfSale
import androidx.compose.material.icons.rounded.ReceiptLong
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.TableRestaurant
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.data.firebase.observeNetworkConnectivity
import com.example.data.local.ChopalDatabase
import com.example.data.local.ChopalLocalRepository
import com.example.data.local.LicenseManager
import com.example.data.model.OrderStatus
import com.example.data.model.OrderType
import com.example.data.model.UiState
import com.example.data.printer.BluetoothPrinterManager
import com.example.ui.components.ChopalBottomBar
import com.example.ui.components.ChopalTopBar
import com.example.ui.components.TicketPreviewDialog
import com.example.ui.screens.OrdersScreen
import com.example.ui.screens.PosScreen
import com.example.ui.screens.SalesScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.SignInScreen
import com.example.ui.screens.TablesScreen
import com.example.ui.theme.CharcoalCanvas
import com.example.ui.theme.CharcoalSurface
import com.example.ui.theme.ChopalTheme
import com.example.viewmodel.AppDestination
import com.example.viewmodel.ChopalViewModel

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
        )
        setContent {
            ChopalRootApp()
        }
    }
}

@Composable
private fun ChopalRootApp() {
    val vm: ChopalViewModel = viewModel(
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY]) {
                    "APPLICATION_KEY missing from CreationExtras"
                }
                val db = ChopalDatabase.getInstance(app)
                val deviceCode = LicenseManager.getDeviceCode(app)
                ChopalViewModel(
                    repository = ChopalLocalRepository(db),
                    printerManager = BluetoothPrinterManager(app),
                    deviceCode = deviceCode,
                    networkOnlineFlow = observeNetworkConnectivity(app)
                )
            }
        }
    )

    val activeAccountUiState by vm.activeAccountUiState.collectAsStateWithLifecycle()
    val hasExistingAccount by vm.hasExistingAccount.collectAsStateWithLifecycle()
    val authError by vm.authError.collectAsStateWithLifecycle()
    val config by vm.config.collectAsStateWithLifecycle()
    val isBusy by vm.isBusy.collectAsStateWithLifecycle()

    when (val state = activeAccountUiState) {
        is UiState.Loading -> {
            ChopalTheme(accentKey = "AMBER") {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(CharcoalCanvas),
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
                        Spacer(Modifier.size(12.dp))
                        Text("Opening Chopal POS...", color = Color.LightGray)
                    }
                }
            }
        }
        is UiState.Error -> {
            ChopalTheme(accentKey = "AMBER") {
                SignInScreen(
                    hasExistingAccount = hasExistingAccount,
                    isBusy = isBusy,
                    errorMessage = authError,
                    onClearError = vm::clearAuthError,
                    onGoogleSuccess = vm::signInWithGoogle,
                    onSignUp = vm::signUp,
                    onSignIn = vm::signIn
                )
            }
        }
        is UiState.Success -> {
            val account = state.data
            if (account == null) {
                ChopalTheme(accentKey = config.accentKey) {
                    SignInScreen(
                        hasExistingAccount = hasExistingAccount,
                        isBusy = isBusy,
                        errorMessage = authError,
                        onClearError = vm::clearAuthError,
                        onGoogleSuccess = vm::signInWithGoogle,
                        onSignUp = vm::signUp,
                        onSignIn = vm::signIn
                    )
                }
            } else {
                ChopalPosShell(
                    vm = vm,
                    accountEmail = account.email,
                    accountName = account.displayName,
                    accountProvider = account.provider
                )
            }
        }
    }
}

@Composable
private fun ChopalPosShell(
    vm: ChopalViewModel,
    accountEmail: String,
    accountName: String,
    accountProvider: String
) {
    val snackbarHostState = remember { SnackbarHostState() }
    val destination by vm.destination.collectAsStateWithLifecycle()
    val config by vm.config.collectAsStateWithLifecycle()
    val categories by vm.categories.collectAsStateWithLifecycle()
    val menuItems by vm.menuItems.collectAsStateWithLifecycle()
    val tables by vm.tables.collectAsStateWithLifecycle()
    val orders by vm.orders.collectAsStateWithLifecycle()
    val bills by vm.bills.collectAsStateWithLifecycle()
    val cart by vm.cart.collectAsStateWithLifecycle()
    val syncStatus by vm.syncStatus.collectAsStateWithLifecycle()
    val isLoading by vm.isInitialLoading.collectAsStateWithLifecycle()
    val isBusy by vm.isBusy.collectAsStateWithLifecycle()
    val ticketPreview by vm.ticketPreview.collectAsStateWithLifecycle()
    val pairedPrinters by vm.pairedPrinters.collectAsStateWithLifecycle()
    val printerMsg by vm.printerStatusMessage.collectAsStateWithLifecycle()

    LaunchedEffect(vm) {
        vm.messages.collect { msg ->
            snackbarHostState.currentSnackbarData?.dismiss()
            snackbarHostState.showSnackbar(msg)
        }
    }

    if (destination != AppDestination.TABLES) {
        BackHandler { vm.navigateTo(AppDestination.TABLES) }
    }

    val activeOrderCount = orders.count {
        it.status != OrderStatus.SETTLED.name && it.status != OrderStatus.CANCELLED.name
    }

    ChopalTheme(accentKey = config.accentKey) {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .background(CharcoalCanvas)
        ) {
            val useRail = maxWidth >= 840.dp

            Row(modifier = Modifier.fillMaxSize()) {
                if (useRail) {
                    NavigationRail(
                        containerColor = CharcoalSurface,
                        modifier = Modifier
                            .fillMaxHeight()
                            .windowInsetsPadding(WindowInsets.statusBars)
                            .windowInsetsPadding(WindowInsets.navigationBars)
                    ) {
                        Spacer(Modifier.size(8.dp))
                        listOf(
                            Triple(AppDestination.TABLES, Icons.Rounded.TableRestaurant, Icons.Outlined.TableRestaurant),
                            Triple(AppDestination.POS, Icons.Rounded.PointOfSale, Icons.Outlined.PointOfSale),
                            Triple(AppDestination.ORDERS, Icons.Rounded.ReceiptLong, Icons.Outlined.ReceiptLong),
                            Triple(AppDestination.SALES, Icons.Rounded.BarChart, Icons.Outlined.BarChart),
                        ).forEach { (dest, activeIcon, inactiveIcon) ->
                            val selected = destination == dest
                            NavigationRailItem(
                                selected = selected,
                                onClick = { vm.navigateTo(dest) },
                                icon = {
                                    Icon(
                                        if (selected) activeIcon else inactiveIcon,
                                        contentDescription = dest.label
                                    )
                                },
                                label = { Text(dest.label) }
                            )
                        }
                        Spacer(Modifier.weight(1f))
                        NavigationRailItem(
                            selected = destination == AppDestination.SETTINGS,
                            onClick = { vm.navigateTo(AppDestination.SETTINGS) },
                            icon = {
                                Icon(
                                    if (destination == AppDestination.SETTINGS) Icons.Rounded.Settings else Icons.Outlined.Settings,
                                    contentDescription = "Settings & Customization"
                                )
                            },
                            label = { Text("Settings") },
                            modifier = Modifier.testTag("settings_gear_rail_bottom")
                        )
                    }
                    VerticalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                }

                Scaffold(
                    containerColor = CharcoalCanvas,
                    contentWindowInsets = WindowInsets(0, 0, 0, 0),
                    snackbarHost = { SnackbarHost(snackbarHostState) },
                    topBar = {
                        ChopalTopBar(
                            restaurantName = config.restaurantName,
                            screenTitle = destination.label,
                            syncStatus = syncStatus,
                            onSettingsClick = { vm.navigateTo(AppDestination.SETTINGS) }
                        )
                    },
                    bottomBar = {
                        if (!useRail) {
                            ChopalBottomBar(
                                current = destination,
                                activeOrderCount = activeOrderCount,
                                cartItemCount = cart.totalItemCount,
                                onSelect = { vm.navigateTo(it) }
                            )
                        }
                    }
                ) { innerPadding ->
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(innerPadding)
                    ) {
                        if (isLoading && tables.isEmpty() && menuItems.isEmpty()) {
                            Column(
                                modifier = Modifier.align(Alignment.Center),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
                                Spacer(Modifier.size(12.dp))
                                Text("Loading Chopal POS...", color = Color.LightGray)
                            }
                        } else {
                            when (destination) {
                                AppDestination.TABLES -> TablesScreen(
                                    tables = tables,
                                    orders = orders,
                                    bills = bills,
                                    config = config,
                                    onOpenTable = vm::openTableInPos,
                                    onQuickOrder = { type -> vm.startNewQuickOrder(type) },
                                    onToggleReserve = vm::toggleTableReservation,
                                    onTransferTable = vm::transferTable,
                                    onMergeTables = vm::mergeTables,
                                    onPreviewBill = vm::previewOrderBill
                                )
                                AppDestination.POS -> PosScreen(
                                    categories = categories,
                                    menuItems = menuItems,
                                    cart = cart,
                                    config = config,
                                    isBusy = isBusy,
                                    onSetOrderType = vm::setCartOrderType,
                                    onSetCustomerDetails = vm::setCartCustomerDetails,
                                    onSetDiscount = vm::setCartDiscount,
                                    onAddItem = vm::addItemToCart,
                                    onIncrementLine = vm::incrementLine,
                                    onDecrementLine = vm::decrementLine,
                                    onRemoveLine = vm::removeUnsentLine,
                                    onClearCart = vm::clearCart,
                                    onSendKot = { vm.sendKot(openPreviewAfter = true) },
                                    onGenerateBill = vm::generateBillPreviewFromCart,
                                    onSettleOrder = vm::settleCartOrder
                                )
                                AppDestination.ORDERS -> OrdersScreen(
                                    orders = orders,
                                    config = config,
                                    onEditOrder = vm::loadOrderIntoCart,
                                    onUpdateStatus = vm::updateOrderStatus,
                                    onReprintKot = vm::reprintOrderKot,
                                    onPreviewBill = vm::previewOrderBill,
                                    onSettleOrder = vm::settleExistingOrder,
                                    onStartWebsiteOrder = { name, phone, ref ->
                                        vm.startNewQuickOrder(OrderType.WEBSITE, name, phone, ref)
                                    }
                                )
                                AppDestination.SALES -> SalesScreen(
                                    bills = bills,
                                    config = config,
                                    onPreviewBill = vm::previewSettledBill,
                                    onVoidBill = vm::voidBill,
                                    onPrintSalesReport = vm::previewDailySalesSummary
                                )
                                AppDestination.SETTINGS -> SettingsScreen(
                                    config = config,
                                    categories = categories,
                                    menuItems = menuItems,
                                    tables = tables,
                                    pairedPrinters = pairedPrinters,
                                    printerStatusMessage = printerMsg,
                                    syncStatus = syncStatus,
                                    accountEmail = accountEmail,
                                    accountName = accountName,
                                    accountProvider = accountProvider,
                                    requiredBluetoothPermissions = vm.requiredBluetoothPermissions(),
                                    onUpdateConfig = vm::updateConfig,
                                    onSaveCategory = vm::saveCategory,
                                    onDeleteCategory = vm::deleteCategory,
                                    onSaveMenuItem = vm::saveMenuItem,
                                    onToggleItemStock = vm::toggleMenuItemStock,
                                    onDeleteMenuItem = vm::deleteMenuItem,
                                    onReseedMenu = vm::reseedDefaultMenu,
                                    onSaveTable = vm::saveTable,
                                    onDeleteTable = vm::deleteTable,
                                    onRefreshPrinters = vm::refreshPairedPrinters,
                                    onTestKot = vm::testPrintKot,
                                    onTestBill = vm::testPrintBill,
                                    onSignOut = vm::signOut
                                )
                            }
                        }
                    }
                }
            }

            ticketPreview?.let { preview ->
                TicketPreviewDialog(
                    data = preview,
                    isBusy = isBusy,
                    onPrint = vm::printCurrentPreview,
                    onDismiss = vm::dismissTicketPreview
                )
            }
        }
    }
}
