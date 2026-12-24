package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.LocalOffer
import androidx.compose.material.icons.rounded.Payments
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Print
import androidx.compose.material.icons.rounded.ReceiptLong
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.ShoppingCart
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.VerticalDivider
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.util.Locale
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.DiscountType
import com.example.data.model.MenuCategory
import com.example.data.model.MenuItem
import com.example.data.model.OrderCalculator
import com.example.data.model.OrderLineItem
import com.example.data.model.OrderType
import com.example.data.model.PaymentMode
import com.example.data.model.RestaurantConfig
import com.example.data.model.formatMoney
import com.example.ui.components.StatusBadge
import com.example.ui.components.VegNonVegDot
import com.example.ui.theme.CharcoalCard
import com.example.ui.theme.CharcoalElevated
import com.example.ui.theme.CharcoalSurface
import com.example.ui.theme.DangerRed
import com.example.ui.theme.InkMuted
import com.example.ui.theme.InkPrimary
import com.example.ui.theme.InkSecondary
import com.example.ui.theme.MonoPriceMedium
import com.example.ui.theme.MonoPriceSmall
import com.example.ui.theme.VegGreen
import com.example.viewmodel.CartState

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PosScreen(
    categories: List<MenuCategory>,
    menuItems: List<MenuItem>,
    cart: CartState,
    config: RestaurantConfig,
    isBusy: Boolean,
    onSetOrderType: (OrderType) -> Unit,
    onSetCustomerDetails: (String, String, String, String) -> Unit,
    onSetDiscount: (DiscountType, Double) -> Unit,
    onAddItem: (MenuItem, String, List<String>, String) -> Unit,
    onIncrementLine: (String) -> Unit,
    onDecrementLine: (String) -> Unit,
    onRemoveLine: (String) -> Unit,
    onClearCart: () -> Unit,
    onSendKot: () -> Unit,
    onGenerateBill: () -> Unit,
    onSettleOrder: (PaymentMode, Double, Double, Double) -> Unit
) {
    var searchQuery by remember { mutableStateOf("") }
    var selectedCategoryId by remember { mutableStateOf("ALL") }
    var vegOnly by remember { mutableStateOf(false) }

    var customizingItem by remember { mutableStateOf<MenuItem?>(null) }
    var showCartSheet by remember { mutableStateOf(false) }
    var showDiscountDialog by remember { mutableStateOf(false) }
    var showCustomerDialog by remember { mutableStateOf(false) }
    var showSettleDialog by remember { mutableStateOf(false) }

    LaunchedEffect(categories) {
        if (selectedCategoryId != "ALL" && categories.none { it.id == selectedCategoryId }) {
            selectedCategoryId = "ALL"
        }
    }

    val vegFilteredCount = remember(menuItems, vegOnly) {
        if (vegOnly) menuItems.count { it.veg } else menuItems.size
    }

    val filteredItems = remember(menuItems, selectedCategoryId, vegOnly, searchQuery) {
        menuItems.filter { item ->
            val catMatch = selectedCategoryId == "ALL" || item.categoryId == selectedCategoryId
            val vegMatch = !vegOnly || item.veg
            val queryMatch = searchQuery.isBlank() ||
                item.name.contains(searchQuery, ignoreCase = true) ||
                item.description.contains(searchQuery, ignoreCase = true)
            catMatch && vegMatch && queryMatch
        }
    }

    val calculation = remember(cart.items, cart.orderType, cart.discountType, cart.discountValue, config) {
        OrderCalculator.calculate(cart.items, cart.orderType, cart.discountType, cart.discountValue, config)
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val isWide = maxWidth >= 760.dp

        Row(modifier = Modifier.fillMaxSize()) {
            // Left / Full Menu Catalog Pane
            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
            ) {
                // Active Order Context Bar
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 14.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (cart.tableCode.isNotBlank()) {
                        StatusBadge(
                            label = "Table ${cart.tableCode} • ${cart.guests}G",
                            textColor = MaterialTheme.colorScheme.primary,
                            backgroundColor = MaterialTheme.colorScheme.primaryContainer
                        )
                    }
                    OrderType.entries.forEach { type ->
                        FilterChip(
                            selected = cart.orderType == type,
                            onClick = { onSetOrderType(type) },
                            label = { Text(type.shortLabel) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                selectedLabelColor = MaterialTheme.colorScheme.primary
                            )
                        )
                    }
                }

                // Search + Veg Filter
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        placeholder = { Text("Search dishes...") },
                        leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                        trailingIcon = {
                            if (searchQuery.isNotEmpty()) {
                                IconButton(onClick = { searchQuery = "" }) {
                                    Icon(Icons.Rounded.Close, contentDescription = "Clear search")
                                }
                            }
                        },
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("pos_search_input")
                    )
                    FilterChip(
                        selected = vegOnly,
                        onClick = { vegOnly = !vegOnly },
                        label = {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                VegNonVegDot(veg = true)
                                Spacer(Modifier.width(5.dp))
                                Text("Veg")
                            }
                        },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = VegGreen.copy(alpha = 0.2f),
                            selectedLabelColor = VegGreen
                        )
                    )
                }

                // Category Chips
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 14.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilterChip(
                        selected = selectedCategoryId == "ALL",
                        onClick = { selectedCategoryId = "ALL" },
                        label = { Text("All ($vegFilteredCount)") },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                            selectedLabelColor = MaterialTheme.colorScheme.primary
                        )
                    )
                    categories.forEach { cat ->
                        FilterChip(
                            selected = selectedCategoryId == cat.id,
                            onClick = { selectedCategoryId = cat.id },
                            label = { Text(cat.name, maxLines = 1) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                selectedLabelColor = MaterialTheme.colorScheme.primary
                            )
                        )
                    }
                }

                // Dish Grid
                val minWidth = if (config.gridDensity == "COMPACT") 148.dp else 170.dp
                if (filteredItems.isEmpty()) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f)
                            .padding(24.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                Icons.Rounded.Search,
                                contentDescription = null,
                                tint = InkMuted,
                                modifier = Modifier.size(40.dp)
                            )
                            Text("No dishes match your filters", style = MaterialTheme.typography.titleMedium, color = InkPrimary)
                            if (searchQuery.isNotBlank() || vegOnly || selectedCategoryId != "ALL") {
                                OutlinedButton(
                                    onClick = {
                                        searchQuery = ""
                                        vegOnly = false
                                        selectedCategoryId = "ALL"
                                    },
                                    modifier = Modifier.height(48.dp)
                                ) {
                                    Text("Reset Filters")
                                }
                            }
                        }
                    }
                } else {
                    LazyVerticalGrid(
                        columns = GridCells.Adaptive(minSize = minWidth),
                        contentPadding = PaddingValues(
                            start = 14.dp,
                            end = 14.dp,
                            top = 2.dp,
                            bottom = if (!isWide && cart.totalItemCount > 0) 88.dp else 20.dp
                        ),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f)
                    ) {
                        items(filteredItems, key = { it.id }) { item ->
                            val qtyInCart = cart.items.filter { it.menuItemId == item.id }.sumOf { it.quantity }
                            MenuDishCard(
                                item = item,
                                qtyInCart = qtyInCart,
                                currency = config.currencySymbol,
                                onQuickAdd = {
                                    if (item.available) onAddItem(item, "Full", emptyList(), "")
                                },
                                onCustomize = {
                                    if (item.available) customizingItem = item
                                }
                            )
                        }
                    }
                }
            }

            // Wide Tablet Right Cart Rail
            if (isWide) {
                VerticalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                CartPanelContent(
                    cart = cart,
                    config = config,
                    subtotal = calculation.subtotal,
                    discountAmount = calculation.discountAmount,
                    serviceCharge = calculation.serviceCharge,
                    packingCharge = calculation.packingCharge,
                    cgst = calculation.cgstAmount,
                    sgst = calculation.sgstAmount,
                    roundOff = calculation.roundOffAmount,
                    grandTotal = calculation.grandTotal,
                    isBusy = isBusy,
                    onIncrement = onIncrementLine,
                    onDecrement = onDecrementLine,
                    onRemove = onRemoveLine,
                    onClear = onClearCart,
                    onOpenDiscount = { showDiscountDialog = true },
                    onOpenCustomer = { showCustomerDialog = true },
                    onSendKot = onSendKot,
                    onGenerateBill = onGenerateBill,
                    onOpenSettle = { showSettleDialog = true },
                    modifier = Modifier
                        .width(340.dp)
                        .fillMaxHeight()
                )
            }
        }

        // Phone Floating Cart Summary Bar
        if (!isWide && cart.totalItemCount > 0) {
            Surface(
                color = MaterialTheme.colorScheme.primary,
                shape = RoundedCornerShape(16.dp),
                shadowElevation = 8.dp,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 12.dp)
                    .height(58.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .clickable { showCartSheet = true }
                    .testTag("pos_cart_summary_bar")
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            Icons.Rounded.ShoppingCart,
                            contentDescription = "Cart",
                            tint = MaterialTheme.colorScheme.onPrimary,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                        Column {
                            Text(
                                "${cart.totalItemCount} item(s)" + if (cart.pendingKotCount > 0) " • ${cart.pendingKotCount} unsent" else "",
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onPrimary
                            )
                            Text(
                                if (cart.tableCode.isNotBlank()) "Table ${cart.tableCode} • Tap to KOT/Bill" else "${cart.orderType.label} • Tap to KOT/Bill",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.85f)
                            )
                        }
                    }
                    Text(
                        formatMoney(calculation.grandTotal, config.currencySymbol),
                        style = MonoPriceMedium,
                        color = MaterialTheme.colorScheme.onPrimary,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    }

    // Phone Cart Bottom Sheet
    if (showCartSheet) {
        ModalBottomSheet(
            onDismissRequest = { showCartSheet = false },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = CharcoalSurface
        ) {
            CartPanelContent(
                cart = cart,
                config = config,
                subtotal = calculation.subtotal,
                discountAmount = calculation.discountAmount,
                serviceCharge = calculation.serviceCharge,
                packingCharge = calculation.packingCharge,
                cgst = calculation.cgstAmount,
                sgst = calculation.sgstAmount,
                roundOff = calculation.roundOffAmount,
                grandTotal = calculation.grandTotal,
                isBusy = isBusy,
                onIncrement = onIncrementLine,
                onDecrement = onDecrementLine,
                onRemove = onRemoveLine,
                onClear = {
                    onClearCart()
                    showCartSheet = false
                },
                onOpenDiscount = { showDiscountDialog = true },
                onOpenCustomer = { showCustomerDialog = true },
                onSendKot = {
                    onSendKot()
                    showCartSheet = false
                },
                onGenerateBill = {
                    onGenerateBill()
                    showCartSheet = false
                },
                onOpenSettle = {
                    showCartSheet = false
                    showSettleDialog = true
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(540.dp)
            )
        }
    }

    customizingItem?.let { item ->
        CustomizeDishDialog(
            item = item,
            currency = config.currencySymbol,
            onAdd = { portion, mods, note ->
                onAddItem(item, portion, mods, note)
                customizingItem = null
            },
            onDismiss = { customizingItem = null }
        )
    }

    if (showDiscountDialog) {
        DiscountDialog(
            currentType = cart.discountType,
            currentValue = cart.discountValue,
            config = config,
            onApply = onSetDiscount,
            onDismiss = { showDiscountDialog = false }
        )
    }

    if (showCustomerDialog) {
        CustomerDetailsDialog(
            name = cart.customerName,
            phone = cart.customerPhone,
            externalRef = cart.externalRef,
            notes = cart.notes,
            showRefField = cart.orderType == OrderType.WEBSITE || cart.orderType == OrderType.DELIVERY,
            onSave = onSetCustomerDetails,
            onDismiss = { showCustomerDialog = false }
        )
    }

    if (showSettleDialog) {
        SettlePaymentDialog(
            grandTotal = calculation.grandTotal,
            config = config,
            onConfirm = { mode, cash, upi, card ->
                showSettleDialog = false
                onSettleOrder(mode, cash, upi, card)
            },
            onDismiss = { showSettleDialog = false }
        )
    }
}

