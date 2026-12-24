package com.example.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.local.ChopalLocalRepository
import com.example.data.local.GoogleProfile
import com.example.data.local.LocalAccountEntity
import com.example.data.local.ObservedData
import com.example.data.model.DiningTable
import com.example.data.model.DiscountType
import com.example.data.model.KotBatch
import com.example.data.model.MenuCategory
import com.example.data.model.MenuItem
import com.example.data.model.OrderCalculator
import com.example.data.model.OrderLineItem
import com.example.data.model.OrderStatus
import com.example.data.model.OrderType
import com.example.data.model.PaymentMode
import com.example.data.model.RestaurantConfig
import com.example.data.model.RestaurantOrder
import com.example.data.model.SettledBill
import com.example.data.model.SyncStatus
import com.example.data.model.UiState
import com.example.data.model.safeFinite
import com.example.data.printer.BluetoothPrinterManager
import com.example.data.printer.EscPosFormatter
import com.example.data.printer.FormattedTicket
import com.example.data.printer.PairedPrinterDevice
import com.example.data.printer.PrintResult
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.UUID

enum class AppDestination(val label: String) {
    TABLES("Tables"),
    POS("POS"),
    ORDERS("Orders"),
    SALES("Sales"),
    SETTINGS("Settings")
}

data class CartState(
    val editingOrderId: String? = null,
    val previousTableId: String = "",
    val orderNumber: Long? = null,
    val existingBillNumber: String = "",
    val orderType: OrderType = OrderType.DINE_IN,
    val tableId: String = "",
    val tableCode: String = "",
    val guests: Long = 2L,
    val customerName: String = "",
    val customerPhone: String = "",
    val externalRef: String = "",
    val items: List<OrderLineItem> = emptyList(),
    val existingKotBatches: List<KotBatch> = emptyList(),
    val discountType: DiscountType = DiscountType.NONE,
    val discountValue: Double = 0.0,
    val notes: String = ""
) {
    val pendingKotCount: Int get() = items.sumOf { it.unsentQty }
    val totalItemCount: Int get() = items.sumOf { it.quantity }
}

data class TicketPreviewData(
    val title: String,
    val subtitle: String,
    val formatted: FormattedTicket,
    val printerAddress: String,
    val copies: Int = 1,
    val statusNote: String = ""
)

