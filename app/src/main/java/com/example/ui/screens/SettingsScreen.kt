package com.example.ui.screens

import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Bluetooth
import androidx.compose.material.icons.rounded.CloudDone
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Email
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Print
import androidx.compose.material.icons.rounded.ReceiptLong
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Restaurant
import androidx.compose.material.icons.rounded.RestaurantMenu
import androidx.compose.material.icons.rounded.Storefront
import androidx.compose.material.icons.rounded.TableRestaurant
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.data.local.LicenseManager
import com.example.data.model.DiningTable
import com.example.data.model.MenuCategory
import com.example.data.model.MenuItem
import com.example.data.model.RestaurantConfig
import com.example.data.model.SyncStatus
import com.example.data.model.formatMoney
import com.example.data.model.normalizeWebUrl
import com.example.data.model.sanitizeDecimalInput
import com.example.data.printer.PairedPrinterDevice
import com.example.ui.components.VegNonVegDot
import com.example.ui.theme.CharcoalCard
import com.example.ui.theme.CharcoalElevated
import com.example.ui.theme.DangerRed
import com.example.ui.theme.EmeraldHerb
import com.example.ui.theme.InkPrimary
import com.example.ui.theme.InkSecondary
import com.example.ui.theme.SaffronAmber
import com.example.ui.theme.TandooriCoral

