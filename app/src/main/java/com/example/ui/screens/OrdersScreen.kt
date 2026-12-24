package com.example.ui.screens

import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Payments
import androidx.compose.material.icons.rounded.Print
import androidx.compose.material.icons.rounded.ReceiptLong
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.OrderStatus
import com.example.data.model.OrderType
import com.example.data.model.PaymentMode
import com.example.data.model.RestaurantConfig
import com.example.data.model.RestaurantOrder
import com.example.data.model.formatMoney
import com.example.data.model.normalizeWebUrl
import com.example.ui.components.StatusBadge
import com.example.ui.theme.CharcoalCard
import com.example.ui.theme.InkMuted
import com.example.ui.theme.InkPrimary
import com.example.ui.theme.InkSecondary
import com.example.ui.theme.MonoPriceMedium
import com.example.ui.theme.StatusAvailable
import com.example.ui.theme.StatusAvailableBg
import com.example.ui.theme.StatusBilled
import com.example.ui.theme.StatusBilledBg
import com.example.ui.theme.StatusOccupied
import com.example.ui.theme.StatusOccupiedBg
import com.example.ui.theme.StatusReserved
import com.example.ui.theme.StatusReservedBg

@Composable
fun OrdersScreen(
    orders: List<RestaurantOrder>,
    config: RestaurantConfig,
    onEditOrder: (RestaurantOrder) -> Unit,
    onUpdateStatus: (RestaurantOrder, OrderStatus) -> Unit,
    onReprintKot: (RestaurantOrder) -> Unit,
    onPreviewBill: (RestaurantOrder) -> Unit,
    onSettleOrder: (RestaurantOrder, PaymentMode, Double, Double, Double) -> Unit,
    onStartWebsiteOrder: (name: String, phone: String, ref: String) -> Unit
) {
    val context = LocalContext.current
    var filterTab by remember { mutableStateOf("ACTIVE") }
    var showNewWebOrderDialog by remember { mutableStateOf(false) }
    var settlingOrder by remember { mutableStateOf<RestaurantOrder?>(null) }

    val filteredOrders = remember(orders, filterTab) {
        when (filterTab) {
            "WEBSITE" -> orders
                .filter { it.orderType == OrderType.WEBSITE.name }
                .sortedBy { it.status == OrderStatus.SETTLED.name || it.status == OrderStatus.CANCELLED.name }
            "COMPLETED" -> orders.filter {
                it.status == OrderStatus.SETTLED.name || it.status == OrderStatus.CANCELLED.name
            }
            else -> orders.filter {
                it.status != OrderStatus.SETTLED.name && it.status != OrderStatus.CANCELLED.name
            }
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        // Website Order Banner Link
        Surface(
            color = CharcoalCard,
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 10.dp)
                .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(14.dp))
        ) {
            Row(
                modifier = Modifier.padding(12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(modifier = Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        Icons.Rounded.Language,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(22.dp)
                    )
                    Spacer(Modifier.width(10.dp))
                    Column {
                        Text("Website Order Desk", style = MaterialTheme.typography.titleSmall, color = InkPrimary)
                        Text(
                            config.websiteUrl.ifBlank { "Set website URL in Settings" },
                            style = MaterialTheme.typography.bodySmall,
                            color = InkSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                if (config.websiteUrl.isNotBlank()) {
                    TextButton(onClick = {
                        val url = normalizeWebUrl(config.websiteUrl)
                        if (url == null) {
                            Toast.makeText(context, "Please enter a valid website URL in Settings", Toast.LENGTH_SHORT).show()
                        } else {
                            runCatching {
                                context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
                            }.onFailure {
                                Toast.makeText(context, "No browser found to open URL", Toast.LENGTH_SHORT).show()
                            }
                        }
                    }) {
                        Icon(Icons.Rounded.OpenInNew, contentDescription = "Open website", modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Open")
                    }
                }
                Button(
                    onClick = { showNewWebOrderDialog = true },
                    contentPadding = PaddingValues(horizontal = 12.dp),
                    modifier = Modifier.height(48.dp).testTag("add_website_order_button"),
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Web")
                }
            }
        }

        // Filter Chips
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            listOf("ACTIVE" to "Active", "WEBSITE" to "Website", "COMPLETED" to "Completed").forEach { (key, label) ->
                FilterChip(
                    selected = filterTab == key,
                    onClick = { filterTab = key },
                    label = { Text(label) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                        selectedLabelColor = MaterialTheme.colorScheme.primary
                    )
                )
            }
        }

        if (filteredOrders.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(32.dp),
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(Icons.Rounded.ReceiptLong, contentDescription = null, tint = InkMuted, modifier = Modifier.size(48.dp))
                    Spacer(Modifier.height(10.dp))
                    Text("No orders here yet", style = MaterialTheme.typography.titleMedium, color = InkPrimary)
                    Text(
                        "Punch a table, takeaway, or website order to track KOTs live.",
                        style = MaterialTheme.typography.bodySmall,
                        color = InkSecondary
                    )
                }
            }
        } else {
            LazyColumn(
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 10.dp, bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.fillMaxSize()
            ) {
                items(filteredOrders, key = { it.id }) { order ->
                    OrderTicketCard(
                        order = order,
                        currency = config.currencySymbol,
                        onEdit = { onEditOrder(order) },
                        onMarkReady = { onUpdateStatus(order, OrderStatus.READY) },
                        onReprintKot = { onReprintKot(order) },
                        onPreviewBill = { onPreviewBill(order) },
                        onSettle = { settlingOrder = order }
                    )
                }
            }
        }
    }

    if (showNewWebOrderDialog) {
        var guestName by remember { mutableStateOf("") }
        var guestPhone by remember { mutableStateOf("") }
        var webRef by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showNewWebOrderDialog = false },
            containerColor = CharcoalCard,
            title = { Text("New Website Order", color = InkPrimary) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        "Log an incoming order from ${config.websiteUrl.ifBlank { "your website" }} straight into Chopal's kitchen queue.",
                        style = MaterialTheme.typography.bodySmall,
                        color = InkSecondary
                    )
                    OutlinedTextField(
                        value = webRef,
                        onValueChange = { webRef = it.take(50) },
                        label = { Text("Website Order ID (e.g., WEB-204)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = guestName,
                        onValueChange = { guestName = it.take(80) },
                        label = { Text("Customer Name") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = guestPhone,
                        onValueChange = { guestPhone = it.take(20) },
                        label = { Text("Phone Number") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(onClick = {
                    showNewWebOrderDialog = false
                    onStartWebsiteOrder(guestName.trim(), guestPhone.trim(), webRef.trim())
                }) {
                    Text("Punch Dishes")
                }
            },
            dismissButton = {
                TextButton(onClick = { showNewWebOrderDialog = false }) { Text("Cancel") }
            }
        )
    }

    settlingOrder?.let { order ->
        SettlePaymentDialog(
            grandTotal = order.grandTotal,
            config = config,
            onConfirm = { mode, cash, upi, card ->
                settlingOrder = null
                onSettleOrder(order, mode, cash, upi, card)
            },
            onDismiss = { settlingOrder = null }
        )
    }
}

@Composable
private fun OrderTicketCard(
    order: RestaurantOrder,
    currency: String,
    onEdit: () -> Unit,
    onMarkReady: () -> Unit,
    onReprintKot: () -> Unit,
    onPreviewBill: () -> Unit,
    onSettle: () -> Unit
) {
    val status = OrderStatus.fromRaw(order.status)
    val type = OrderType.fromRaw(order.orderType)
    val (statusColor, statusBg) = when (status) {
        OrderStatus.PREPARING -> StatusOccupied to StatusOccupiedBg
        OrderStatus.READY, OrderStatus.SETTLED -> StatusAvailable to StatusAvailableBg
        OrderStatus.BILLED -> StatusBilled to StatusBilledBg
        else -> StatusReserved to StatusReservedBg
    }
    val parsedItems = remember(order.items) { order.parsedItems() }
    val kotCount = order.kotBatches.size
    val isActive = status != OrderStatus.SETTLED && status != OrderStatus.CANCELLED

    Surface(
        color = CharcoalCard,
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(16.dp))
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("#${order.orderNumber}", style = MaterialTheme.typography.titleLarge, color = InkPrimary, fontWeight = FontWeight.Bold)
                    StatusBadge(
                        label = if (order.tableCode.isNotBlank()) "Table ${order.tableCode}" else type.label,
                        textColor = MaterialTheme.colorScheme.primary,
                        backgroundColor = MaterialTheme.colorScheme.primaryContainer
                    )
                }
                StatusBadge(label = status.label, textColor = statusColor, backgroundColor = statusBg)
            }

            if (order.customerName.isNotBlank() || order.externalRef.isNotBlank() || order.customerPhone.isNotBlank()) {
                Spacer(Modifier.height(4.dp))
                Text(
                    listOf(order.externalRef, order.customerName, order.customerPhone).filter { it.isNotBlank() }.joinToString(" • "),
                    style = MaterialTheme.typography.bodySmall,
                    color = InkSecondary
                )
            }

            Spacer(Modifier.height(8.dp))
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            Spacer(Modifier.height(8.dp))

            parsedItems.take(4).forEach { line ->
                Row(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 1.dp),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        "${line.quantity}× ${line.name}" + if (line.portion == "Half") " (H)" else "",
                        style = MaterialTheme.typography.bodyMedium,
                        color = InkPrimary,
                        modifier = Modifier.weight(1f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(formatMoney(line.lineTotal, currency, false), style = MaterialTheme.typography.bodySmall, color = InkSecondary)
                }
            }
            if (parsedItems.size > 4) {
                Text("+ ${parsedItems.size - 4} more item(s)", style = MaterialTheme.typography.labelSmall, color = InkMuted)
            }

            Spacer(Modifier.height(10.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    "$kotCount KOT batch(es)" + if (order.billNumber.isNotBlank()) " • ${order.billNumber}" else "",
                    style = MaterialTheme.typography.labelSmall,
                    color = InkSecondary
                )
                Text(formatMoney(order.grandTotal, currency), style = MonoPriceMedium, color = MaterialTheme.colorScheme.primary)
            }

            Spacer(Modifier.height(10.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(
                    onClick = onReprintKot,
                    modifier = Modifier.weight(1f).height(48.dp),
                    contentPadding = PaddingValues(horizontal = 6.dp),
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Icon(Icons.Rounded.Print, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("KOT", maxLines = 1)
                }
                OutlinedButton(
                    onClick = onPreviewBill,
                    modifier = Modifier.weight(1f).height(48.dp),
                    contentPadding = PaddingValues(horizontal = 6.dp),
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Icon(Icons.Rounded.ReceiptLong, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Bill", maxLines = 1)
                }
                if (isActive) {
                    OutlinedButton(
                        onClick = onEdit,
                        modifier = Modifier.weight(1f).height(48.dp),
                        contentPadding = PaddingValues(horizontal = 6.dp),
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Icon(Icons.Rounded.Edit, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Edit", maxLines = 1)
                    }
                }
            }
            if (isActive) {
                Spacer(Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (status == OrderStatus.PREPARING) {
                        OutlinedButton(
                            onClick = onMarkReady,
                            modifier = Modifier.weight(1f).height(48.dp),
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            Icon(Icons.Rounded.CheckCircle, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Ready")
                        }
                    }
                    Button(
                        onClick = onSettle,
                        modifier = Modifier.weight(1.2f).height(48.dp),
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Icon(Icons.Rounded.Payments, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Settle")
                    }
                }
            }
        }
    }
}