class ChopalViewModel(
    private val repository: ChopalLocalRepository,
    private val printerManager: BluetoothPrinterManager,
    val deviceCode: String,
    networkOnlineFlow: Flow<Boolean>
) : ViewModel() {

    private val _destination = MutableStateFlow(AppDestination.TABLES)
    val destination: StateFlow<AppDestination> = _destination.asStateFlow()

    private val _cart = MutableStateFlow(CartState())
    val cart: StateFlow<CartState> = _cart.asStateFlow()

    private val _ticketPreview = MutableStateFlow<TicketPreviewData?>(null)
    val ticketPreview: StateFlow<TicketPreviewData?> = _ticketPreview.asStateFlow()

    private val _pairedPrinters = MutableStateFlow<List<PairedPrinterDevice>>(emptyList())
    val pairedPrinters: StateFlow<List<PairedPrinterDevice>> = _pairedPrinters.asStateFlow()

    private val _printerStatusMessage = MutableStateFlow("")
    val printerStatusMessage: StateFlow<String> = _printerStatusMessage.asStateFlow()

    private val _isBusy = MutableStateFlow(false)
    val isBusy: StateFlow<Boolean> = _isBusy.asStateFlow()

    private val _messages = MutableSharedFlow<String>(extraBufferCapacity = 16)
    val messages: SharedFlow<String> = _messages.asSharedFlow()

    private val _seedingDone = MutableStateFlow(false)

    private val _authError = MutableStateFlow<String?>(null)
    val authError: StateFlow<String?> = _authError.asStateFlow()

    val activeAccountUiState: StateFlow<UiState<LocalAccountEntity?>> =
        repository.observeActiveAccount()
            .toUiStateFlow("Failed to check account session")

    val hasExistingAccount: StateFlow<Boolean> =
        repository.observeAccountCount()
            .map { it > 0 }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), false)

    private val configObserved: StateFlow<UiState<ObservedData<RestaurantConfig?>>> =
        repository.observeConfig()
            .toUiStateFlow("Failed to load restaurant settings")

    private val categoriesObserved: StateFlow<UiState<ObservedData<List<MenuCategory>>>> =
        repository.observeCategories()
            .toUiStateFlow("Failed to load menu categories")

    private val menuObserved: StateFlow<UiState<ObservedData<List<MenuItem>>>> =
        repository.observeMenuItems()
            .toUiStateFlow("Failed to load menu")

    private val tablesObserved: StateFlow<UiState<ObservedData<List<DiningTable>>>> =
        repository.observeTables()
            .toUiStateFlow("Failed to load tables")

    private val ordersObserved: StateFlow<UiState<ObservedData<List<RestaurantOrder>>>> =
        repository.observeOrders()
            .toUiStateFlow("Failed to load orders")

    private val billsObserved: StateFlow<UiState<ObservedData<List<SettledBill>>>> =
        repository.observeBills()
            .toUiStateFlow("Failed to load sales records")

    val config: StateFlow<RestaurantConfig> = configObserved
        .map { state ->
            when (state) {
                is UiState.Success -> state.data.value ?: RestaurantConfig()
                else -> RestaurantConfig()
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), RestaurantConfig())

    val categories: StateFlow<List<MenuCategory>> = categoriesObserved
        .map { if (it is UiState.Success) it.data.value else emptyList() }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val menuItems: StateFlow<List<MenuItem>> = menuObserved
        .map { if (it is UiState.Success) it.data.value else emptyList() }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val tables: StateFlow<List<DiningTable>> = tablesObserved
        .map { if (it is UiState.Success) it.data.value else emptyList() }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val orders: StateFlow<List<RestaurantOrder>> = ordersObserved
        .map { if (it is UiState.Success) it.data.value else emptyList() }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val bills: StateFlow<List<SettledBill>> = billsObserved
        .map { if (it is UiState.Success) it.data.value else emptyList() }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val isInitialLoading: StateFlow<Boolean> = combine(
        configObserved,
        tablesObserved,
        menuObserved
    ) { c, t, m ->
        c is UiState.Loading || t is UiState.Loading || m is UiState.Loading
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), true)

    val syncStatus: StateFlow<SyncStatus> = networkOnlineFlow
        .map { online ->
            SyncStatus(
                isOnline = online,
                fromCache = false,
                hasPendingWrites = false,
                isLocalOnly = true
            )
        }
        .stateIn(
            viewModelScope,
            SharingStarted.WhileSubscribed(5000L),
            SyncStatus(isOnline = true, fromCache = false, hasPendingWrites = false, isLocalOnly = true)
        )

    init {
        viewModelScope.launch {
            if (!_seedingDone.value) {
                val res = repository.ensureSeeded()
                _seedingDone.value = true
                res.onFailure {
                    emitMessage("Setup note: ${it.localizedMessage ?: "Failed to initialize local database"}")
                }
            }
        }
        refreshPairedPrinters()
    }

    fun clearAuthError() {
        _authError.value = null
    }

    fun signUp(displayName: String, email: String, password: String) {
        if (_isBusy.value) return
        viewModelScope.launch {
            _isBusy.value = true
            _authError.value = null
            try {
                repository.signUpLocalAccount(displayName, email, password)
                    .onSuccess { account ->
                        emitMessage("Welcome, ${account.displayName}!")
                    }
                    .onFailure { err ->
                        _authError.value = err.message ?: "Could not create account."
                    }
            } finally {
                _isBusy.value = false
            }
        }
    }

    fun signIn(email: String, password: String) {
        if (_isBusy.value) return
        viewModelScope.launch {
            _isBusy.value = true
            _authError.value = null
            try {
                repository.signInLocalAccount(email, password)
                    .onSuccess { account ->
                        emitMessage("Signed in as ${account.email}")
                    }
                    .onFailure { err ->
                        _authError.value = err.message ?: "Could not sign in."
                    }
            } finally {
                _isBusy.value = false
            }
        }
    }

    fun signInWithGoogle(profile: GoogleProfile) {
        if (_isBusy.value) return
        viewModelScope.launch {
            _isBusy.value = true
            _authError.value = null
            try {
                repository.signInWithGoogleProfile(profile)
                    .onSuccess { account ->
                        emitMessage("Signed in with Google (${account.email})")
                    }
                    .onFailure { err ->
                        _authError.value = err.message ?: "Could not save Google account."
                    }
            } finally {
                _isBusy.value = false
            }
        }
    }

    fun signOut() {
        viewModelScope.launch {
            repository.signOutAccount()
                .onSuccess {
                    _destination.value = AppDestination.TABLES
                    _authError.value = null
                    emitMessage("Signed out")
                }
                .onFailure { emitMessage("Could not sign out: ${it.localizedMessage ?: "Retry"}") }
        }
    }

    private fun <T> Flow<T>.toUiStateFlow(errorFallback: String): StateFlow<UiState<T>> =
        this.map<T, UiState<T>> { UiState.Success(it) }
            .catch { error ->
                if (error is CancellationException) throw error
                emitMessage(error.message ?: errorFallback)
                emit(UiState.Error(error.message ?: errorFallback))
            }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), UiState.Loading)

    private fun emitMessage(text: String) {
        viewModelScope.launch { _messages.emit(text) }
    }

    fun navigateTo(dest: AppDestination) {
        _destination.value = dest
    }

    fun dismissTicketPreview() {
        _ticketPreview.value = null
    }

    // --- Table & POS Launch Flows ---

    fun openTableInPos(table: DiningTable, guestCount: Long? = null) {
        val activeOrder = if (table.activeOrderId.isNotBlank()) {
            orders.value.firstOrNull { it.id == table.activeOrderId }
        } else {
            null
        }

        if (activeOrder != null) {
            loadOrderIntoCart(activeOrder)
        } else {
            _cart.value = CartState(
                orderType = OrderType.DINE_IN,
                tableId = table.id,
                tableCode = table.code,
                guests = (guestCount ?: table.capacity.coerceAtMost(2L)).coerceAtLeast(1L)
            )
            _destination.value = AppDestination.POS
        }
    }

    fun startNewQuickOrder(
        type: OrderType,
        customerName: String = "",
        customerPhone: String = "",
        externalRef: String = ""
    ) {
        _cart.value = CartState(
            orderType = type,
            customerName = customerName,
            customerPhone = customerPhone,
            externalRef = externalRef
        )
        _destination.value = AppDestination.POS
    }

    fun loadOrderIntoCart(order: RestaurantOrder) {
        val status = OrderStatus.fromRaw(order.status)
        if (status == OrderStatus.SETTLED || status == OrderStatus.CANCELLED) {
            emitMessage("Closed orders cannot be edited.")
            return
        }
        _cart.value = CartState(
            editingOrderId = order.id,
            previousTableId = order.tableId,
            orderNumber = order.orderNumber,
            existingBillNumber = order.billNumber,
            orderType = OrderType.fromRaw(order.orderType),
            tableId = order.tableId,
            tableCode = order.tableCode,
            guests = tables.value.firstOrNull { it.id == order.tableId }?.guests?.coerceAtLeast(1L) ?: 2L,
            customerName = order.customerName,
            customerPhone = order.customerPhone,
            externalRef = order.externalRef,
            items = order.parsedItems(),
            existingKotBatches = order.parsedKotBatches(),
            discountType = DiscountType.fromRaw(order.discountType),
            discountValue = order.discountValue,
            notes = order.notes
        )
        _destination.value = AppDestination.POS
    }

    fun clearCart() {
        _cart.value = CartState(orderType = _cart.value.orderType)
    }

    // --- Cart Mutations ---

    fun setCartOrderType(type: OrderType) {
        _cart.update {
            it.copy(
                orderType = type,
                tableId = if (type == OrderType.DINE_IN) it.tableId else "",
                tableCode = if (type == OrderType.DINE_IN) it.tableCode else ""
            )
        }
    }

    fun setCartCustomerDetails(name: String, phone: String, externalRef: String, notes: String) {
        _cart.update {
            it.copy(
                customerName = name,
                customerPhone = phone,
                externalRef = externalRef,
                notes = notes
            )
        }
    }

    fun setCartDiscount(type: DiscountType, value: Double) {
        val safeVal = when (type) {
            DiscountType.NONE -> 0.0
            DiscountType.PERCENT -> safeFinite(value, 0.0, 100.0)
            DiscountType.FLAT -> safeFinite(value, 0.0, 1000000.0)
        }
        _cart.update { it.copy(discountType = type, discountValue = safeVal) }
    }

    fun addItemToCart(
        item: MenuItem,
        portion: String = "Full",
        modifiers: List<String> = emptyList(),
        note: String = ""
    ) {
        if (!item.available) {
            emitMessage("${item.name} is currently out of stock.")
            return
        }
        val effectivePortion = if (portion == "Half" && item.halfPrice > 0.0) "Half" else "Full"
        val price = if (effectivePortion == "Half") item.halfPrice else item.price
        var limitHit = false
        _cart.update { state ->
            val cleanMods = modifiers.sorted()
            val cleanNote = note.trim()
            val existingIdx = state.items.indexOfFirst {
                it.menuItemId == item.id &&
                    it.portion == effectivePortion &&
                    it.modifiers.sorted() == cleanMods &&
                    it.note.trim() == cleanNote
            }
            val updatedItems = if (existingIdx >= 0) {
                state.items.mapIndexed { idx, line ->
                    if (idx == existingIdx) line.copy(quantity = (line.quantity + 1).coerceAtMost(999)) else line
                }
            } else {
                if (state.items.size >= 100) {
                    limitHit = true
                    return@update state
                }
                state.items + OrderLineItem(
                    lineId = UUID.randomUUID().toString(),
                    menuItemId = item.id,
                    name = item.name,
                    unitPrice = safeFinite(price, 0.0, 100000.0),
                    quantity = 1,
                    sentToKitchenQty = 0,
                    veg = item.veg,
                    prepStation = item.prepStation,
                    portion = effectivePortion,
                    modifiers = cleanMods,
                    note = cleanNote
                )
            }
            state.copy(items = updatedItems)
        }
        if (limitHit) {
            emitMessage("Maximum 100 distinct items per order reached.")
        }
    }

    fun incrementLine(lineId: String) {
        _cart.update { state ->
            state.copy(
                items = state.items.map {
                    if (it.lineId == lineId) it.copy(quantity = (it.quantity + 1).coerceAtMost(999)) else it
                }
            )
        }
    }

    fun decrementLine(lineId: String) {
        var blockedMessage: String? = null
        _cart.update { state ->
            val updated = state.items.mapNotNull { line ->
                if (line.lineId != lineId) {
                    line
                } else {
                    val minQty = line.sentToKitchenQty
                    val nextQty = line.quantity - 1
                    when {
                        nextQty < minQty -> {
                            blockedMessage = "Already sent to kitchen. Note change in order note or reduce unsent qty."
                            line
                        }
                        nextQty <= 0 -> null
                        else -> line.copy(quantity = nextQty)
                    }
                }
            }
            state.copy(items = updated)
        }
        blockedMessage?.let(::emitMessage)
    }

    fun removeUnsentLine(lineId: String) {
        var blockedMessage: String? = null
        _cart.update { state ->
            val target = state.items.firstOrNull { it.lineId == lineId } ?: return@update state
            if (target.sentToKitchenQty > 0) {
                blockedMessage = "Sent items stay on KOT history."
                state
            } else {
                state.copy(items = state.items.filterNot { it.lineId == lineId })
            }
        }
        blockedMessage?.let(::emitMessage)
    }

    // --- KOT, Bill Preview & Printing ---

    fun sendKot(openPreviewAfter: Boolean = true) {
        if (_isBusy.value) return
        val currentCart = _cart.value
        val cfg = config.value
        if (currentCart.items.isEmpty()) {
            emitMessage("Add dishes before sending a KOT.")
            return
        }
        val deltaLines = currentCart.items.filter { it.unsentQty > 0 }
        if (deltaLines.isEmpty()) {
            emitMessage("All items already sent to kitchen. Open Orders to reprint KOT.")
            return
        }
        if (currentCart.existingKotBatches.size >= 50) {
            emitMessage("This order reached the 50 KOT batch limit. Settle it to start a new order.")
            return
        }

        viewModelScope.launch {
            _isBusy.value = true
            try {
                val isNewOrder = currentCart.editingOrderId == null
                val orderNo = currentCart.orderNumber ?: cfg.nextOrderSeq
                val kotNo = cfg.nextKotSeq

                val newBatch = KotBatch(
                    kotNumber = kotNo,
                    printedAtMillis = System.currentTimeMillis(),
                    lines = deltaLines.map { "${it.unsentQty}x ${it.name}" + if (it.portion == "Half") " (H)" else "" }
                )
                val updatedItems = currentCart.items.map { it.copy(sentToKitchenQty = it.quantity) }
                val updatedBatches = (currentCart.existingKotBatches + newBatch).take(50)

                val ticket = EscPosFormatter.formatKot(
                    kotNumber = kotNo,
                    orderNumber = orderNo,
                    orderType = currentCart.orderType,
                    tableCode = currentCart.tableCode,
                    customerName = currentCart.customerName,
                    externalRef = currentCart.externalRef,
                    deltaItems = deltaLines,
                    config = cfg,
                    orderNotes = currentCart.notes
                )

                val result = repository.saveOrUpdateOrder(
                    existingOrderId = currentCart.editingOrderId,
                    previousTableId = currentCart.previousTableId,
                    orderNumber = orderNo,
                    orderType = currentCart.orderType,
                    tableId = currentCart.tableId,
                    tableCode = currentCart.tableCode,
                    guests = currentCart.guests,
                    customerName = currentCart.customerName,
                    customerPhone = currentCart.customerPhone,
                    externalRef = currentCart.externalRef,
                    items = updatedItems,
                    kotBatches = updatedBatches,
                    status = OrderStatus.PREPARING,
                    discountType = currentCart.discountType,
                    discountValue = currentCart.discountValue,
                    notes = currentCart.notes,
                    config = cfg,
                    incrementOrderSeq = isNewOrder,
                    incrementKotSeq = true
                )

                result.onSuccess { savedOrderId ->
                    val newTableId = if (currentCart.orderType == OrderType.DINE_IN) currentCart.tableId else ""
                    _cart.update {
                        it.copy(
                            editingOrderId = savedOrderId,
                            previousTableId = newTableId,
                            orderNumber = orderNo,
                            items = updatedItems,
                            existingKotBatches = updatedBatches
                        )
                    }
                    val printerAddr = kotPrinterAddress(cfg)
                    val printOutcome = if (printerAddr.isNotBlank()) {
                        printerManager.sendBytes(printerAddr, ticket.escPosBytes, cfg.printCopies.toInt(), "KOT #$kotNo")
                    } else {
                        PrintResult.NoPrinterSelected("KOT #$kotNo saved. Select a Bluetooth printer in Settings to auto-print.")
                    }
                    val statusNote = printResultMessage(printOutcome)
                    emitMessage(statusNote)
                    if (openPreviewAfter) {
                        _ticketPreview.value = TicketPreviewData(
                            title = "KOT #$kotNo",
                            subtitle = if (currentCart.tableCode.isNotBlank()) "Table ${currentCart.tableCode} • Ord #$orderNo" else "${currentCart.orderType.label} • Ord #$orderNo",
                            formatted = ticket,
                            printerAddress = printerAddr,
                            copies = cfg.printCopies.toInt(),
                            statusNote = statusNote
                        )
                    }
                }.onFailure {
                    emitMessage("Could not save KOT: ${it.localizedMessage ?: "Retry"}")
                }
            } finally {
                _isBusy.value = false
            }
        }
    }

    fun generateBillPreviewFromCart() {
        if (_isBusy.value) return
        val currentCart = _cart.value
        val cfg = config.value
        if (currentCart.items.isEmpty()) {
            emitMessage("Add dishes to generate a bill.")
            return
        }

        viewModelScope.launch {
            _isBusy.value = true
            try {
                val isNewOrder = currentCart.editingOrderId == null
                val orderNo = currentCart.orderNumber ?: cfg.nextOrderSeq

                val saveRes = repository.saveOrUpdateOrder(
                    existingOrderId = currentCart.editingOrderId,
                    previousTableId = currentCart.previousTableId,
                    orderNumber = orderNo,
                    orderType = currentCart.orderType,
                    tableId = currentCart.tableId,
                    tableCode = currentCart.tableCode,
                    guests = currentCart.guests,
                    customerName = currentCart.customerName,
                    customerPhone = currentCart.customerPhone,
                    externalRef = currentCart.externalRef,
                    items = currentCart.items,
                    kotBatches = currentCart.existingKotBatches,
                    status = OrderStatus.BILLED,
                    discountType = currentCart.discountType,
                    discountValue = currentCart.discountValue,
                    notes = currentCart.notes,
                    config = cfg,
                    incrementOrderSeq = isNewOrder
                )

                saveRes.onSuccess { savedId ->
                    val newTableId = if (currentCart.orderType == OrderType.DINE_IN) currentCart.tableId else ""
                    _cart.update {
                        it.copy(
                            editingOrderId = savedId,
                            previousTableId = newTableId,
                            orderNumber = orderNo
                        )
                    }
                    val calc = OrderCalculator.calculate(
                        currentCart.items,
                        currentCart.orderType,
                        currentCart.discountType,
                        currentCart.discountValue,
                        cfg
                    )
                    val displayBillNo = currentCart.existingBillNumber.ifBlank { "CH-${cfg.nextBillSeq}" }
                    val tempOrder = RestaurantOrder(
                        id = savedId,
                        orderNumber = orderNo,
                        orderType = currentCart.orderType.name,
                        status = OrderStatus.BILLED.name,
                        tableId = newTableId,
                        tableCode = if (currentCart.orderType == OrderType.DINE_IN) currentCart.tableCode else "",
                        customerName = currentCart.customerName,
                        customerPhone = currentCart.customerPhone,
                        externalRef = currentCart.externalRef,
                        items = currentCart.items.map { it.toMap() },
                        kotBatches = currentCart.existingKotBatches.map { it.toMap() },
                        discountType = currentCart.discountType.name,
                        discountValue = currentCart.discountValue,
                        gstRateApplied = cfg.gstRatePercent,
                        packingChargeApplied = calc.packingCharge,
                        serviceChargeApplied = calc.serviceCharge,
                        subtotal = calc.subtotal,
                        discountAmount = calc.discountAmount,
                        taxableAmount = calc.taxableAmount,
                        cgstAmount = calc.cgstAmount,
                        sgstAmount = calc.sgstAmount,
                        roundOffAmount = calc.roundOffAmount,
                        grandTotal = calc.grandTotal,
                        notes = currentCart.notes,
                        billNumber = displayBillNo,
                        createdAt = orders.value.firstOrNull { it.id == savedId }?.createdAt
                    )
                    val ticket = EscPosFormatter.formatBillFromOrder(tempOrder, cfg)
                    _ticketPreview.value = TicketPreviewData(
                        title = "GST Bill Preview",
                        subtitle = "Bill $displayBillNo • Ord #$orderNo",
                        formatted = ticket,
                        printerAddress = billPrinterAddress(cfg),
                        copies = cfg.printCopies.toInt()
                    )
                }.onFailure {
                    emitMessage("Could not generate bill: ${it.localizedMessage ?: "Retry"}")
                }
            } finally {
                _isBusy.value = false
            }
        }
    }

    fun previewOrderBill(order: RestaurantOrder) {
        val cfg = config.value
        val ticket = EscPosFormatter.formatBillFromOrder(
            order,
            cfg,
            paymentModeLabel = if (order.status == OrderStatus.SETTLED.name) "PAID" else "UNPAID",
            billNumberOverride = order.billNumber.ifBlank { "CH-${cfg.nextBillSeq}" }
        )
        _ticketPreview.value = TicketPreviewData(
            title = "Bill Preview",
            subtitle = "Order #${order.orderNumber}",
            formatted = ticket,
            printerAddress = billPrinterAddress(cfg),
            copies = cfg.printCopies.toInt()
        )
    }

    fun reprintOrderKot(order: RestaurantOrder) {
        val cfg = config.value
        val kotNo = order.parsedKotBatches().lastOrNull()?.kotNumber ?: 1L
        val ticket = EscPosFormatter.formatKot(
            kotNumber = kotNo,
            orderNumber = order.orderNumber,
            orderType = OrderType.fromRaw(order.orderType),
            tableCode = order.tableCode,
            customerName = order.customerName,
            externalRef = order.externalRef,
            deltaItems = order.parsedItems(),
            config = cfg,
            isReprint = true,
            orderNotes = order.notes
        )
        _ticketPreview.value = TicketPreviewData(
            title = "Full Order KOT (#$kotNo)",
            subtitle = "Reprint • Order #${order.orderNumber}",
            formatted = ticket,
            printerAddress = kotPrinterAddress(cfg),
            copies = cfg.printCopies.toInt()
        )
    }

    fun previewSettledBill(bill: SettledBill) {
        val cfg = config.value
        val ticket = EscPosFormatter.formatSettledBill(bill, cfg)
        _ticketPreview.value = TicketPreviewData(
            title = "Invoice ${bill.billNumber}",
            subtitle = if (bill.status == "VOID") "VOIDED" else "Paid via ${bill.paymentMode}",
            formatted = ticket,
            printerAddress = billPrinterAddress(cfg),
            copies = cfg.printCopies.toInt()
        )
    }

    fun previewDailySalesSummary(
        title: String,
        billCount: Int,
        grossSales: Double,
        discounts: Double,
        cgst: Double,
        sgst: Double,
        netSales: Double,
        cashTotal: Double,
        upiTotal: Double,
        cardTotal: Double
    ) {
        val cfg = config.value
        val ticket = EscPosFormatter.formatSalesSummary(
            title, billCount, grossSales, discounts, cgst, sgst, netSales,
            cashTotal, upiTotal, cardTotal, cfg
        )
        _ticketPreview.value = TicketPreviewData(
            title = title,
            subtitle = "${cfg.paperWidthMm}mm Sales Report",
            formatted = ticket,
            printerAddress = billPrinterAddress(cfg),
            copies = 1
        )
    }

    fun printCurrentPreview() {
        if (_isBusy.value) return
        val preview = _ticketPreview.value ?: return
        viewModelScope.launch {
            _isBusy.value = true
            try {
                val result = printerManager.sendBytes(
                    preview.printerAddress,
                    preview.formatted.escPosBytes,
                    preview.copies,
                    preview.title
                )
                val msg = printResultMessage(result)
                _ticketPreview.update { it?.copy(statusNote = msg) }
                emitMessage(msg)
            } finally {
                _isBusy.value = false
            }
        }
    }

    private fun printResultMessage(result: PrintResult): String = when (result) {
        is PrintResult.Success -> result.message
        is PrintResult.NoPrinterSelected -> result.message
        is PrintResult.PermissionRequired -> result.message
        is PrintResult.Error -> result.message
    }

    fun testPrintKot() {
        val cfg = config.value
        val sampleItems = listOf(
            OrderLineItem(
                lineId = "t1",
                menuItemId = "m1",
                name = "Paneer Tikka Angara",
                unitPrice = 320.0,
                quantity = 1,
                sentToKitchenQty = 0,
                prepStation = "TANDOOR",
                modifiers = listOf("Extra Mint Chutney"),
                note = "Less Spicy"
            ),
            OrderLineItem(
                lineId = "t2",
                menuItemId = "m2",
                name = "Garlic Naan",
                unitPrice = 85.0,
                quantity = 2,
                sentToKitchenQty = 0,
                prepStation = "TANDOOR"
            )
        )
        val ticket = EscPosFormatter.formatKot(
            kotNumber = 999,
            orderNumber = 100,
            orderType = OrderType.DINE_IN,
            tableCode = "T1",
            customerName = "Test Guest",
            externalRef = "",
            deltaItems = sampleItems,
            config = cfg
        )
        _ticketPreview.value = TicketPreviewData(
            title = "Test KOT",
            subtitle = "${cfg.paperWidthMm}mm Thermal Format",
            formatted = ticket,
            printerAddress = kotPrinterAddress(cfg),
            copies = 1
        )
    }

    fun testPrintBill() {
        val cfg = config.value
        val sampleItems = listOf(
            OrderLineItem("b1", "m1", "Chopal Dal Makhani", 340.0, 1, 1, true, "KITCHEN"),
            OrderLineItem("b2", "m2", "Butter Naan", 65.0, 3, 3, true, "TANDOOR")
        )
        val calc = OrderCalculator.calculate(sampleItems, OrderType.DINE_IN, DiscountType.NONE, 0.0, cfg)
        val order = RestaurantOrder(
            orderNumber = 100,
            orderType = OrderType.DINE_IN.name,
            tableCode = "T1",
            items = sampleItems.map { it.toMap() },
            subtotal = calc.subtotal,
            cgstAmount = calc.cgstAmount,
            sgstAmount = calc.sgstAmount,
            roundOffAmount = calc.roundOffAmount,
            grandTotal = calc.grandTotal,
            billNumber = "TEST-001"
        )
        val ticket = EscPosFormatter.formatBillFromOrder(order, cfg, "UPI")
        _ticketPreview.value = TicketPreviewData(
            title = "Test GST Bill",
            subtitle = "${cfg.paperWidthMm}mm Thermal Format",
            formatted = ticket,
            printerAddress = billPrinterAddress(cfg),
            copies = 1
        )
    }

    private fun kotPrinterAddress(cfg: RestaurantConfig): String =
        if (cfg.separatePrinters) cfg.kotPrinterAddress.ifBlank { cfg.billPrinterAddress }
        else cfg.billPrinterAddress.ifBlank { cfg.kotPrinterAddress }

    private fun billPrinterAddress(cfg: RestaurantConfig): String =
        cfg.billPrinterAddress.ifBlank { cfg.kotPrinterAddress }

    // --- Order Settlement & Status ---

    fun settleCartOrder(
        paymentMode: PaymentMode,
        cashPaid: Double,
        upiPaid: Double,
        cardPaid: Double
    ) {
        if (_isBusy.value) return
        val currentCart = _cart.value
        val cfg = config.value
        if (currentCart.items.isEmpty()) {
            emitMessage("Cart is empty.")
            return
        }
        viewModelScope.launch {
            _isBusy.value = true
            try {
                val isNewOrder = currentCart.editingOrderId == null
                val orderNo = currentCart.orderNumber ?: cfg.nextOrderSeq

                val savedIdRes = repository.saveOrUpdateOrder(
                    existingOrderId = currentCart.editingOrderId,
                    previousTableId = currentCart.previousTableId,
                    orderNumber = orderNo,
                    orderType = currentCart.orderType,
                    tableId = currentCart.tableId,
                    tableCode = currentCart.tableCode,
                    guests = currentCart.guests,
                    customerName = currentCart.customerName,
                    customerPhone = currentCart.customerPhone,
                    externalRef = currentCart.externalRef,
                    items = currentCart.items,
                    kotBatches = currentCart.existingKotBatches,
                    status = OrderStatus.BILLED,
                    discountType = currentCart.discountType,
                    discountValue = currentCart.discountValue,
                    notes = currentCart.notes,
                    config = cfg,
                    incrementOrderSeq = isNewOrder
                )

                savedIdRes.onSuccess { savedId ->
                    val calc = OrderCalculator.calculate(
                        currentCart.items,
                        currentCart.orderType,
                        currentCart.discountType,
                        currentCart.discountValue,
                        cfg
                    )
                    val newTableId = if (currentCart.orderType == OrderType.DINE_IN) currentCart.tableId else ""
                    val orderSnapshot = RestaurantOrder(
                        id = savedId,
                        orderNumber = orderNo,
                        orderType = currentCart.orderType.name,
                        status = OrderStatus.BILLED.name,
                        tableId = newTableId,
                        tableCode = if (currentCart.orderType == OrderType.DINE_IN) currentCart.tableCode else "",
                        customerName = currentCart.customerName,
                        customerPhone = currentCart.customerPhone,
                        externalRef = currentCart.externalRef,
                        items = currentCart.items.map { it.toMap() },
                        discountType = currentCart.discountType.name,
                        discountValue = currentCart.discountValue,
                        gstRateApplied = cfg.gstRatePercent,
                        packingChargeApplied = calc.packingCharge,
                        serviceChargeApplied = calc.serviceCharge,
                        subtotal = calc.subtotal,
                        discountAmount = calc.discountAmount,
                        taxableAmount = calc.taxableAmount,
                        cgstAmount = calc.cgstAmount,
                        sgstAmount = calc.sgstAmount,
                        roundOffAmount = calc.roundOffAmount,
                        grandTotal = calc.grandTotal
                    )
                    val finalCash = when (paymentMode) {
                        PaymentMode.CASH -> calc.grandTotal
                        PaymentMode.SPLIT -> safeFinite(cashPaid, 0.0, calc.grandTotal)
                        else -> 0.0
                    }
                    val finalUpi = when (paymentMode) {
                        PaymentMode.UPI -> calc.grandTotal
                        PaymentMode.SPLIT -> safeFinite(upiPaid, 0.0, calc.grandTotal)
                        else -> 0.0
                    }
                    val finalCard = when (paymentMode) {
                        PaymentMode.CARD -> calc.grandTotal
                        PaymentMode.SPLIT -> safeFinite(cardPaid, 0.0, calc.grandTotal)
                        else -> 0.0
                    }
                    val billNo = "CH-${cfg.nextBillSeq}"
                    val settleRes = repository.settleOrder(
                        orderSnapshot, billNo, paymentMode, finalCash, finalUpi, finalCard
                    )
                    settleRes.onSuccess { bill ->
                        _cart.value = CartState(orderType = OrderType.DINE_IN)
                        val ticket = EscPosFormatter.formatSettledBill(bill, cfg)
                        val printerAddr = billPrinterAddress(cfg)
                        val printMsg = if (printerAddr.isNotBlank()) {
                            printResultMessage(
                                printerManager.sendBytes(printerAddr, ticket.escPosBytes, cfg.printCopies.toInt(), bill.billNumber)
                            )
                        } else {
                            "Payment recorded & table freed. Select a printer in Settings to auto-print."
                        }
                        _ticketPreview.value = TicketPreviewData(
                            title = "Settled • ${bill.billNumber}",
                            subtitle = "Paid via ${paymentMode.label}",
                            formatted = ticket,
                            printerAddress = printerAddr,
                            copies = cfg.printCopies.toInt(),
                            statusNote = printMsg
                        )
                        emitMessage("Bill $billNo settled! $printMsg")
                        _destination.value = AppDestination.TABLES
                    }.onFailure {
                        emitMessage("Settlement failed: ${it.localizedMessage ?: "Retry"}")
                    }
                }.onFailure {
                    emitMessage("Could not save order before settling.")
                }
            } finally {
                _isBusy.value = false
            }
        }
    }

    fun settleExistingOrder(
        order: RestaurantOrder,
        paymentMode: PaymentMode,
        cashPaid: Double,
        upiPaid: Double,
        cardPaid: Double
    ) {
        if (_isBusy.value) return
        val status = OrderStatus.fromRaw(order.status)
        if (status == OrderStatus.SETTLED || status == OrderStatus.CANCELLED) {
            emitMessage("Order #${order.orderNumber} is already closed.")
            return
        }
        val cfg = config.value
        viewModelScope.launch {
            _isBusy.value = true
            try {
                val billNo = "CH-${cfg.nextBillSeq}"
                val finalCash = if (paymentMode == PaymentMode.CASH) order.grandTotal else if (paymentMode == PaymentMode.SPLIT) cashPaid else 0.0
                val finalUpi = if (paymentMode == PaymentMode.UPI) order.grandTotal else if (paymentMode == PaymentMode.SPLIT) upiPaid else 0.0
                val finalCard = if (paymentMode == PaymentMode.CARD) order.grandTotal else if (paymentMode == PaymentMode.SPLIT) cardPaid else 0.0
                val res = repository.settleOrder(order, billNo, paymentMode, finalCash, finalUpi, finalCard)
                res.onSuccess { bill ->
                    if (_cart.value.editingOrderId == order.id) {
                        _cart.value = CartState(orderType = OrderType.DINE_IN)
                    }
                    val ticket = EscPosFormatter.formatSettledBill(bill, cfg)
                    val printerAddr = billPrinterAddress(cfg)
                    val printMsg = if (printerAddr.isNotBlank()) {
                        printResultMessage(
                            printerManager.sendBytes(printerAddr, ticket.escPosBytes, cfg.printCopies.toInt(), bill.billNumber)
                        )
                    } else {
                        "Order settled. Select a printer in Settings to auto-print."
                    }
                    _ticketPreview.value = TicketPreviewData(
                        title = "Settled • ${bill.billNumber}",
                        subtitle = "Paid via ${paymentMode.label}",
                        formatted = ticket,
                        printerAddress = printerAddr,
                        copies = cfg.printCopies.toInt(),
                        statusNote = printMsg
                    )
                    emitMessage("Bill $billNo settled!")
                }.onFailure {
                    emitMessage("Settlement failed: ${it.localizedMessage ?: "Retry"}")
                }
            } finally {
                _isBusy.value = false
            }
        }
    }

    fun updateOrderStatus(order: RestaurantOrder, status: OrderStatus) {
        viewModelScope.launch {
            repository.updateOrderStatus(order.id, status, order.tableId)
                .onSuccess { emitMessage("Order #${order.orderNumber} marked ${status.label}") }
                .onFailure { emitMessage("Update failed: ${it.localizedMessage ?: ""}") }
        }
    }

    fun voidBill(bill: SettledBill, reason: String) {
        viewModelScope.launch {
            repository.voidBill(bill.id, reason)
                .onSuccess { emitMessage("${bill.billNumber} marked as VOID") }
                .onFailure { emitMessage("Could not void bill: ${it.localizedMessage ?: ""}") }
        }
    }

    // --- Table Operations ---

    fun toggleTableReservation(table: DiningTable) {
        val nextReserved = table.status != "RESERVED"
        viewModelScope.launch {
            repository.setTableReserved(table.id, nextReserved)
                .onSuccess {
                    emitMessage(if (nextReserved) "${table.code} marked Reserved" else "${table.code} now Available")
                }
                .onFailure { emitMessage("Failed: ${it.localizedMessage ?: ""}") }
        }
    }

    fun transferTable(sourceTable: DiningTable, targetTable: DiningTable) {
        viewModelScope.launch {
            repository.transferTableOrder(sourceTable, targetTable)
                .onSuccess {
                    if (_cart.value.editingOrderId == sourceTable.activeOrderId) {
                        _cart.update {
                            it.copy(
                                previousTableId = targetTable.id,
                                tableId = targetTable.id,
                                tableCode = targetTable.code
                            )
                        }
                    }
                    emitMessage("Moved order from ${sourceTable.code} to ${targetTable.code}")
                }
                .onFailure { emitMessage("Transfer failed: ${it.localizedMessage ?: ""}") }
        }
    }

    fun mergeTables(sourceTable: DiningTable, targetTable: DiningTable) {
        if (sourceTable.id == targetTable.id) {
            emitMessage("Select a different table to merge.")
            return
        }
        val srcOrder = orders.value.firstOrNull {
            it.id == sourceTable.activeOrderId &&
                it.status != OrderStatus.SETTLED.name &&
                it.status != OrderStatus.CANCELLED.name
        }
        val tgtOrder = orders.value.firstOrNull {
            it.id == targetTable.activeOrderId &&
                it.status != OrderStatus.SETTLED.name &&
                it.status != OrderStatus.CANCELLED.name
        }
        if (srcOrder == null || tgtOrder == null) {
            emitMessage("Both tables need active orders to merge.")
            return
        }
        viewModelScope.launch {
            repository.mergeTableOrders(sourceTable, targetTable, srcOrder, tgtOrder, config.value)
                .onSuccess {
                    val openId = _cart.value.editingOrderId
                    if (openId == srcOrder.id || openId == tgtOrder.id) {
                        _cart.value = CartState(orderType = OrderType.DINE_IN)
                    }
                    emitMessage("Merged ${sourceTable.code} into ${targetTable.code}")
                }
                .onFailure { emitMessage("Merge failed: ${it.localizedMessage ?: ""}") }
        }
    }

    // --- Settings CRUD ---

    fun updateConfig(updates: Map<String, Any>, toast: String? = "Settings saved") {
        viewModelScope.launch {
            repository.updateConfigFields(updates)
                .onSuccess { if (toast != null) emitMessage(toast) }
                .onFailure { emitMessage("Save failed: ${it.localizedMessage ?: "Try again"}") }
        }
    }

    fun saveCategory(existingId: String?, name: String, prepStation: String, sortOrder: Long) {
        viewModelScope.launch {
            repository.saveCategory(existingId, name, prepStation, sortOrder)
                .onSuccess { emitMessage("Category saved") }
                .onFailure { emitMessage("Error: ${it.localizedMessage ?: ""}") }
        }
    }

    fun deleteCategory(categoryId: String) {
        viewModelScope.launch {
            repository.deleteCategory(categoryId)
                .onSuccess { emitMessage("Category removed") }
                .onFailure { emitMessage("Error: ${it.localizedMessage ?: ""}") }
        }
    }

    fun saveMenuItem(
        existingId: String?,
        name: String,
        categoryId: String,
        description: String,
        price: Double,
        halfPrice: Double,
        veg: Boolean,
        available: Boolean,
        prepStation: String,
        modifiers: List<String>,
        sortOrder: Long
    ) {
        viewModelScope.launch {
            repository.saveMenuItem(
                existingId, name, categoryId, description,
                price, halfPrice, veg, available, prepStation, modifiers, sortOrder
            ).onSuccess { emitMessage("Dish saved") }
                .onFailure { emitMessage("Error: ${it.localizedMessage ?: ""}") }
        }
    }

    fun toggleMenuItemStock(item: MenuItem) {
        viewModelScope.launch {
            repository.toggleItemAvailability(item.id, !item.available)
                .onSuccess {
                    emitMessage(if (!item.available) "${item.name} back in stock" else "${item.name} marked out of stock")
                }
                .onFailure {
                    emitMessage("Could not update stock: ${it.localizedMessage ?: "Retry"}")
                }
        }
    }

    fun deleteMenuItem(itemId: String) {
        viewModelScope.launch {
            repository.deleteMenuItem(itemId)
                .onSuccess { emitMessage("Dish deleted") }
                .onFailure { emitMessage("Error: ${it.localizedMessage ?: ""}") }
        }
    }

    fun reseedDefaultMenu() {
        if (_isBusy.value) return
        viewModelScope.launch {
            _isBusy.value = true
            try {
                repository.reseedDefaultMenu()
                    .onSuccess { emitMessage("Default Chopal North Indian menu restored!") }
                    .onFailure { emitMessage("Restore failed: ${it.localizedMessage ?: ""}") }
            } finally {
                _isBusy.value = false
            }
        }
    }

    fun saveTable(existingId: String?, code: String, name: String, zone: String, capacity: Long) {
        viewModelScope.launch {
            repository.saveTable(existingId, code, name, zone, capacity)
                .onSuccess { emitMessage("Table saved") }
                .onFailure { emitMessage("Error: ${it.localizedMessage ?: ""}") }
        }
    }

    fun deleteTable(tableId: String) {
        viewModelScope.launch {
            repository.deleteTable(tableId)
                .onSuccess { emitMessage("Table deleted") }
                .onFailure { emitMessage("Error: ${it.localizedMessage ?: ""}") }
        }
    }

    // --- Bluetooth Printers ---

    fun requiredBluetoothPermissions(): Array<String> = printerManager.requiredRuntimePermissions()
    fun hasBluetoothPermission(): Boolean = printerManager.hasBluetoothPermission()

    fun refreshPairedPrinters() {
        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) {
                printerManager.listPairedDevices()
            }
            result.onSuccess { devices ->
                _pairedPrinters.value = devices
                _printerStatusMessage.value = if (devices.isEmpty()) {
                    "No paired Bluetooth printers found. Pair your printer in Android Bluetooth settings."
                } else {
                    "Found ${devices.size} paired Bluetooth device(s)."
                }
            }.onFailure { err ->
                _pairedPrinters.value = emptyList()
                _printerStatusMessage.value = err.message ?: "Bluetooth unavailable"
            }
        }
    }
}
