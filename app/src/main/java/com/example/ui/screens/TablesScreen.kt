package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.EventSeat
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.MergeType
import androidx.compose.material.icons.rounded.People
import androidx.compose.material.icons.rounded.ReceiptLong
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material.icons.rounded.TakeoutDining
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import kotlinx.coroutines.delay
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.DiningTable
import com.example.data.model.OrderStatus
import com.example.data.model.OrderType
import com.example.data.model.RestaurantConfig
import com.example.data.model.RestaurantOrder
import com.example.data.model.SettledBill
import com.example.data.model.TableStatus
import com.example.data.model.formatElapsedTime
import com.example.data.model.formatMoney
import com.example.data.model.isSameLocalDay
import com.example.ui.components.StatusBadge
import com.example.ui.theme.CharcoalCard
import com.example.ui.theme.CharcoalElevated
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
fun TablesScreen(
    tables: List<DiningTable>,
    orders: List<RestaurantOrder>,
    bills: List<SettledBill>,
    config: RestaurantConfig,
    onOpenTable: (DiningTable, Long?) -> Unit,
    onQuickOrder: (OrderType) -> Unit,
    onToggleReserve: (DiningTable) -> Unit,
    onTransferTable: (DiningTable, DiningTable) -> Unit,
    onMergeTables: (DiningTable, DiningTable) -> Unit,
    onPreviewBill: (RestaurantOrder) -> Unit
) {
    val zones = remember(tables) { listOf("All") + tables.map { it.zone }.distinct().sorted() }
    var selectedZone by remember { mutableStateOf("All") }
    var guestPromptTable by remember { mutableStateOf<DiningTable?>(null) }
    var actionSheetTable by remember { mutableStateOf<DiningTable?>(null) }
    var transferSourceTable by remember { mutableStateOf<DiningTable?>(null) }
    var mergeSourceTable by remember { mutableStateOf<DiningTable?>(null) }
    var nowMillis by remember { mutableLongStateOf(System.currentTimeMillis()) }

    LaunchedEffect(Unit) {
        while (true) {
            delay(30_000L)
            nowMillis = System.currentTimeMillis()
        }
    }

    LaunchedEffect(zones) {
        if (selectedZone !in zones) {
            selectedZone = "All"
        }
    }

    val filteredTables = remember(tables, selectedZone) {
        if (selectedZone == "All") tables else tables.filter { it.zone == selectedZone }
    }

    val occupiedCount = tables.count { it.status == TableStatus.OCCUPIED.name }
    val billedCount = tables.count { it.status == TableStatus.BILLED.name }
    val availableCount = tables.count { it.status == TableStatus.AVAILABLE.name }
    val todaySales = remember(bills, nowMillis) {
        bills.filter {
            it.status == "PAID" && isSameLocalDay(it.createdAt?.toDate()?.time ?: nowMillis, nowMillis)
        }.sumOf { it.grandTotal }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        // KPI Summary Strip
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            KpiMiniCard("Free", "$availableCount", StatusAvailable, Modifier.weight(1f))
            KpiMiniCard("Occupied", "$occupiedCount", StatusOccupied, Modifier.weight(1f))
            KpiMiniCard("Billed", "$billedCount", StatusBilled, Modifier.weight(1f))
            KpiMiniCard(
                "Today",
                formatMoney(todaySales, config.currencySymbol, includeDecimals = false),
                MaterialTheme.colorScheme.primary,
                Modifier.weight(1.3f)
            )
        }

        // Quick non-table order launchers (Takeaway + Website Order)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            OutlinedButton(
                onClick = { onQuickOrder(OrderType.TAKEAWAY) },
                modifier = Modifier
                    .weight(1f)
                    .height(48.dp)
                    .testTag("quick_takeaway_button"),
                shape = RoundedCornerShape(12.dp)
            ) {
                Icon(Icons.Rounded.TakeoutDining, contentDescription = "Takeaway", modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("Takeaway", maxLines = 1)
            }
            Button(
                onClick = { onQuickOrder(OrderType.WEBSITE) },
                modifier = Modifier
                    .weight(1f)
                    .height(48.dp)
                    .testTag("quick_website_order_button"),
                shape = RoundedCornerShape(12.dp)
            ) {
                Icon(Icons.Rounded.Language, contentDescription = "Website Order", modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("Web Order", maxLines = 1)
            }
        }

        // Zone Filter Chips
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            zones.forEach { zone ->
                val selected = selectedZone == zone
                FilterChip(
                    selected = selected,
                    onClick = { selectedZone = zone },
                    label = { Text(zone, maxLines = 1) },
                    modifier = Modifier.testTag("zone_chip_${zone.lowercase().replace(" ", "_")}"),
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                        selectedLabelColor = MaterialTheme.colorScheme.primary
                    )
                )
            }
        }

        if (filteredTables.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(32.dp),
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(
                        Icons.Rounded.EventSeat,
                        contentDescription = null,
                        tint = InkSecondary,
                        modifier = Modifier.size(48.dp)
                    )
                    Spacer(Modifier.height(10.dp))
                    Text("No tables in this zone yet", style = MaterialTheme.typography.titleMedium, color = InkPrimary)
                    Text(
                        "Add or edit tables anytime in bottom-right Settings.",
                        style = MaterialTheme.typography.bodySmall,
                        color = InkSecondary
                    )
                }
            }
        } else {
            val minCardWidth = if (config.gridDensity == "COMPACT") 145.dp else 164.dp
            LazyVerticalGrid(
                columns = GridCells.Adaptive(minSize = minCardWidth),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 20.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.fillMaxSize()
            ) {
                items(filteredTables, key = { it.id }) { table ->
                    val activeOrder = orders.firstOrNull {
                        it.id == table.activeOrderId &&
                            it.status != OrderStatus.SETTLED.name &&
                            it.status != OrderStatus.CANCELLED.name
                    }
                    TableCard(
                        table = table,
                        activeOrder = activeOrder,
                        currency = config.currencySymbol,
                        nowMillis = nowMillis,
                        onTap = {
                            if (table.status == TableStatus.AVAILABLE.name || table.status == TableStatus.RESERVED.name) {
                                guestPromptTable = table
                            } else {
                                onOpenTable(table, null)
                            }
                        },
                        onManage = { actionSheetTable = table }
                    )
                }
            }
        }
    }

    // Guest Count Prompt for Available/Reserved Table
    guestPromptTable?.let { tbl ->
        var guestCount by remember(tbl.id) { mutableIntStateOf(2.coerceAtMost(tbl.capacity.toInt()).coerceAtLeast(1)) }
        AlertDialog(
            onDismissRequest = { guestPromptTable = null },
            containerColor = CharcoalCard,
            title = { Text("Seat ${tbl.name} (${tbl.code})", color = InkPrimary) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(
                        "Section: ${tbl.zone} • Capacity ${tbl.capacity} seats",
                        style = MaterialTheme.typography.bodySmall,
                        color = InkSecondary
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        OutlinedButton(
                            onClick = { if (guestCount > 1) guestCount-- },
                            modifier = Modifier.size(48.dp),
                            contentPadding = PaddingValues(0.dp)
                        ) { Text("-", style = MaterialTheme.typography.titleLarge) }
                        Spacer(Modifier.width(20.dp))
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(guestCount.toString(), style = MaterialTheme.typography.headlineLarge, color = MaterialTheme.colorScheme.primary)
                            Text("Guests", style = MaterialTheme.typography.labelSmall, color = InkSecondary)
                        }
                        Spacer(Modifier.width(20.dp))
                        OutlinedButton(
                            onClick = { if (guestCount < 40) guestCount++ },
                            modifier = Modifier.size(48.dp),
                            contentPadding = PaddingValues(0.dp)
                        ) { Text("+", style = MaterialTheme.typography.titleLarge) }
                    }
                    TextButton(
                        onClick = {
                            onToggleReserve(tbl)
                            guestPromptTable = null
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(if (tbl.status == TableStatus.RESERVED.name) "Release Reservation" else "Mark Table Reserved")
                    }
                }
            },
            confirmButton = {
                Button(onClick = {
                    guestPromptTable = null
                    onOpenTable(tbl, guestCount.toLong())
                }) {
                    Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Start Order")
                }
            },
            dismissButton = {
                TextButton(onClick = { guestPromptTable = null }) { Text("Cancel") }
            }
        )
    }

    // Table Management Action Sheet
    actionSheetTable?.let { tbl ->
        val activeOrder = orders.firstOrNull {
            it.id == tbl.activeOrderId &&
                it.status != OrderStatus.SETTLED.name &&
                it.status != OrderStatus.CANCELLED.name
        }
        AlertDialog(
            onDismissRequest = { actionSheetTable = null },
            containerColor = CharcoalCard,
            title = { Text("${tbl.code} • ${tbl.name}", color = InkPrimary) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = {
                            actionSheetTable = null
                            onOpenTable(tbl, null)
                        },
                        modifier = Modifier.fillMaxWidth().height(48.dp)
                    ) {
                        Text("Open in POS")
                    }
                    if (activeOrder != null) {
                        OutlinedButton(
                            onClick = {
                                actionSheetTable = null
                                onPreviewBill(activeOrder)
                            },
                            modifier = Modifier.fillMaxWidth().height(48.dp)
                        ) {
                            Icon(Icons.Rounded.ReceiptLong, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Preview / Print Bill")
                        }
                        OutlinedButton(
                            onClick = {
                                actionSheetTable = null
                                transferSourceTable = tbl
                            },
                            modifier = Modifier.fillMaxWidth().height(48.dp)
                        ) {
                            Icon(Icons.Rounded.SwapHoriz, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Transfer to Another Table")
                        }
                        OutlinedButton(
                            onClick = {
                                actionSheetTable = null
                                mergeSourceTable = tbl
                            },
                            modifier = Modifier.fillMaxWidth().height(48.dp)
                        ) {
                            Icon(Icons.Rounded.MergeType, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Merge into Active Table")
                        }
                    } else {
                        OutlinedButton(
                            onClick = {
                                onToggleReserve(tbl)
                                actionSheetTable = null
                            },
                            modifier = Modifier.fillMaxWidth().height(48.dp)
                        ) {
                            Text(if (tbl.status == TableStatus.RESERVED.name) "Clear Reservation" else "Mark Reserved")
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { actionSheetTable = null }) { Text("Close") }
            }
        )
    }

    // Transfer Table Picker
    transferSourceTable?.let { src ->
        val freeTargets = tables.filter { it.id != src.id && it.status == TableStatus.AVAILABLE.name }
        AlertDialog(
            onDismissRequest = { transferSourceTable = null },
            containerColor = CharcoalCard,
            title = { Text("Move ${src.code} Order To...", color = InkPrimary) },
            text = {
                if (freeTargets.isEmpty()) {
                    Text("No available tables to transfer into.", color = InkSecondary)
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        freeTargets.forEach { target ->
                            OutlinedButton(
                                onClick = {
                                    onTransferTable(src, target)
                                    transferSourceTable = null
                                },
                                modifier = Modifier.fillMaxWidth().height(48.dp)
                            ) {
                                Text("${target.code} • ${target.zone} (${target.capacity} seats)")
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { transferSourceTable = null }) { Text("Cancel") }
            }
        )
    }

    // Merge Table Picker
    mergeSourceTable?.let { src ->
        val occupiedTargets = tables.filter { tbl ->
            tbl.id != src.id &&
                tbl.activeOrderId.isNotBlank() &&
                tbl.status != TableStatus.AVAILABLE.name &&
                orders.any {
                    it.id == tbl.activeOrderId &&
                        it.status != OrderStatus.SETTLED.name &&
                        it.status != OrderStatus.CANCELLED.name
                }
        }
        AlertDialog(
            onDismissRequest = { mergeSourceTable = null },
            containerColor = CharcoalCard,
            title = { Text("Merge ${src.code} Into...", color = InkPrimary) },
            text = {
                if (occupiedTargets.isEmpty()) {
                    Text("No other occupied tables to merge with.", color = InkSecondary)
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        occupiedTargets.forEach { target ->
                            OutlinedButton(
                                onClick = {
                                    onMergeTables(src, target)
                                    mergeSourceTable = null
                                },
                                modifier = Modifier.fillMaxWidth().height(48.dp)
                            ) {
                                Text("${target.code} • ${target.zone} (${target.guests} guests)")
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { mergeSourceTable = null }) { Text("Cancel") }
            }
        )
    }
}

@Composable
private fun KpiMiniCard(
    label: String,
    value: String,
    accent: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        color = CharcoalCard,
        shape = RoundedCornerShape(12.dp),
        modifier = modifier.border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(12.dp))
    ) {
        Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp)) {
            Text(label, style = MaterialTheme.typography.labelSmall, color = InkSecondary, maxLines = 1)
            Spacer(Modifier.height(2.dp))
            Text(
                text = value,
                style = MonoPriceMedium,
                color = accent,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun TableCard(
    table: DiningTable,
    activeOrder: RestaurantOrder?,
    currency: String,
    nowMillis: Long,
    onTap: () -> Unit,
    onManage: () -> Unit
) {
    val status = TableStatus.fromRaw(table.status)
    val (accent, badgeBg) = when (status) {
        TableStatus.AVAILABLE -> StatusAvailable to StatusAvailableBg
        TableStatus.OCCUPIED -> StatusOccupied to StatusOccupiedBg
        TableStatus.BILLED -> StatusBilled to StatusBilledBg
        TableStatus.RESERVED -> StatusReserved to StatusReservedBg
    }

    Surface(
        color = CharcoalCard,
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier
            .fillMaxWidth()
            .border(
                width = if (status == TableStatus.AVAILABLE) 1.dp else 1.5.dp,
                color = if (status == TableStatus.AVAILABLE) MaterialTheme.colorScheme.outlineVariant else accent.copy(alpha = 0.65f),
                shape = RoundedCornerShape(16.dp)
            )
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onTap)
            .testTag("table_card_${table.code.lowercase()}")
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = table.code,
                    style = MaterialTheme.typography.headlineMedium,
                    color = InkPrimary,
                    fontWeight = FontWeight.Bold
                )
                StatusBadge(label = status.label, textColor = accent, backgroundColor = badgeBg)
            }
            Spacer(Modifier.height(4.dp))
            Text(
                text = table.zone,
                style = MaterialTheme.typography.bodySmall,
                color = InkSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )

            Spacer(Modifier.height(10.dp))

            if (activeOrder != null) {
                Text(
                    text = formatMoney(activeOrder.grandTotal, currency),
                    style = MonoPriceMedium,
                    color = accent
                )
                Spacer(Modifier.height(4.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.People, contentDescription = "Guests", tint = InkSecondary, modifier = Modifier.size(13.dp))
                        Spacer(Modifier.width(3.dp))
                        Text("${table.guests.coerceAtLeast(1)}", style = MaterialTheme.typography.labelSmall, color = InkSecondary)
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.Schedule, contentDescription = "Duration", tint = InkSecondary, modifier = Modifier.size(13.dp))
                        Spacer(Modifier.width(3.dp))
                        Text(formatElapsedTime(table.occupiedSinceMillis, nowMillis), style = MaterialTheme.typography.labelSmall, color = InkSecondary)
                    }
                }
            } else {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.EventSeat, contentDescription = "Seats", tint = InkSecondary, modifier = Modifier.size(14.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("${table.capacity} seats", style = MaterialTheme.typography.bodySmall, color = InkSecondary)
                }
                Spacer(Modifier.height(2.dp))
                Text("Tap to seat & order", style = MaterialTheme.typography.labelSmall, color = accent.copy(alpha = 0.85f))
            }

            Spacer(Modifier.height(8.dp))
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(CharcoalElevated)
                    .clickable(onClick = onManage)
                    .testTag("table_manage_${table.code.lowercase()}"),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = if (activeOrder != null) "Manage / Transfer" else "Options",
                    style = MaterialTheme.typography.labelSmall,
                    color = InkSecondary,
                    fontWeight = FontWeight.Medium
                )
            }
        }
    }
}
