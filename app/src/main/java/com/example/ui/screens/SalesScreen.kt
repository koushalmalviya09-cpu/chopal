package com.example.ui.screens

import androidx.compose.foundation.background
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.Print
import androidx.compose.material.icons.rounded.ReceiptLong
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.model.OrderType
import com.example.data.model.RestaurantConfig
import com.example.data.model.SettledBill
import com.example.data.model.formatMoney
import com.example.data.model.isSameLocalDay
import com.example.ui.components.StatusBadge
import com.example.ui.theme.CharcoalCard
import com.example.ui.theme.CharcoalElevated
import com.example.ui.theme.DangerRed
import com.example.ui.theme.DangerRedContainer
import com.example.ui.theme.InkMuted
import com.example.ui.theme.InkPrimary
import com.example.ui.theme.InkSecondary
import com.example.ui.theme.MonoPriceLarge
import com.example.ui.theme.MonoPriceMedium
import com.example.ui.theme.StatusAvailable
import com.example.ui.theme.StatusAvailableBg
import com.example.ui.theme.StatusBilled
import java.text.SimpleDateFormat
import java.util.Locale

@Composable
fun SalesScreen(
    bills: List<SettledBill>,
    config: RestaurantConfig,
    onPreviewBill: (SettledBill) -> Unit,
    onVoidBill: (SettledBill, String) -> Unit,
    onPrintSalesReport: (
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
    ) -> Unit
) {
    var range by remember { mutableStateOf("TODAY") }
    var voidTarget by remember { mutableStateOf<SettledBill?>(null) }
    val dateFmt = remember { SimpleDateFormat("dd MMM, hh:mm a", Locale.getDefault()) }

    val filteredBills = remember(bills, range) {
        val nowMillis = System.currentTimeMillis()
        if (range == "TODAY") {
            bills.filter { isSameLocalDay(it.createdAt?.toDate()?.time ?: nowMillis, nowMillis) }
        } else {
            bills
        }
    }

    val paidBills = remember(filteredBills) { filteredBills.filter { it.status == "PAID" } }
    val grossSales = paidBills.sumOf { it.subtotal }
    val discounts = paidBills.sumOf { it.discountAmount }
    val cgst = paidBills.sumOf { it.cgstAmount }
    val sgst = paidBills.sumOf { it.sgstAmount }
    val netSales = paidBills.sumOf { it.grandTotal }
    val cashTotal = paidBills.sumOf { it.cashPaid }
    val upiTotal = paidBills.sumOf { it.upiPaid }
    val cardTotal = paidBills.sumOf { it.cardPaid }
    val avgTicket = if (paidBills.isNotEmpty()) netSales / paidBills.size else 0.0

    val topDishes = remember(paidBills) {
        paidBills.flatMap { it.parsedSummary() }
            .groupBy { it.name }
            .mapValues { entry -> entry.value.sumOf { it.qty } to entry.value.sumOf { it.amount } }
            .entries
            .sortedByDescending { it.value.second }
            .take(5)
    }

    val sym = config.currencySymbol

    LazyColumn(
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.fillMaxSize()
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = range == "TODAY",
                        onClick = { range = "TODAY" },
                        label = { Text("Today") },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                            selectedLabelColor = MaterialTheme.colorScheme.primary
                        )
                    )
                    FilterChip(
                        selected = range == "ALL",
                        onClick = { range = "ALL" },
                        label = { Text("All Time") },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                            selectedLabelColor = MaterialTheme.colorScheme.primary
                        )
                    )
                }
                OutlinedButton(
                    onClick = {
                        onPrintSalesReport(
                            if (range == "TODAY") "TODAY SALES SUMMARY" else "ALL-TIME SALES REPORT",
                            paidBills.size, grossSales, discounts, cgst, sgst, netSales,
                            cashTotal, upiTotal, cardTotal
                        )
                    },
                    modifier = Modifier.height(48.dp).testTag("print_sales_report_button"),
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Icon(Icons.Rounded.Print, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Print EOD")
                }
            }
        }

        // Hero Revenue Card
        item {
            Surface(
                color = CharcoalCard,
                shape = RoundedCornerShape(18.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.45f), RoundedCornerShape(18.dp))
            ) {
                Column(modifier = Modifier.padding(18.dp)) {
                    Text(
                        if (range == "TODAY") "Today's Net Revenue" else "Cumulative Net Revenue",
                        style = MaterialTheme.typography.labelLarge,
                        color = InkSecondary
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        formatMoney(netSales, sym),
                        style = MonoPriceLarge,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Spacer(Modifier.height(14.dp))
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        StatMini("Bills Paid", "${paidBills.size}", Modifier.weight(1f))
                        StatMini("Avg Bill", formatMoney(avgTicket, sym, false), Modifier.weight(1f))
                        StatMini("GST Total", formatMoney(cgst + sgst, sym, false), Modifier.weight(1f))
                    }
                    Spacer(Modifier.height(8.dp))
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("CGST: ${formatMoney(cgst, sym)}  •  SGST: ${formatMoney(sgst, sym)}", style = MaterialTheme.typography.bodySmall, color = InkSecondary)
                        Text("Disc: -${formatMoney(discounts, sym, false)}", style = MaterialTheme.typography.bodySmall, color = StatusAvailable)
                    }
                }
            }
        }

        // Payment Breakdown Bars
        item {
            Surface(
                color = CharcoalCard,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(16.dp))
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Payment Breakdown", style = MaterialTheme.typography.titleMedium, color = InkPrimary)
                    val totalPay = (cashTotal + upiTotal + cardTotal).coerceAtLeast(1.0)
                    PaymentBar("UPI", upiTotal, (upiTotal / totalPay).toFloat(), MaterialTheme.colorScheme.primary, sym)
                    PaymentBar("Cash", cashTotal, (cashTotal / totalPay).toFloat(), StatusAvailable, sym)
                    PaymentBar("Card", cardTotal, (cardTotal / totalPay).toFloat(), StatusBilled, sym)
                }
            }
        }

        // Top Selling Dishes
        if (topDishes.isNotEmpty()) {
            item {
                Surface(
                    color = CharcoalCard,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(16.dp))
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Top Selling Dishes", style = MaterialTheme.typography.titleMedium, color = InkPrimary)
                        topDishes.forEachIndexed { idx, (dish, pair) ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    "${idx + 1}. $dish (${pair.first})",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = InkPrimary,
                                    modifier = Modifier.weight(1f)
                                )
                                Text(formatMoney(pair.second, sym, false), style = MonoPriceMedium, color = MaterialTheme.colorScheme.primary)
                            }
                        }
                    }
                }
            }
        }

        // Bill History Header
        item {
            Text(
                "Invoice History (${filteredBills.size})",
                style = MaterialTheme.typography.titleMedium,
                color = InkPrimary,
                modifier = Modifier.padding(top = 4.dp)
            )
        }

        if (filteredBills.isEmpty()) {
            item {
                Box(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 32.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text("No settled bills in this range yet.", color = InkSecondary)
                }
            }
        } else {
            items(filteredBills, key = { it.id }) { bill ->
                val isVoid = bill.status == "VOID"
                Surface(
                    color = CharcoalCard,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(14.dp))
                ) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column {
                                Text(bill.billNumber, style = MaterialTheme.typography.titleMedium, color = InkPrimary, fontWeight = FontWeight.Bold)
                                val ts = bill.createdAt?.toDate()?.let { dateFmt.format(it) } ?: "Just now"
                                Text(
                                    "${OrderType.fromRaw(bill.orderType).shortLabel}" +
                                        (if (bill.tableCode.isNotBlank()) " ${bill.tableCode}" else "") +
                                        " • $ts",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = InkSecondary
                                )
                            }
                            Column(horizontalAlignment = Alignment.End) {
                                Text(
                                    formatMoney(bill.grandTotal, sym),
                                    style = MonoPriceMedium,
                                    color = if (isVoid) InkMuted else MaterialTheme.colorScheme.primary
                                )
                                StatusBadge(
                                    label = if (isVoid) "VOID" else bill.paymentMode,
                                    textColor = if (isVoid) DangerRed else StatusAvailable,
                                    backgroundColor = if (isVoid) DangerRedContainer else StatusAvailableBg
                                )
                            }
                        }
                        if (isVoid && bill.voidReason.isNotBlank()) {
                            Spacer(Modifier.height(4.dp))
                            Text("Void reason: ${bill.voidReason}", style = MaterialTheme.typography.bodySmall, color = DangerRed)
                        }
                        Spacer(Modifier.height(8.dp))
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        Spacer(Modifier.height(6.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(
                                onClick = { onPreviewBill(bill) },
                                modifier = Modifier.weight(1f).height(48.dp),
                                shape = RoundedCornerShape(10.dp)
                            ) {
                                Icon(Icons.Rounded.ReceiptLong, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Reprint")
                            }
                            if (!isVoid) {
                                TextButton(
                                    onClick = { voidTarget = bill },
                                    modifier = Modifier.height(48.dp)
                                ) {
                                    Icon(Icons.Rounded.Block, contentDescription = null, tint = DangerRed, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Void", color = DangerRed)
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    voidTarget?.let { bill ->
        var reason by remember(bill.id) { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { voidTarget = null },
            containerColor = CharcoalCard,
            title = { Text("Void ${bill.billNumber}?", color = InkPrimary) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        "Voiding keeps the invoice for audit while excluding it from sales totals.",
                        style = MaterialTheme.typography.bodySmall,
                        color = InkSecondary
                    )
                    OutlinedTextField(
                        value = reason,
                        onValueChange = { reason = it.take(160) },
                        label = { Text("Reason (e.g., Duplicate bill)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        onVoidBill(bill, reason.ifBlank { "Voided by cashier" })
                        voidTarget = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = DangerRed, contentColor = Color.Black)
                ) {
                    Text("Confirm Void")
                }
            },
            dismissButton = {
                TextButton(onClick = { voidTarget = null }) { Text("Cancel") }
            }
        )
    }
}

@Composable
private fun StatMini(label: String, value: String, modifier: Modifier = Modifier) {
    Surface(
        color = CharcoalElevated,
        shape = RoundedCornerShape(10.dp),
        modifier = modifier
    ) {
        Column(modifier = Modifier.padding(10.dp)) {
            Text(label, style = MaterialTheme.typography.labelSmall, color = InkSecondary)
            Spacer(Modifier.height(2.dp))
            Text(value, style = MonoPriceMedium, color = InkPrimary, maxLines = 1)
        }
    }
}

@Composable
private fun PaymentBar(label: String, amount: Double, fraction: Float, color: Color, currency: String) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(label, style = MaterialTheme.typography.bodyMedium, color = InkPrimary)
            Text(formatMoney(amount, currency), style = MonoPriceMedium, color = color)
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(8.dp)
                .clip(RoundedCornerShape(999.dp))
                .background(CharcoalElevated)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(fraction.coerceIn(0f, 1f))
                    .height(8.dp)
                    .clip(RoundedCornerShape(999.dp))
                    .background(color)
            )
        }
    }
}
