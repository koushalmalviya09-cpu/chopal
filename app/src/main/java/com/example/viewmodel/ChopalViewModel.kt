package com.example.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.firebase.ChopalRepository
import com.example.data.firebase.ObservedData
import com.example.data.firebase.SnapshotMeta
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
import com.example.data.printer.BluetoothPrinterManager
import com.example.data.printer.EscPosFormatter
import com.example.data.printer.FormattedTicket
import com.example.data.printer.PairedPrinterDevice
import com.example.data.printer.PrintResult
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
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
    val orderNumber: Long? = null,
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
    private val repository: ChopalRepository,
    private val printerManager: BluetoothPrinterManager,
    private val currentUserId: String,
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

    private val configObserved: StateFlow<UiState<ObservedData<RestaurantConfig?>>> =
        repository.observeConfig(currentUserId)
            .toUiStateFlow("Failed to load restaurant settings")

    private val categoriesObserved: StateFlow<UiState<ObservedData<List<MenuCategory>>>> =
        repository.observeCategories(currentUserId)
            .toUiStateFlow("Failed to load menu categories")

    private val menuObserved: StateFlow<UiState<ObservedData<List<MenuItem>>>> =
        repository.observeMenuItems(currentUserId)
            .toUiStateFlow("Failed to load menu")

    private val tablesObserved: StateFlow<UiState<ObservedData<List<DiningTable>>>> =
        repository.observeTables(currentUserId)
            .toUiStateFlow("Failed to load tables")

    private val ordersObserved: StateFlow<UiState<ObservedData<List<RestaurantOrder>>>> =
        repository.observeOrders(currentUserId)
            .toUiStateFlow("Failed to load orders")

    private val billsObserved: StateFlow<UiState<ObservedData<List<SettledBill>>>> =
        repository.observeBills(currentUserId)
            .toUiStateFlow("Failed to load sales records")

    val config: StateFlow<RestaurantConfig> = configObserved
        .map { state ->
            when (state) {
                is UiState.Success -> state.data.value ?: RestaurantConfig(userId = currentUserId)
                else -> RestaurantConfig(userId = currentUserId)
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), RestaurantConfig(userId = currentUserId))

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

    val syncStatus: StateFlow<SyncStatus> = combine(
        networkOnlineFlow,
        tablesObserved,
        ordersObserved,
        billsObserved
    ) { online, t, o, b ->
        val metas = listOfNotNull(
            (t as? UiState.Success)?.data?.meta,
            (o as? UiState.Success)?.data?.meta,
            (b as? UiState.Success)?.data?.meta
        )
        SyncStatus(
            isOnline = online,
            fromCache = metas.any { it.fromCache },
            hasPendingWrites = metas.any { it.hasPendingWrites }
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), SyncStatus())

    init {
        viewModelScope.launch {
            if (!_seedingDone.value) {
                val res = repository.ensureSeeded(currentUserId)
                _seedingDone.value = true
                res.onFailure {
                    emitMessage("Sync note: ${it.localizedMessage ?: "Working from local cache"}")
                }
            }
        }
        refreshPairedPrinters()
    }

    private fun <T> Flow<T>.toUiStateFlow(errorFallback: String): StateFlow<UiState<T>> =
        this.map<T, UiState<T>> { UiState.Success(it) }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                val root = firestoreError ?: error
                emitMessage(root.message ?: errorFallback)
                emit(UiState.Error(root.message ?: errorFallback))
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
        _cart.value = CartState(
            editingOrderId = order.id,
            orderNumber = order.orderNumber,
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
        _cart.update { it.copy(discountType = type, discountValue = value.coerceAtLeast(0.0)) }
    }

    fun addItemToCart(
        item: MenuItem,
        portion: String = "Full",
        modifiers: List<String> = emptyList(),
        note: String = ""
    ) {
        val price = if (portion == "Half" && item.halfPrice > 0.0) item.halfPrice else item.price
        _cart.update { state ->
            val cleanMods = modifiers.sorted()
            val cleanNote = note.trim()
            val existingIdx = state.items.indexOfFirst {
                it.menuItemId == item.id &&
                    it.portion == portion &&
                    it.modifiers.sorted() == cleanMods &&
                    it.note.trim() == cleanNote
            }
            val updatedItems = if (existingIdx >= 0) {
                state.items.mapIndexed { idx, line ->
                    if (idx == existingIdx) line.copy(quantity = line.quantity + 1) else line
                }
            } else {
                state.items + OrderLineItem(
                    lineId = UUID.randomUUID().toString().take(8),
                    menuItemId = item.id,
                    name = item.name,
                    unitPrice = price,
                    quantity = 1,
                    sentToKitchenQty = 0,
                    veg = item.veg,
                    prepStation = item.prepStation,
                    portion = portion,
                    modifiers = cleanMods,
                    note = cleanNote
                )
            }
            state.copy(items = updatedItems)
        }
    }

    fun incrementLine(lineId: String) {
        _cart.update { state ->
            state.copy(
                items = state.items.map { if (it.lineId == lineId) it.copy(quantity = it.quantity + 1) else it }
            )
        }
    }

    fun decrementLine(lineId: String) {
        _cart.update { state ->
            val updated = state.items.mapNotNull { line ->
                if (line.lineId != lineId) {
                    line
                } else {
                    val minQty = line.sentToKitchenQty
                    val nextQty = line.quantity - 1
                    when {
                        nextQty < minQty -> {
                            emitMessage("Already sent to kitchen. Void via order note or reduce unsent qty.")
                            line
                        }
                        nextQty <= 0 -> null
                        else -> line.copy(quantity = nextQty)
                    }
                }
            }
            state.copy(items = updated)
        }
    }

    fun removeUnsentLine(lineId: String) {
        _cart.update { state ->
            val target = state.items.firstOrNull { it.lineId == lineId } ?: return@update state
            if (target.sentToKitchenQty > 0) {
                emitMessage("Sent items stay on KOT history.")
                state
            } else {
                state.copy(items = state.items.filterNot { it.lineId == lineId })
            }
        }
    }

    // --- KOT, Bill Preview & Printing ---

    fun sendKot(openPreviewAfter: Boolean = true) {
        val currentCart = _cart.value
        val cfg = config.value
        if (currentCart.items.isEmpty()) {
            emitMessage("Add dishes before sending a KOT.")
            return
        }
        val deltaLines = currentCart.items.filter { it.unsentQty > 0 }
        if (deltaLines.isEmpty()) {
            emitMessage("All items already sent to kitchen. Tap Print Last KOT to reprint.")
            return
        }

        viewModelScope.launch {
            _isBusy.value = true
            val isNewOrder = currentCart.editingOrderId == null
            val orderNo = currentCart.orderNumber ?: cfg.nextOrderSeq
            val kotNo = cfg.nextKotSeq

            val newBatch = KotBatch(
                kotNumber = kotNo,
                printedAtMillis = System.currentTimeMillis(),
                lines = deltaLines.map { "${it.unsentQty}x ${it.name}" + if (it.portion == "Half") " (H)" else "" }
            )
            val updatedItems = currentCart.items.map { it.copy(sentToKitchenQty = it.quantity) }
            val updatedBatches = currentCart.existingKotBatches + newBatch

            val ticket = EscPosFormatter.formatKot(
                kotNumber = kotNo,
                orderNumber = orderNo,
                orderType = currentCart.orderType,
                tableCode = currentCart.tableCode,
                customerName = currentCart.customerName,
                externalRef = currentCart.externalRef,
                deltaItems = deltaLines,
                config = cfg
            )

            val result = repository.saveOrUpdateOrder(
                userId = currentUserId,
                existingOrderId = currentCart.editingOrderId,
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
                incrementOrderSeq = isNewOrder
            )

            result.onSuccess { savedOrderId ->
                repository.advanceKotSequence(currentUserId)
                _cart.update {
                    it.copy(
                        editingOrderId = savedOrderId,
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
                val statusNote = when (printOutcome) {
                    is PrintResult.Success -> printOutcome.message
                    is PrintResult.NoPrinterSelected -> printOutcome.message
                    is PrintResult.PermissionRequired -> printOutcome.message
                    is PrintResult.Error -> printOutcome.message
                }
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
            _isBusy.value = false
        }
    }

    fun generateBillPreviewFromCart() {
        val currentCart = _cart.value
        val cfg = config.value
        if (currentCart.items.isEmpty()) {
            emitMessage("Add dishes to generate a bill.")
            return
        }

        viewModelScope.launch {
            _isBusy.value = true
            val isNewOrder = currentCart.editingOrderId == null
            val orderNo = currentCart.orderNumber ?: cfg.nextOrderSeq

            val saveRes = repository.saveOrUpdateOrder(
                userId = currentUserId,
                existingOrderId = currentCart.editingOrderId,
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
                _cart.update { it.copy(editingOrderId = savedId, orderNumber = orderNo) }
                val calc = OrderCalculator.calculate(
                    currentCart.items,
                    currentCart.orderType,
                    currentCart.discountType,
                    currentCart.discountValue,
                    cfg
                )
                val tempOrder = RestaurantOrder(
                    id = savedId,
                    orderNumber = orderNo,
                    orderType = currentCart.orderType.name,
                    status = OrderStatus.BILLED.name,
                    tableId = currentCart.tableId,
                    tableCode = currentCart.tableCode,
                    customerName = currentCart.customerName,
                    customerPhone = currentCart.customerPhone,
                    externalRef = currentCart.externalRef,
                    items = currentCart.items.map { it.toMap() },
                    discountType = currentCart.discountType.name,
                    discountValue = currentCart.discountValue,
                    packingChargeApplied = calc.packingCharge,
                    serviceChargeApplied = calc.serviceCharge,
                    subtotal = calc.subtotal,
                    discountAmount = calc.discountAmount,
                    taxableAmount = calc.taxableAmount,
                    cgstAmount = calc.cgstAmount,
                    sgstAmount = calc.sgstAmount,
                    roundOffAmount = calc.roundOffAmount,
                    grandTotal = calc.grandTotal,
                    billNumber = "CH-${cfg.nextBillSeq}"
                )
                val ticket = EscPosFormatter.formatBillFromOrder(tempOrder, cfg)
                _ticketPreview.value = TicketPreviewData(
                    title = "GST Bill Preview",
                    subtitle = "Bill CH-${cfg.nextBillSeq} • Ord #$orderNo",
                    formatted = ticket,
                    printerAddress = billPrinterAddress(cfg),
                    copies = cfg.printCopies.toInt()
                )
            }.onFailure {
                emitMessage("Could not generate bill: ${it.localizedMessage ?: "Retry"}")
            }
            _isBusy.value = false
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
            isReprint = true
        )
        _ticketPreview.value = TicketPreviewData(
            title = "Reprint KOT #$kotNo",
            subtitle = "Order #${order.orderNumber}",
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
        val preview = _ticketPreview.value ?: return
        viewModelScope.launch {
            _isBusy.value = true
            val result = printerManager.sendBytes(
                preview.printerAddress,
                preview.formatted.escPosBytes,
                preview.copies,
                preview.title
            )
            val msg = when (result) {
                is PrintResult.Success -> result.message
                is PrintResult.NoPrinterSelected -> result.message
                is PrintResult.PermissionRequired -> result.message
                is PrintResult.Error -> result.message
            }
            _ticketPreview.update { it?.copy(statusNote = msg) }
            emitMessage(msg)
            _isBusy.value = false
        }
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
        else cfg.kotPrinterAddress.ifBlank { cfg.billPrinterAddress }

    private fun billPrinterAddress(cfg: RestaurantConfig): String =
        cfg.billPrinterAddress.ifBlank { cfg.kotPrinterAddress }

    // --- Order Settlement & Status ---

    fun settleCartOrder(
        paymentMode: PaymentMode,
        cashPaid: Double,
        upiPaid: Double,
        cardPaid: Double
    ) {
        val currentCart = _cart.value
        val cfg = config.value
        if (currentCart.items.isEmpty()) {
            emitMessage("Cart is empty.")
            return
        }
        viewModelScope.launch {
            _isBusy.value = true
            val isNewOrder = currentCart.editingOrderId == null
            val orderNo = currentCart.orderNumber ?: cfg.nextOrderSeq

            val savedIdRes = repository.saveOrUpdateOrder(
                userId = currentUserId,
                existingOrderId = currentCart.editingOrderId,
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
                val orderSnapshot = RestaurantOrder(
                    id = savedId,
                    orderNumber = orderNo,
                    orderType = currentCart.orderType.name,
                    status = OrderStatus.BILLED.name,
                    tableId = currentCart.tableId,
                    tableCode = currentCart.tableCode,
                    customerName = currentCart.customerName,
                    customerPhone = currentCart.customerPhone,
                    externalRef = currentCart.externalRef,
                    items = currentCart.items.map { it.toMap() },
                    discountType = currentCart.discountType.name,
                    discountValue = currentCart.discountValue,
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
                val billNo = "CH-${cfg.nextBillSeq}"
                val settleRes = repository.settleOrder(
                    currentUserId, orderSnapshot, billNo, paymentMode, cashPaid, upiPaid, cardPaid
                )
                settleRes.onSuccess { bill ->
                    _cart.value = CartState(orderType = OrderType.DINE_IN)
                    val ticket = EscPosFormatter.formatSettledBill(bill, cfg)
                    val printerAddr = billPrinterAddress(cfg)
                    if (printerAddr.isNotBlank()) {
                        printerManager.sendBytes(printerAddr, ticket.escPosBytes, cfg.printCopies.toInt(), bill.billNumber)
                    }
                    _ticketPreview.value = TicketPreviewData(
                        title = "Settled • ${bill.billNumber}",
                        subtitle = "Paid via ${paymentMode.label}",
                        formatted = ticket,
                        printerAddress = printerAddr,
                        copies = cfg.printCopies.toInt(),
                        statusNote = "Payment recorded & table freed"
                    )
                    emitMessage("Bill $billNo settled successfully!")
                    _destination.value = AppDestination.TABLES
                }.onFailure {
                    emitMessage("Settlement failed: ${it.localizedMessage ?: "Retry"}")
                }
            }.onFailure {
                emitMessage("Could not save order before settling.")
            }
            _isBusy.value = false
        }
    }

    fun settleExistingOrder(
        order: RestaurantOrder,
        paymentMode: PaymentMode,
        cashPaid: Double,
        upiPaid: Double,
        cardPaid: Double
    ) {
        val cfg = config.value
        viewModelScope.launch {
            _isBusy.value = true
            val billNo = "CH-${cfg.nextBillSeq}"
            val res = repository.settleOrder(currentUserId, order, billNo, paymentMode, cashPaid, upiPaid, cardPaid)
            res.onSuccess { bill ->
                val ticket = EscPosFormatter.formatSettledBill(bill, cfg)
                _ticketPreview.value = TicketPreviewData(
                    title = "Settled • ${bill.billNumber}",
                    subtitle = "Paid via ${paymentMode.label}",
                    formatted = ticket,
                    printerAddress = billPrinterAddress(cfg),
                    copies = cfg.printCopies.toInt(),
                    statusNote = "Order settled"
                )
                emitMessage("Bill $billNo settled!")
            }.onFailure {
                emitMessage("Settlement failed: ${it.localizedMessage ?: "Retry"}")
            }
            _isBusy.value = false
        }
    }

    fun updateOrderStatus(order: RestaurantOrder, status: OrderStatus) {
        viewModelScope.launch {
            repository.updateOrderStatus(currentUserId, order.id, status, order.tableId)
                .onSuccess { emitMessage("Order #${order.orderNumber} marked ${status.label}") }
                .onFailure { emitMessage("Update failed: ${it.localizedMessage ?: ""}") }
        }
    }

    fun voidBill(bill: SettledBill, reason: String) {
        viewModelScope.launch {
            repository.voidBill(currentUserId, bill.id, reason)
                .onSuccess { emitMessage("${bill.billNumber} marked as VOID") }
                .onFailure { emitMessage("Could not void bill: ${it.localizedMessage ?: ""}") }
        }
    }

    // --- Table Operations ---

    fun toggleTableReservation(table: DiningTable) {
        val nextReserved = table.status != "RESERVED"
        viewModelScope.launch {
            repository.setTableReserved(currentUserId, table.id, nextReserved)
                .onSuccess {
                    emitMessage(if (nextReserved) "${table.code} marked Reserved" else "${table.code} now Available")
                }
                .onFailure { emitMessage("Failed: ${it.localizedMessage ?: ""}") }
        }
    }

    fun transferTable(sourceTable: DiningTable, targetTable: DiningTable) {
        viewModelScope.launch {
            repository.transferTableOrder(currentUserId, sourceTable, targetTable)
                .onSuccess { emitMessage("Moved order from ${sourceTable.code} to ${targetTable.code}") }
                .onFailure { emitMessage("Transfer failed: ${it.localizedMessage ?: ""}") }
        }
    }

    fun mergeTables(sourceTable: DiningTable, targetTable: DiningTable) {
        val srcOrder = orders.value.firstOrNull { it.id == sourceTable.activeOrderId }
        val tgtOrder = orders.value.firstOrNull { it.id == targetTable.activeOrderId }
        if (srcOrder == null || tgtOrder == null) {
            emitMessage("Both tables need active orders to merge.")
            return
        }
        viewModelScope.launch {
            repository.mergeTableOrders(currentUserId, sourceTable, targetTable, srcOrder, tgtOrder, config.value)
                .onSuccess { emitMessage("Merged ${sourceTable.code} into ${targetTable.code}") }
                .onFailure { emitMessage("Merge failed: ${it.localizedMessage ?: ""}") }
        }
    }

    // --- Settings CRUD ---

    fun updateConfig(updates: Map<String, Any>, toast: String? = "Settings saved") {
        viewModelScope.launch {
            repository.updateConfigFields(currentUserId, updates)
                .onSuccess { if (toast != null) emitMessage(toast) }
                .onFailure { emitMessage("Save failed: ${it.localizedMessage ?: "Try again"}") }
        }
    }

    fun saveCategory(existingId: String?, name: String, prepStation: String, sortOrder: Long) {
        viewModelScope.launch {
            repository.saveCategory(currentUserId, existingId, name, prepStation, sortOrder)
                .onSuccess { emitMessage("Category saved") }
                .onFailure { emitMessage("Error: ${it.localizedMessage ?: ""}") }
        }
    }

    fun deleteCategory(categoryId: String) {
        viewModelScope.launch {
            repository.deleteCategory(currentUserId, categoryId)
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
                currentUserId, existingId, name, categoryId, description,
                price, halfPrice, veg, available, prepStation, modifiers, sortOrder
            ).onSuccess { emitMessage("Dish saved") }
                .onFailure { emitMessage("Error: ${it.localizedMessage ?: ""}") }
        }
    }

    fun toggleMenuItemStock(item: MenuItem) {
        viewModelScope.launch {
            repository.toggleItemAvailability(currentUserId, item.id, !item.available)
                .onSuccess {
                    emitMessage(if (!item.available) "${item.name} back in stock" else "${item.name} marked out of stock")
                }
        }
    }

    fun deleteMenuItem(itemId: String) {
        viewModelScope.launch {
            repository.deleteMenuItem(currentUserId, itemId)
                .onSuccess { emitMessage("Dish deleted") }
                .onFailure { emitMessage("Error: ${it.localizedMessage ?: ""}") }
        }
    }

    fun reseedDefaultMenu() {
        viewModelScope.launch {
            _isBusy.value = true
            repository.reseedDefaultMenu(currentUserId)
                .onSuccess { emitMessage("Default Chopal North Indian menu restored!") }
                .onFailure { emitMessage("Restore failed: ${it.localizedMessage ?: ""}") }
            _isBusy.value = false
        }
    }

    fun saveTable(existingId: String?, code: String, name: String, zone: String, capacity: Long) {
        viewModelScope.launch {
            repository.saveTable(currentUserId, existingId, code, name, zone, capacity)
                .onSuccess { emitMessage("Table saved") }
                .onFailure { emitMessage("Error: ${it.localizedMessage ?: ""}") }
        }
    }

    fun deleteTable(tableId: String) {
        viewModelScope.launch {
            repository.deleteTable(currentUserId, tableId)
                .onSuccess { emitMessage("Table deleted") }
                .onFailure { emitMessage("Error: ${it.localizedMessage ?: ""}") }
        }
    }

    // --- Bluetooth Printers ---

    fun requiredBluetoothPermissions(): Array<String> = printerManager.requiredRuntimePermissions()
    fun hasBluetoothPermission(): Boolean = printerManager.hasBluetoothPermission()

    fun refreshPairedPrinters() {
        val result = printerManager.listPairedDevices()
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
