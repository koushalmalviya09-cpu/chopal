package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.data.model.DiscountType
import com.example.data.model.MenuItem
import com.example.data.model.PaymentMode
import com.example.data.model.RestaurantConfig
import com.example.data.model.formatMoney
import com.example.data.model.sanitizeDecimalInput
import java.util.Locale
import kotlin.math.abs
import com.example.ui.theme.CharcoalCard
import com.example.ui.theme.InkPrimary
import com.example.ui.theme.InkSecondary
import com.example.ui.theme.MonoPriceLarge
import com.example.ui.theme.MonoPriceMedium

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CustomizeDishDialog(
    item: MenuItem,
    currency: String,
    onAdd: (portion: String, modifiers: List<String>, note: String) -> Unit,
    onDismiss: () -> Unit
) {
    var portion by remember(item.id) { mutableStateOf("Full") }
    val selectedMods = remember(item.id) { mutableStateListOf<String>() }
    var note by remember(item.id) { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = CharcoalCard,
        title = {
            Column {
                Text(item.name, color = InkPrimary)
                Text(
                    if (item.description.isNotBlank()) item.description else "Customize dish before adding to cart",
                    style = MaterialTheme.typography.bodySmall,
                    color = InkSecondary
                )
            }
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                if (item.halfPrice > 0.0) {
                    Text("Portion Size", style = MaterialTheme.typography.labelLarge, color = InkPrimary)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(
                            selected = portion == "Full",
                            onClick = { portion = "Full" },
                            label = { Text("Full • ${formatMoney(item.price, currency, false)}") }
                        )
                        FilterChip(
                            selected = portion == "Half",
                            onClick = { portion = "Half" },
                            label = { Text("Half • ${formatMoney(item.halfPrice, currency, false)}") }
                        )
                    }
                }

                if (item.modifiers.isNotEmpty()) {
                    Text("Add-ons & Preferences", style = MaterialTheme.typography.labelLarge, color = InkPrimary)
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        item.modifiers.forEach { mod ->
                            val isSelected = selectedMods.contains(mod)
                            FilterChip(
                                selected = isSelected,
                                onClick = {
                                    if (isSelected) selectedMods.remove(mod) else selectedMods.add(mod)
                                },
                                label = { Text(mod) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                    selectedLabelColor = MaterialTheme.colorScheme.primary
                                )
                            )
                        }
                    }
                }

                OutlinedTextField(
                    value = note,
                    onValueChange = { note = it.take(120) },
                    label = { Text("Kitchen Note (e.g., Less oil, Extra hot)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            val activePrice = if (portion == "Half" && item.halfPrice > 0.0) item.halfPrice else item.price
            Button(
                onClick = { onAdd(portion, selectedMods.toList(), note) },
                modifier = Modifier.testTag("confirm_custom_dish")
            ) {
                Text("Add • ${formatMoney(activePrice, currency, false)}")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@Composable
fun DiscountDialog(
    currentType: DiscountType,
    currentValue: Double,
    config: RestaurantConfig,
    onApply: (DiscountType, Double) -> Unit,
    onDismiss: () -> Unit
) {
    var type by remember(currentType, currentValue) { mutableStateOf(if (currentType == DiscountType.NONE) DiscountType.PERCENT else currentType) }
    var textValue by remember(currentType, currentValue) {
        mutableStateOf(if (currentValue > 0.0) currentValue.toString().removeSuffix(".0") else "")
    }
    val parsedValue = textValue.toDoubleOrNull() ?: 0.0
    val percentOutOfRange = type == DiscountType.PERCENT && parsedValue > 100.0

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = CharcoalCard,
        title = { Text("Apply Discount", color = InkPrimary) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = type == DiscountType.PERCENT,
                        onClick = { type = DiscountType.PERCENT },
                        label = { Text("Percent %") }
                    )
                    FilterChip(
                        selected = type == DiscountType.FLAT,
                        onClick = { type = DiscountType.FLAT },
                        label = { Text("Flat ${config.currencySymbol}") }
                    )
                }

                if (type == DiscountType.PERCENT && config.discountPresets.isNotEmpty()) {
                    Text("Quick Presets", style = MaterialTheme.typography.labelMedium, color = InkSecondary)
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        config.discountPresets.forEach { preset ->
                            OutlinedButton(
                                onClick = { textValue = preset.toString() },
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                modifier = Modifier.height(48.dp)
                            ) {
                                Text("$preset%")
                            }
                        }
                    }
                }

                OutlinedTextField(
                    value = textValue,
                    onValueChange = { raw -> textValue = sanitizeDecimalInput(raw) },
                    label = {
                        Text(if (type == DiscountType.PERCENT) "Discount %" else "Discount (${config.currencySymbol})")
                    },
                    isError = percentOutOfRange,
                    supportingText = if (percentOutOfRange) {
                        { Text("Percentage discount cannot exceed 100%") }
                    } else null,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                enabled = !percentOutOfRange,
                onClick = {
                    val parsed = textValue.toDoubleOrNull() ?: 0.0
                    if (parsed <= 0.0) onApply(DiscountType.NONE, 0.0)
                    else onApply(type, parsed)
                    onDismiss()
                }
            ) {
                Text("Apply")
            }
        },
        dismissButton = {
            Row {
                TextButton(onClick = {
                    onApply(DiscountType.NONE, 0.0)
                    onDismiss()
                }) { Text("Clear") }
                TextButton(onClick = onDismiss) { Text("Cancel") }
            }
        }
    )
}

@Composable
fun CustomerDetailsDialog(
    name: String,
    phone: String,
    externalRef: String,
    notes: String,
    showRefField: Boolean,
    onSave: (String, String, String, String) -> Unit,
    onDismiss: () -> Unit
) {
    var cName by remember(name, phone, externalRef, notes) { mutableStateOf(name) }
    var cPhone by remember(name, phone, externalRef, notes) { mutableStateOf(phone) }
    var cRef by remember(name, phone, externalRef, notes) { mutableStateOf(externalRef) }
    var cNotes by remember(name, phone, externalRef, notes) { mutableStateOf(notes) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = CharcoalCard,
        title = { Text(if (showRefField) "Website / Guest Details" else "Guest & Order Note", color = InkPrimary) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = cName,
                    onValueChange = { cName = it.take(80) },
                    label = { Text("Customer Name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = cPhone,
                    onValueChange = { cPhone = it.take(25) },
                    label = { Text("Phone Number") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                if (showRefField) {
                    OutlinedTextField(
                        value = cRef,
                        onValueChange = { cRef = it.take(60) },
                        label = { Text("Website Order ID / Ref #") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                OutlinedTextField(
                    value = cNotes,
                    onValueChange = { cNotes = it.take(200) },
                    label = { Text("Order Notes / Delivery Info") },
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(onClick = {
                onSave(cName.trim(), cPhone.trim(), cRef.trim(), cNotes.trim())
                onDismiss()
            }) { Text("Save") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettlePaymentDialog(
    grandTotal: Double,
    config: RestaurantConfig,
    onConfirm: (PaymentMode, Double, Double, Double) -> Unit,
    onDismiss: () -> Unit
) {
    val modes = remember(config) {
        buildList {
            if (config.acceptCash) add(PaymentMode.CASH)
            if (config.acceptUpi) add(PaymentMode.UPI)
            if (config.acceptCard) add(PaymentMode.CARD)
            if (size >= 2) add(PaymentMode.SPLIT)
            if (isEmpty()) add(PaymentMode.CASH)
        }
    }
    val formattedTotal = remember(grandTotal) {
        String.format(Locale.US, "%.2f", grandTotal.coerceAtLeast(0.0)).removeSuffix(".00")
    }
    var selectedMode by remember(grandTotal, modes) { mutableStateOf(modes.first()) }
    var cashStr by remember(grandTotal) { mutableStateOf(formattedTotal) }
    var upiStr by remember(grandTotal) { mutableStateOf("0") }
    var cardStr by remember(grandTotal) { mutableStateOf("0") }

    val cashVal = (cashStr.toDoubleOrNull() ?: 0.0).let { if (it.isFinite() && it >= 0.0) it else 0.0 }
    val upiVal = (upiStr.toDoubleOrNull() ?: 0.0).let { if (it.isFinite() && it >= 0.0) it else 0.0 }
    val cardVal = (cardStr.toDoubleOrNull() ?: 0.0).let { if (it.isFinite() && it >= 0.0) it else 0.0 }
    val splitTotal = cashVal + upiVal + cardVal
    val splitBalanced = grandTotal >= 0.0 && abs(splitTotal - grandTotal) < 0.01

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = CharcoalCard,
        title = {
            Column {
                Text("Settle Bill", color = InkPrimary)
                Spacer(Modifier.height(4.dp))
                Text(
                    formatMoney(grandTotal, config.currencySymbol),
                    style = MonoPriceLarge,
                    color = MaterialTheme.colorScheme.primary
                )
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("Payment Mode", style = MaterialTheme.typography.labelLarge, color = InkPrimary)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    modes.forEach { mode ->
                        FilterChip(
                            selected = selectedMode == mode,
                            onClick = {
                                selectedMode = mode
                                if (mode == PaymentMode.SPLIT) {
                                    val half = grandTotal / 2.0
                                    cashStr = String.format(Locale.US, "%.2f", half)
                                    upiStr = String.format(Locale.US, "%.2f", grandTotal - half)
                                    cardStr = "0"
                                }
                            },
                            label = { Text(mode.label) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                selectedLabelColor = MaterialTheme.colorScheme.primary
                            )
                        )
                    }
                }

                if (selectedMode == PaymentMode.CASH) {
                    var tendered by remember(grandTotal) { mutableStateOf(formattedTotal) }
                    val tenderedVal = (tendered.toDoubleOrNull() ?: 0.0).let { if (it.isFinite() && it >= 0.0) it else 0.0 }
                    val change = (tenderedVal - grandTotal).coerceAtLeast(0.0)
                    OutlinedTextField(
                        value = tendered,
                        onValueChange = { tendered = sanitizeDecimalInput(it) },
                        label = { Text("Cash Received (${config.currencySymbol})") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("Change to Return", color = InkSecondary, style = MaterialTheme.typography.bodyMedium)
                        Text(formatMoney(change, config.currencySymbol), color = MaterialTheme.colorScheme.tertiary, style = MonoPriceMedium)
                    }
                }

                if (selectedMode == PaymentMode.SPLIT) {
                    OutlinedTextField(
                        value = cashStr,
                        onValueChange = { cashStr = sanitizeDecimalInput(it) },
                        label = { Text("Cash (${config.currencySymbol})") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = upiStr,
                        onValueChange = { upiStr = sanitizeDecimalInput(it) },
                        label = { Text("UPI (${config.currencySymbol})") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = cardStr,
                        onValueChange = { cardStr = sanitizeDecimalInput(it) },
                        label = { Text("Card (${config.currencySymbol})") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("Remaining", style = MaterialTheme.typography.bodyMedium, color = InkSecondary)
                        Text(
                            formatMoney(grandTotal - splitTotal, config.currencySymbol),
                            style = MonoPriceMedium,
                            color = if (splitBalanced) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.error
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                enabled = selectedMode != PaymentMode.SPLIT || splitBalanced,
                onClick = {
                    when (selectedMode) {
                        PaymentMode.CASH -> onConfirm(PaymentMode.CASH, grandTotal, 0.0, 0.0)
                        PaymentMode.UPI -> onConfirm(PaymentMode.UPI, 0.0, grandTotal, 0.0)
                        PaymentMode.CARD -> onConfirm(PaymentMode.CARD, 0.0, 0.0, grandTotal)
                        PaymentMode.SPLIT -> onConfirm(PaymentMode.SPLIT, cashVal, upiVal, cardVal)
                    }
                },
                modifier = Modifier.testTag("confirm_settle_button")
            ) {
                Text("Mark Paid & Print")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}