@Composable
private fun MenuDishCard(
    item: MenuItem,
    qtyInCart: Int,
    currency: String,
    onQuickAdd: () -> Unit,
    onCustomize: () -> Unit
) {
    Surface(
        color = if (item.available) CharcoalCard else CharcoalCard.copy(alpha = 0.55f),
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier
            .fillMaxWidth()
            .border(
                width = if (qtyInCart > 0) 1.5.dp else 1.dp,
                color = if (qtyInCart > 0) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
                shape = RoundedCornerShape(14.dp)
            )
            .clip(RoundedCornerShape(14.dp))
            .clickable(enabled = item.available, onClick = onQuickAdd)
            .testTag("dish_card_${item.id}")
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                VegNonVegDot(veg = item.veg)
                if (!item.available) {
                    StatusBadge("Out of stock", DangerRed, DangerRed.copy(alpha = 0.16f))
                } else if (qtyInCart > 0) {
                    StatusBadge(
                        label = "×$qtyInCart",
                        textColor = MaterialTheme.colorScheme.onPrimary,
                        backgroundColor = MaterialTheme.colorScheme.primary
                    )
                }
            }
            Spacer(Modifier.height(8.dp))
            Text(
                text = item.name,
                style = MaterialTheme.typography.titleSmall,
                color = if (item.available) InkPrimary else InkMuted,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                fontWeight = FontWeight.SemiBold
            )
            if (item.description.isNotBlank()) {
                Spacer(Modifier.height(3.dp))
                Text(
                    text = item.description,
                    style = MaterialTheme.typography.bodySmall,
                    color = InkMuted,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Spacer(Modifier.height(10.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column {
                    Text(
                        formatMoney(item.price, currency, includeDecimals = false),
                        style = MonoPriceMedium,
                        color = if (item.available) MaterialTheme.colorScheme.primary else InkMuted
                    )
                    if (item.halfPrice > 0.0) {
                        Text(
                            "Half ${formatMoney(item.halfPrice, currency, includeDecimals = false)}",
                            style = MonoPriceSmall,
                            color = InkSecondary
                        )
                    }
                }
                if (item.available) {
                    IconButton(
                        onClick = onCustomize,
                        modifier = Modifier.testTag("customize_dish_${item.id}")
                    ) {
                        Icon(
                            Icons.Rounded.Tune,
                            contentDescription = "Customize ${item.name}",
                            tint = InkSecondary,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun CartPanelContent(
    cart: CartState,
    config: RestaurantConfig,
    subtotal: Double,
    discountAmount: Double,
    serviceCharge: Double,
    packingCharge: Double,
    cgst: Double,
    sgst: Double,
    roundOff: Double,
    grandTotal: Double,
    isBusy: Boolean,
    onIncrement: (String) -> Unit,
    onDecrement: (String) -> Unit,
    onRemove: (String) -> Unit,
    onClear: () -> Unit,
    onOpenDiscount: () -> Unit,
    onOpenCustomer: () -> Unit,
    onSendKot: () -> Unit,
    onGenerateBill: () -> Unit,
    onOpenSettle: () -> Unit,
    modifier: Modifier = Modifier
) {
    val sym = config.currencySymbol
    Column(modifier = modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text(
                    if (cart.tableCode.isNotBlank()) "Table ${cart.tableCode}" else cart.orderType.label,
                    style = MaterialTheme.typography.titleMedium,
                    color = InkPrimary
                )
                Text(
                    if (cart.orderNumber != null) "Order #${cart.orderNumber}" else "New Order",
                    style = MaterialTheme.typography.bodySmall,
                    color = InkSecondary
                )
            }
            Row {
                IconButton(onClick = onOpenCustomer) {
                    Icon(Icons.Rounded.Person, contentDescription = "Guest details", tint = InkSecondary)
                }
                IconButton(onClick = onOpenDiscount) {
                    Icon(
                        Icons.Rounded.LocalOffer,
                        contentDescription = "Apply discount",
                        tint = if (discountAmount > 0) MaterialTheme.colorScheme.primary else InkSecondary
                    )
                }
                if (cart.items.isNotEmpty() && cart.editingOrderId == null) {
                    IconButton(onClick = onClear) {
                        Icon(Icons.Rounded.DeleteOutline, contentDescription = "Clear cart", tint = DangerRed)
                    }
                }
            }
        }

        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

        if (cart.items.isEmpty()) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                contentAlignment = Alignment.Center
            ) {
                Text("Tap dishes to build order", color = InkSecondary, style = MaterialTheme.typography.bodyMedium)
            }
        } else {
            LazyColumn(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                contentPadding = PaddingValues(vertical = 10.dp)
            ) {
                items(cart.items, key = { it.lineId }) { line ->
                    CartLineRow(
                        line = line,
                        currency = sym,
                        onIncrement = { onIncrement(line.lineId) },
                        onDecrement = { onDecrement(line.lineId) },
                        onRemove = { onRemove(line.lineId) }
                    )
                }
            }
        }

        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        Spacer(Modifier.height(8.dp))

        // Tax & Total Breakdown
        TotalRow("Subtotal", formatMoney(subtotal, sym))
        if (discountAmount > 0.0) {
            TotalRow("Discount", "-${formatMoney(discountAmount, sym)}", MaterialTheme.colorScheme.tertiary)
        }
        if (serviceCharge > 0.0) TotalRow("Service Chg", formatMoney(serviceCharge, sym))
        if (packingCharge > 0.0) TotalRow("Packing Chg", formatMoney(packingCharge, sym))
        if (config.gstRatePercent > 0.0) {
            val half = config.gstRatePercent / 2.0
            val rateFmt = DecimalFormat("0.##", DecimalFormatSymbols(Locale.US)).format(half)
            TotalRow("CGST ($rateFmt%) + SGST ($rateFmt%)", formatMoney(cgst + sgst, sym))
        }
        if (roundOff != 0.0) TotalRow("Round Off", formatMoney(roundOff, sym))

        Spacer(Modifier.height(4.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("Grand Total", style = MaterialTheme.typography.titleMedium, color = InkPrimary, fontWeight = FontWeight.Bold)
            Text(formatMoney(grandTotal, sym), style = MonoPriceMedium, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)
        }

        Spacer(Modifier.height(10.dp))

        // Action Buttons: Send KOT | Bill | Settle
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Button(
                onClick = onSendKot,
                enabled = cart.pendingKotCount > 0 && !isBusy,
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.primaryContainer,
                    contentColor = MaterialTheme.colorScheme.primary
                ),
                modifier = Modifier
                    .weight(1f)
                    .height(48.dp)
                    .testTag("send_kot_button"),
                shape = RoundedCornerShape(12.dp),
                contentPadding = PaddingValues(horizontal = 8.dp)
            ) {
                Icon(Icons.Rounded.Print, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text(
                    if (cart.pendingKotCount > 0) "KOT (${cart.pendingKotCount})" else "KOT Sent",
                    maxLines = 1
                )
            }
            OutlinedButton(
                onClick = onGenerateBill,
                enabled = cart.items.isNotEmpty() && !isBusy,
                modifier = Modifier
                    .weight(1f)
                    .height(48.dp)
                    .testTag("generate_bill_button"),
                shape = RoundedCornerShape(12.dp),
                contentPadding = PaddingValues(horizontal = 8.dp)
            ) {
                Icon(Icons.Rounded.ReceiptLong, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text("Bill", maxLines = 1)
            }
        }
        Spacer(Modifier.height(8.dp))
        Button(
            onClick = onOpenSettle,
            enabled = cart.items.isNotEmpty() && !isBusy,
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
                .testTag("settle_order_button"),
            shape = RoundedCornerShape(12.dp)
        ) {
            Icon(Icons.Rounded.Payments, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(6.dp))
            Text("Collect Payment & Settle", fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
private fun CartLineRow(
    line: OrderLineItem,
    currency: String,
    onIncrement: () -> Unit,
    onDecrement: () -> Unit,
    onRemove: () -> Unit
) {
    Surface(
        color = CharcoalElevated,
        shape = RoundedCornerShape(12.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(modifier = Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
                    VegNonVegDot(veg = line.veg)
                    Spacer(Modifier.width(6.dp))
                    Text(
                        line.name + if (line.portion == "Half") " (H)" else "",
                        style = MaterialTheme.typography.titleSmall,
                        color = InkPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Text(
                    formatMoney(line.lineTotal, currency, includeDecimals = line.lineTotal % 1.0 != 0.0),
                    style = MonoPriceSmall,
                    color = InkPrimary
                )
            }

            if (line.modifiers.isNotEmpty() || line.note.isNotBlank() || line.unsentQty > 0) {
                Spacer(Modifier.height(3.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = buildList {
                            if (line.modifiers.isNotEmpty()) add(line.modifiers.joinToString(", "))
                            if (line.note.isNotBlank()) add("Note: ${line.note}")
                        }.joinToString(" • "),
                        style = MaterialTheme.typography.bodySmall,
                        color = InkSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    if (line.unsentQty > 0) {
                        StatusBadge(
                            label = "+${line.unsentQty} NEW",
                            textColor = MaterialTheme.colorScheme.primary,
                            backgroundColor = MaterialTheme.colorScheme.primaryContainer
                        )
                    }
                }
            }

            Spacer(Modifier.height(4.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    if (line.sentToKitchenQty > 0) "${line.sentToKitchenQty} in kitchen" else "Not sent yet",
                    style = MaterialTheme.typography.labelSmall,
                    color = InkMuted
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (line.sentToKitchenQty == 0) {
                        TextButton(onClick = onRemove, contentPadding = PaddingValues(horizontal = 6.dp)) {
                            Text("Remove", color = DangerRed, style = MaterialTheme.typography.labelSmall)
                        }
                    }
                    IconButton(onClick = onDecrement) {
                        Icon(Icons.Rounded.Remove, contentDescription = "Decrease quantity", tint = InkPrimary, modifier = Modifier.size(18.dp))
                    }
                    Text(
                        line.quantity.toString(),
                        style = MonoPriceMedium,
                        color = InkPrimary,
                        modifier = Modifier.padding(horizontal = 4.dp)
                    )
                    IconButton(onClick = onIncrement) {
                        Icon(Icons.Rounded.Add, contentDescription = "Increase quantity", tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
                    }
                }
            }
        }
    }
}

@Composable
private fun TotalRow(
    label: String,
    value: String,
    valueColor: androidx.compose.ui.graphics.Color = InkPrimary
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 1.dp),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(label, style = MaterialTheme.typography.bodySmall, color = InkSecondary)
        Text(value, style = MonoPriceSmall, color = valueColor)
    }
}