@Composable
fun SettingsScreen(
    config: RestaurantConfig,
    categories: List<MenuCategory>,
    menuItems: List<MenuItem>,
    tables: List<DiningTable>,
    pairedPrinters: List<PairedPrinterDevice>,
    printerStatusMessage: String,
    syncStatus: SyncStatus,
    deviceCode: String,
    requiredBluetoothPermissions: Array<String>,
    onUpdateConfig: (Map<String, Any>, String?) -> Unit,
    onSaveCategory: (String?, String, String, Long) -> Unit,
    onDeleteCategory: (String) -> Unit,
    onSaveMenuItem: (String?, String, String, String, Double, Double, Boolean, Boolean, String, List<String>, Long) -> Unit,
    onToggleItemStock: (MenuItem) -> Unit,
    onDeleteMenuItem: (String) -> Unit,
    onReseedMenu: () -> Unit,
    onSaveTable: (String?, String, String, String, Long) -> Unit,
    onDeleteTable: (String) -> Unit,
    onRefreshPrinters: () -> Unit,
    onTestKot: () -> Unit,
    onTestBill: () -> Unit,
    onLockApp: () -> Unit
) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current

    var expandedSection by remember { mutableStateOf("PROFILE") }
    var editingCategory by remember { mutableStateOf<MenuCategory?>(null) }
    var showNewCategory by remember { mutableStateOf(false) }
    var editingDish by remember { mutableStateOf<MenuItem?>(null) }
    var showNewDish by remember { mutableStateOf(false) }
    var editingTable by remember { mutableStateOf<DiningTable?>(null) }
    var showNewTable by remember { mutableStateOf(false) }
    var showReseedConfirm by remember { mutableStateOf(false) }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { results ->
        val allGranted = results.values.all { it }
        if (allGranted) {
            onRefreshPrinters()
        } else {
            Toast.makeText(context, "Bluetooth permission is required to load paired printers", Toast.LENGTH_LONG).show()
        }
    }

    LazyColumn(
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 36.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.fillMaxSize()
    ) {
        item {
            Text(
                "Customize everything for ${config.restaurantName} — profile, website URL, menu, tables, GST, Bluetooth thermal printer, and appearance.",
                style = MaterialTheme.typography.bodySmall,
                color = InkSecondary
            )
        }

        // 1. Restaurant Profile & Website URL
        item {
            SettingsAccordion(
                title = "Restaurant Profile & Website",
                subtitle = config.websiteUrl.ifBlank { "Branding, GSTIN, FSSAI & order URL" },
                icon = Icons.Rounded.Storefront,
                expanded = expandedSection == "PROFILE",
                testTag = "settings_section_profile",
                onToggle = { expandedSection = if (expandedSection == "PROFILE") "" else "PROFILE" }
            ) {
                var rName by remember(config.restaurantName) { mutableStateOf(config.restaurantName) }
                var tagline by remember(config.tagline) { mutableStateOf(config.tagline) }
                var address by remember(config.address) { mutableStateOf(config.address) }
                var phone by remember(config.phone) { mutableStateOf(config.phone) }
                var gstin by remember(config.gstin) { mutableStateOf(config.gstin) }
                var fssai by remember(config.fssai) { mutableStateOf(config.fssai) }
                var websiteUrl by remember(config.websiteUrl) { mutableStateOf(config.websiteUrl) }
                var footer by remember(config.invoiceFooter) { mutableStateOf(config.invoiceFooter) }

                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(rName, { rName = it.take(80) }, label = { Text("Restaurant Name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(tagline, { tagline = it.take(120) }, label = { Text("Tagline") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(
                        value = websiteUrl,
                        onValueChange = { websiteUrl = it.take(240) },
                        label = { Text("Restaurant Website URL") },
                        placeholder = { Text("https://chopalrestaurant.com") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("settings_website_url_input")
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            onClick = {
                                if (websiteUrl.isNotBlank()) {
                                    clipboard.setText(AnnotatedString(websiteUrl.trim()))
                                    Toast.makeText(context, "Website URL copied", Toast.LENGTH_SHORT).show()
                                }
                            },
                            modifier = Modifier.weight(1f).height(48.dp)
                        ) {
                            Icon(Icons.Rounded.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Copy URL")
                        }
                        OutlinedButton(
                            onClick = {
                                val full = normalizeWebUrl(websiteUrl)
                                if (full == null) {
                                    Toast.makeText(context, "Enter a valid website URL (e.g., chopalrestaurant.com)", Toast.LENGTH_SHORT).show()
                                } else {
                                    runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(full))) }
                                        .onFailure {
                                            Toast.makeText(context, "No browser found to open URL", Toast.LENGTH_SHORT).show()
                                        }
                                }
                            },
                            modifier = Modifier.weight(1f).height(48.dp)
                        ) {
                            Icon(Icons.Rounded.OpenInNew, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Open Site")
                        }
                    }
                    OutlinedTextField(address, { address = it.take(240) }, label = { Text("Address") }, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(phone, { phone = it.take(40) }, label = { Text("Phone Number") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(gstin, { gstin = it.take(32) }, label = { Text("GSTIN") }, singleLine = true, modifier = Modifier.weight(1f))
                        OutlinedTextField(fssai, { fssai = it.take(32) }, label = { Text("FSSAI No.") }, singleLine = true, modifier = Modifier.weight(1f))
                    }
                    OutlinedTextField(footer, { footer = it.take(200) }, label = { Text("Invoice Footer Note") }, modifier = Modifier.fillMaxWidth())
                    Button(
                        onClick = {
                            onUpdateConfig(
                                mapOf(
                                    "restaurantName" to rName.ifBlank { "Chopal" },
                                    "tagline" to tagline,
                                    "address" to address,
                                    "phone" to phone,
                                    "gstin" to gstin,
                                    "fssai" to fssai,
                                    "websiteUrl" to websiteUrl,
                                    "invoiceFooter" to footer
                                ),
                                "Restaurant profile & website saved"
                            )
                        },
                        modifier = Modifier.fillMaxWidth().height(48.dp).testTag("save_profile_button")
                    ) {
                        Text("Save Profile & Website")
                    }
                }
            }
        }

        // 2. Tax, Currency & Sales Customizations
        item {
            SettingsAccordion(
                title = "Tax, Currency & Sales Rules",
                subtitle = "${config.currencySymbol} • GST ${config.gstRatePercent}% (CGST + SGST)",
                icon = Icons.Rounded.ReceiptLong,
                expanded = expandedSection == "TAX",
                testTag = "settings_section_tax",
                onToggle = { expandedSection = if (expandedSection == "TAX") "" else "TAX" }
            ) {
                var currency by remember(config.currencySymbol) { mutableStateOf(config.currencySymbol) }
                var gstRate by remember(config.gstRatePercent) { mutableStateOf(config.gstRatePercent.toString().removeSuffix(".0")) }
                var gstInclusive by remember(config.gstInclusive) { mutableStateOf(config.gstInclusive) }
                var serviceChg by remember(config.serviceChargePercent) { mutableStateOf(config.serviceChargePercent.toString().removeSuffix(".0")) }
                var packingChg by remember(config.packingCharge) { mutableStateOf(config.packingCharge.toString().removeSuffix(".0")) }
                var roundOff by remember(config.roundOffEnabled) { mutableStateOf(config.roundOffEnabled) }
                var presetsStr by remember(config.discountPresets) { mutableStateOf(config.discountPresets.joinToString(",")) }
                var acceptCash by remember(config.acceptCash) { mutableStateOf(config.acceptCash) }
                var acceptUpi by remember(config.acceptUpi) { mutableStateOf(config.acceptUpi) }
                var acceptCard by remember(config.acceptCard) { mutableStateOf(config.acceptCard) }

                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(currency, { currency = it.take(4) }, label = { Text("Currency") }, singleLine = true, modifier = Modifier.weight(0.7f))
                        OutlinedTextField(
                            gstRate,
                            { gstRate = sanitizeDecimalInput(it) },
                            label = { Text("GST % (Total)") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            singleLine = true,
                            modifier = Modifier.weight(1.3f)
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            serviceChg,
                            { serviceChg = sanitizeDecimalInput(it) },
                            label = { Text("Service Chg %") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            packingChg,
                            { packingChg = sanitizeDecimalInput(it) },
                            label = { Text("Parcel Fee ($currency)") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    OutlinedTextField(
                        presetsStr,
                        { presetsStr = it },
                        label = { Text("Discount % Presets (comma separated)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    SettingSwitchRow("Prices Include GST (Inclusive)", gstInclusive) { gstInclusive = it }
                    SettingSwitchRow("Auto Round-Off Grand Total", roundOff) { roundOff = it }
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    Text("Accepted Payment Modes", style = MaterialTheme.typography.labelLarge, color = InkPrimary)
                    SettingSwitchRow("Accept Cash", acceptCash) { acceptCash = it }
                    SettingSwitchRow("Accept UPI", acceptUpi) { acceptUpi = it }
                    SettingSwitchRow("Accept Card", acceptCard) { acceptCard = it }
                    Button(
                        onClick = {
                            if (!acceptCash && !acceptUpi && !acceptCard) {
                                Toast.makeText(context, "Keep at least one payment mode enabled", Toast.LENGTH_SHORT).show()
                                return@Button
                            }
                            val presets = presetsStr.split(",").mapNotNull { it.trim().toLongOrNull() }.filter { it in 1..100 }.take(10)
                            onUpdateConfig(
                                mapOf(
                                    "currencySymbol" to currency.trim().ifBlank { "₹" },
                                    "gstRatePercent" to (gstRate.toDoubleOrNull() ?: 0.0).coerceIn(0.0, 40.0),
                                    "gstInclusive" to gstInclusive,
                                    "serviceChargePercent" to (serviceChg.toDoubleOrNull() ?: 0.0).coerceIn(0.0, 30.0),
                                    "packingCharge" to (packingChg.toDoubleOrNull() ?: 0.0).coerceIn(0.0, 5000.0),
                                    "roundOffEnabled" to roundOff,
                                    "discountPresets" to presets,
                                    "acceptCash" to acceptCash,
                                    "acceptUpi" to acceptUpi,
                                    "acceptCard" to acceptCard
                                ),
                                "Tax & sales settings updated"
                            )
                        },
                        modifier = Modifier.fillMaxWidth().height(48.dp)
                    ) { Text("Save Tax & Sales Settings") }
                }
            }
        }

        // 3. Bluetooth Thermal Printer (KOT & BILL)
        item {
            SettingsAccordion(
                title = "Bluetooth Thermal Printer",
                subtitle = "${config.paperWidthMm}mm ESC/POS • ${config.kotPrinterName.ifBlank { "No printer picked" }}",
                icon = Icons.Rounded.Print,
                expanded = expandedSection == "PRINTER",
                testTag = "settings_section_printer",
                onToggle = { expandedSection = if (expandedSection == "PRINTER") "" else "PRINTER" }
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = {
                                if (requiredBluetoothPermissions.isNotEmpty()) {
                                    permissionLauncher.launch(requiredBluetoothPermissions)
                                } else {
                                    onRefreshPrinters()
                                }
                            },
                            modifier = Modifier.weight(1f).height(48.dp).testTag("scan_printers_button")
                        ) {
                            Icon(Icons.Rounded.Bluetooth, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Load Paired")
                        }
                        if (config.kotPrinterAddress.isNotBlank() || config.billPrinterAddress.isNotBlank()) {
                            OutlinedButton(
                                onClick = {
                                    onUpdateConfig(
                                        mapOf(
                                            "kotPrinterName" to "",
                                            "kotPrinterAddress" to "",
                                            "billPrinterName" to "",
                                            "billPrinterAddress" to ""
                                        ),
                                        "Saved printer cleared"
                                    )
                                },
                                modifier = Modifier.height(48.dp)
                            ) {
                                Text("Clear")
                            }
                        }
                    }

                    if (printerStatusMessage.isNotBlank()) {
                        Text(printerStatusMessage, style = MaterialTheme.typography.bodySmall, color = InkSecondary)
                    }

                    if (pairedPrinters.isNotEmpty()) {
                        Text("Select KOT Printer", style = MaterialTheme.typography.labelLarge, color = InkPrimary)
                        pairedPrinters.forEach { dev ->
                            val selected = config.kotPrinterAddress == dev.address
                            Surface(
                                color = if (selected) MaterialTheme.colorScheme.primaryContainer else CharcoalElevated,
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        val updates = mutableMapOf<String, Any>(
                                            "kotPrinterName" to dev.name,
                                            "kotPrinterAddress" to dev.address
                                        )
                                        if (!config.separatePrinters) {
                                            updates["billPrinterName"] = dev.name
                                            updates["billPrinterAddress"] = dev.address
                                        }
                                        onUpdateConfig(updates, "Selected ${dev.name}")
                                    }
                            ) {
                                Row(
                                    modifier = Modifier.padding(12.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column {
                                        Text(dev.name, color = InkPrimary, fontWeight = FontWeight.SemiBold)
                                        Text(dev.address, style = MaterialTheme.typography.bodySmall, color = InkSecondary)
                                    }
                                    if (selected) {
                                        Text("ACTIVE", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)
                                    }
                                }
                            }
                        }

                        if (config.separatePrinters) {
                            Spacer(Modifier.height(4.dp))
                            Text("Select Bill Printer", style = MaterialTheme.typography.labelLarge, color = InkPrimary)
                            pairedPrinters.forEach { dev ->
                                val selected = config.billPrinterAddress == dev.address
                                FilterChip(
                                    selected = selected,
                                    onClick = {
                                        onUpdateConfig(
                                            mapOf("billPrinterName" to dev.name, "billPrinterAddress" to dev.address),
                                            "Bill printer: ${dev.name}"
                                        )
                                    },
                                    label = { Text("${dev.name} (${dev.address.takeLast(5)})") }
                                )
                            }
                        }
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    Text("Paper Width", style = MaterialTheme.typography.labelLarge, color = InkPrimary)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(58L to "58mm (2 inch)", 80L to "80mm (3 inch)").forEach { (w, label) ->
                            FilterChip(
                                selected = config.paperWidthMm == w,
                                onClick = { onUpdateConfig(mapOf("paperWidthMm" to w), "Paper width: ${w}mm") },
                                label = { Text(label) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                    selectedLabelColor = MaterialTheme.colorScheme.primary
                                )
                            )
                        }
                    }

                    Text("Copies per Print", style = MaterialTheme.typography.labelLarge, color = InkPrimary)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(1L, 2L, 3L).forEach { count ->
                            FilterChip(
                                selected = config.printCopies == count,
                                onClick = { onUpdateConfig(mapOf("printCopies" to count), "Copies: $count") },
                                label = { Text("$count×") }
                            )
                        }
                    }

                    SettingSwitchRow("Use Separate KOT & Bill Printers", config.separatePrinters) {
                        onUpdateConfig(mapOf("separatePrinters" to it), null)
                    }
                    SettingSwitchRow("Auto-Cut Paper After Print", config.autoCut) {
                        onUpdateConfig(mapOf("autoCut" to it), null)
                    }
                    SettingSwitchRow("Kick Cash Drawer on Bill Print", config.openCashDrawer) {
                        onUpdateConfig(mapOf("openCashDrawer" to it), null)
                    }
                    SettingSwitchRow("Show CGST / SGST Breakup", config.showGstBreakdown) {
                        onUpdateConfig(mapOf("showGstBreakdown" to it), null)
                    }
                    SettingSwitchRow("Show FSSAI License on Bill", config.showFssai) {
                        onUpdateConfig(mapOf("showFssai" to it), null)
                    }
                    SettingSwitchRow("Show Website URL on Bill", config.showWebsiteUrl) {
                        onUpdateConfig(mapOf("showWebsiteUrl" to it), null)
                    }
                    SettingSwitchRow("Show Kitchen Notes on KOT", config.showKotNotes) {
                        onUpdateConfig(mapOf("showKotNotes" to it), null)
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick = onTestKot, modifier = Modifier.weight(1f).height(48.dp)) {
                            Text("Test KOT")
                        }
                        OutlinedButton(onClick = onTestBill, modifier = Modifier.weight(1f).height(48.dp)) {
                            Text("Test Bill")
                        }
                    }
                }
            }
        }

        // 4. Menu & Category Manager
        item {
            SettingsAccordion(
                title = "Menu & Categories",
                subtitle = "${categories.size} categories • ${menuItems.size} dishes",
                icon = Icons.Rounded.RestaurantMenu,
                expanded = expandedSection == "MENU",
                testTag = "settings_section_menu",
                onToggle = { expandedSection = if (expandedSection == "MENU") "" else "MENU" }
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(onClick = { showNewDish = true }, modifier = Modifier.weight(1f).height(48.dp)) {
                            Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Add Dish")
                        }
                        OutlinedButton(onClick = { showNewCategory = true }, modifier = Modifier.weight(1f).height(48.dp)) {
                            Text("+ Category")
                        }
                    }

                    Text("Categories", style = MaterialTheme.typography.labelLarge, color = InkSecondary)
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        categories.forEach { cat ->
                            FilterChip(
                                selected = false,
                                onClick = { editingCategory = cat },
                                label = { Text(cat.name) },
                                trailingIcon = {
                                    Icon(
                                        Icons.Rounded.Edit,
                                        contentDescription = "Edit ${cat.name}",
                                        modifier = Modifier.size(15.dp)
                                    )
                                }
                            )
                        }
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    Text("Dishes (tap to edit • toggle stock)", style = MaterialTheme.typography.labelLarge, color = InkSecondary)
                    menuItems.forEach { item ->
                        Surface(
                            color = CharcoalElevated,
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { editingDish = item }
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(modifier = Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
                                    VegNonVegDot(veg = item.veg)
                                    Spacer(Modifier.width(8.dp))
                                    Column {
                                        Text(item.name, style = MaterialTheme.typography.bodyMedium, color = InkPrimary, fontWeight = FontWeight.Medium)
                                        Text(
                                            formatMoney(item.price, config.currencySymbol, false) +
                                                if (item.halfPrice > 0.0) " / Half ${formatMoney(item.halfPrice, config.currencySymbol, false)}" else "",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = InkSecondary
                                        )
                                    }
                                }
                                Switch(checked = item.available, onCheckedChange = { onToggleItemStock(item) })
                            }
                        }
                    }

                    OutlinedButton(
                        onClick = { showReseedConfirm = true },
                        modifier = Modifier.fillMaxWidth().height(48.dp)
                    ) {
                        Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Restore Default North Indian Menu")
                    }
                }
            }
        }

        // 5. Tables & Floor Layout
        item {
            SettingsAccordion(
                title = "Tables & Floor Zones",
                subtitle = "${tables.size} configured tables",
                icon = Icons.Rounded.TableRestaurant,
                expanded = expandedSection == "TABLES",
                testTag = "settings_section_tables",
                onToggle = { expandedSection = if (expandedSection == "TABLES") "" else "TABLES" }
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = { showNewTable = true }, modifier = Modifier.fillMaxWidth().height(48.dp)) {
                        Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Add New Table")
                    }
                    tables.forEach { tbl ->
                        Surface(
                            color = CharcoalElevated,
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column {
                                    Text("${tbl.code} • ${tbl.name}", style = MaterialTheme.typography.titleSmall, color = InkPrimary)
                                    Text("${tbl.zone} • ${tbl.capacity} seats", style = MaterialTheme.typography.bodySmall, color = InkSecondary)
                                }
                                IconButton(onClick = { editingTable = tbl }) {
                                    Icon(Icons.Rounded.Edit, contentDescription = "Edit ${tbl.code}", tint = MaterialTheme.colorScheme.primary)
                                }
                            }
                        }
                    }
                }
            }
        }

        // 6. Display & Workflow
        item {
            SettingsAccordion(
                title = "Appearance & Workflow",
                subtitle = "Charcoal Dark • ${config.accentKey.lowercase().replaceFirstChar { it.uppercase() }} accent",
                icon = Icons.Rounded.Palette,
                expanded = expandedSection == "DISPLAY",
                testTag = "settings_section_display",
                onToggle = { expandedSection = if (expandedSection == "DISPLAY") "" else "DISPLAY" }
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text("Accent Highlight", style = MaterialTheme.typography.labelLarge, color = InkPrimary)
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        AccentSwatch("AMBER", "Saffron", SaffronAmber, config.accentKey == "AMBER") {
                            onUpdateConfig(mapOf("accentKey" to "AMBER"), "Accent: Saffron Amber")
                        }
                        AccentSwatch("CORAL", "Tandoori", TandooriCoral, config.accentKey == "CORAL") {
                            onUpdateConfig(mapOf("accentKey" to "CORAL"), "Accent: Tandoori Coral")
                        }
                        AccentSwatch("EMERALD", "Mint", EmeraldHerb, config.accentKey == "EMERALD") {
                            onUpdateConfig(mapOf("accentKey" to "EMERALD"), "Accent: Emerald Mint")
                        }
                    }
                    Text("Card Grid Density", style = MaterialTheme.typography.labelLarge, color = InkPrimary)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf("COMPACT" to "Compact", "COMFORTABLE" to "Comfortable").forEach { (key, label) ->
                            FilterChip(
                                selected = config.gridDensity == key,
                                onClick = { onUpdateConfig(mapOf("gridDensity" to key), "Density: $label") },
                                label = { Text(label) }
                            )
                        }
                    }
                    SettingSwitchRow("Haptic Feedback on Taps", config.hapticEnabled) {
                        onUpdateConfig(mapOf("hapticEnabled" to it), null)
                    }
                    SettingSwitchRow("Sound Alert on KOT / Settle", config.soundEnabled) {
                        onUpdateConfig(mapOf("soundEnabled" to it), null)
                    }
                }
            }
        }

        // 7. License, Support & On-Device Storage
        item {
            SettingsAccordion(
                title = "License & Support",
                subtitle = "${syncStatus.label} • ${LicenseManager.OWNER_EMAIL}",
                icon = Icons.Rounded.CloudDone,
                expanded = expandedSection == "LICENSE",
                testTag = "settings_section_license",
                onToggle = { expandedSection = if (expandedSection == "LICENSE") "" else "LICENSE" }
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        "Storage mode: On-Device (${syncStatus.label}). All tables, orders, KOTs, bills, and settings are saved locally on this phone with zero sign-in required.",
                        style = MaterialTheme.typography.bodySmall,
                        color = InkSecondary
                    )
                    Surface(
                        color = CharcoalElevated,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(start = 12.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Device Code", style = MaterialTheme.typography.labelSmall, color = InkSecondary)
                                Text(deviceCode, style = MaterialTheme.typography.bodyMedium, color = InkPrimary, fontWeight = FontWeight.SemiBold)
                            }
                            IconButton(onClick = {
                                clipboard.setText(AnnotatedString(deviceCode))
                                Toast.makeText(context, "Device Code copied", Toast.LENGTH_SHORT).show()
                            }) {
                                Icon(Icons.Rounded.ContentCopy, contentDescription = "Copy Device Code", tint = MaterialTheme.colorScheme.primary)
                            }
                        }
                    }
                    Surface(
                        color = CharcoalElevated,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(start = 12.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("UPI Payment ID", style = MaterialTheme.typography.labelSmall, color = InkSecondary)
                                Text(LicenseManager.OWNER_UPI_ID, style = MaterialTheme.typography.bodyMedium, color = InkPrimary, fontWeight = FontWeight.SemiBold)
                            }
                            IconButton(onClick = {
                                clipboard.setText(AnnotatedString(LicenseManager.OWNER_UPI_ID))
                                Toast.makeText(context, "UPI ID copied", Toast.LENGTH_SHORT).show()
                            }) {
                                Icon(Icons.Rounded.ContentCopy, contentDescription = "Copy UPI ID", tint = MaterialTheme.colorScheme.primary)
                            }
                        }
                    }
                    Surface(
                        color = CharcoalElevated,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(start = 12.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Support Email", style = MaterialTheme.typography.labelSmall, color = InkSecondary)
                                Text(LicenseManager.OWNER_EMAIL, style = MaterialTheme.typography.bodyMedium, color = InkPrimary, fontWeight = FontWeight.SemiBold)
                            }
                            Row {
                                IconButton(onClick = {
                                    clipboard.setText(AnnotatedString(LicenseManager.OWNER_EMAIL))
                                    Toast.makeText(context, "Email copied", Toast.LENGTH_SHORT).show()
                                }) {
                                    Icon(Icons.Rounded.ContentCopy, contentDescription = "Copy Support Email", tint = MaterialTheme.colorScheme.primary)
                                }
                                IconButton(onClick = {
                                    val emailIntent = Intent(Intent.ACTION_SENDTO, Uri.parse("mailto:${LicenseManager.OWNER_EMAIL}")).apply {
                                        putExtra(Intent.EXTRA_SUBJECT, "Chopal POS Support - $deviceCode")
                                    }
                                    runCatching {
                                        context.startActivity(Intent.createChooser(emailIntent, "Email Support"))
                                    }.onFailure {
                                        Toast.makeText(context, "No email app found", Toast.LENGTH_SHORT).show()
                                    }
                                }) {
                                    Icon(Icons.Rounded.Email, contentDescription = "Email Support", tint = MaterialTheme.colorScheme.primary)
                                }
                            }
                        }
                    }
                    Button(
                        onClick = onLockApp,
                        colors = ButtonDefaults.buttonColors(containerColor = DangerRed, contentColor = Color.Black),
                        modifier = Modifier.fillMaxWidth().height(48.dp).testTag("lock_app_button")
                    ) {
                        Icon(Icons.Rounded.Lock, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Lock / Activation Screen", fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }

    if (showNewCategory || editingCategory != null) {
        CategoryEditorDialog(
            existing = editingCategory,
            defaultSortOrder = categories.size.toLong(),
            onSave = onSaveCategory,
            onDelete = if (editingCategory != null) onDeleteCategory else null,
            onDismiss = {
                showNewCategory = false
                editingCategory = null
            }
        )
    }

    if (showNewDish || editingDish != null) {
        MenuItemEditorDialog(
            existing = editingDish,
            categories = categories,
            currency = config.currencySymbol,
            defaultSortOrder = menuItems.size.toLong() + 1L,
            onSave = onSaveMenuItem,
            onDelete = if (editingDish != null) onDeleteMenuItem else null,
            onDismiss = {
                showNewDish = false
                editingDish = null
            }
        )
    }

    if (showNewTable || editingTable != null) {
        TableEditorDialog(
            existing = editingTable,
            onSave = onSaveTable,
            onDelete = if (editingTable != null) onDeleteTable else null,
            onDismiss = {
                showNewTable = false
                editingTable = null
            }
        )
    }

    if (showReseedConfirm) {
        AlertDialog(
            onDismissRequest = { showReseedConfirm = false },
            containerColor = CharcoalCard,
            title = { Text("Restore Default Menu?", color = InkPrimary) },
            text = {
                Text(
                    "Default North Indian categories and dishes will be restored, overwriting matching default dish names and prices. Custom dishes you added will be kept.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = InkSecondary
                )
            },
            confirmButton = {
                Button(onClick = {
                    showReseedConfirm = false
                    onReseedMenu()
                }) { Text("Restore") }
            },
            dismissButton = {
                TextButton(onClick = { showReseedConfirm = false }) { Text("Cancel") }
            }
        )
    }
}

@Composable
private fun SettingsAccordion(
    title: String,
    subtitle: String,
    icon: ImageVector,
    expanded: Boolean,
    testTag: String,
    onToggle: () -> Unit,
    content: @Composable () -> Unit
) {
    Surface(
        color = CharcoalCard,
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier
            .fillMaxWidth()
            .border(
                1.dp,
                if (expanded) MaterialTheme.colorScheme.primary.copy(alpha = 0.5f) else MaterialTheme.colorScheme.outlineVariant,
                RoundedCornerShape(16.dp)
            )
    ) {
        Column {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(onClick = onToggle)
                    .padding(14.dp)
                    .testTag(testTag),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(MaterialTheme.colorScheme.primaryContainer),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
                }
                Spacer(Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(title, style = MaterialTheme.typography.titleMedium, color = InkPrimary)
                    Text(subtitle, style = MaterialTheme.typography.bodySmall, color = InkSecondary, maxLines = 1)
                }
                Icon(
                    imageVector = if (expanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                    contentDescription = if (expanded) "Collapse" else "Expand",
                    tint = InkSecondary
                )
            }
            AnimatedVisibility(visible = expanded) {
                Column(modifier = Modifier.padding(start = 14.dp, end = 14.dp, bottom = 14.dp)) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    Spacer(Modifier.height(12.dp))
                    content()
                }
            }
        }
    }
}

@Composable
private fun SettingSwitchRow(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, style = MaterialTheme.typography.bodyMedium, color = InkPrimary, modifier = Modifier.weight(1f))
        Switch(checked = checked, onCheckedChange = onChange)
    }
}

@Composable
private fun AccentSwatch(
    key: String,
    label: String,
    color: Color,
    selected: Boolean,
    onClick: () -> Unit
) {
    Surface(
        color = if (selected) color.copy(alpha = 0.2f) else CharcoalElevated,
        shape = RoundedCornerShape(12.dp),
        modifier = Modifier
            .border(if (selected) 2.dp else 1.dp, if (selected) color else MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(12.dp))
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .testTag("accent_swatch_${key.lowercase()}")
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(modifier = Modifier.size(16.dp).clip(CircleShape).background(color))
            Spacer(Modifier.width(6.dp))
            Text(label, style = MaterialTheme.typography.labelMedium, color = InkPrimary)
        }
    }
}
