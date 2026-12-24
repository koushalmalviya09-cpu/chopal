package com.example.ui.screens

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.data.model.DiningTable
import com.example.data.model.MenuCategory
import com.example.data.model.MenuItem
import com.example.data.model.PrepStation
import com.example.data.model.sanitizeDecimalInput
import com.example.ui.theme.CharcoalCard
import com.example.ui.theme.InkPrimary
import com.example.ui.theme.InkSecondary

@Composable
fun CategoryEditorDialog(
    existing: MenuCategory?,
    defaultSortOrder: Long,
    onSave: (id: String?, name: String, station: String, sortOrder: Long) -> Unit,
    onDelete: ((String) -> Unit)? = null,
    onDismiss: () -> Unit
) {
    var name by remember(existing?.id) { mutableStateOf(existing?.name ?: "") }
    var station by remember(existing?.id) { mutableStateOf(existing?.prepStation ?: PrepStation.KITCHEN.name) }
    var sortText by remember(existing?.id) { mutableStateOf((existing?.sortOrder ?: defaultSortOrder).toString()) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = CharcoalCard,
        title = { Text(if (existing == null) "Add Category" else "Edit Category", color = InkPrimary) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it.take(50) },
                    label = { Text("Category Name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Text("Kitchen Station", style = MaterialTheme.typography.labelMedium, color = InkSecondary)
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    PrepStation.entries.forEach { st ->
                        FilterChip(
                            selected = station == st.name,
                            onClick = { station = st.name },
                            label = { Text(st.label) }
                        )
                    }
                }
                OutlinedTextField(
                    value = sortText,
                    onValueChange = { sortText = it.filter { c -> c.isDigit() } },
                    label = { Text("Display Order") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                enabled = name.isNotBlank(),
                onClick = {
                    val safeSort = (sortText.toLongOrNull() ?: defaultSortOrder).coerceIn(0L, 1000L)
                    onSave(existing?.id, name.trim(), station, safeSort)
                    onDismiss()
                }
            ) { Text("Save") }
        },
        dismissButton = {
            Row {
                if (existing != null && onDelete != null) {
                    TextButton(onClick = {
                        onDelete(existing.id)
                        onDismiss()
                    }) { Text("Delete", color = MaterialTheme.colorScheme.error) }
                }
                TextButton(onClick = onDismiss) { Text("Cancel") }
            }
        }
    )
}

@Composable
fun MenuItemEditorDialog(
    existing: MenuItem?,
    categories: List<MenuCategory>,
    currency: String,
    defaultSortOrder: Long,
    onSave: (
        id: String?,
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
    ) -> Unit,
    onDelete: ((String) -> Unit)? = null,
    onDismiss: () -> Unit
) {
    var name by remember(existing?.id) { mutableStateOf(existing?.name ?: "") }
    var categoryId by remember(existing?.id, categories) {
        mutableStateOf(
            existing?.categoryId?.takeIf { id -> categories.any { it.id == id } }
                ?: categories.firstOrNull()?.id.orEmpty()
        )
    }
    var description by remember(existing?.id) { mutableStateOf(existing?.description ?: "") }
    var priceStr by remember(existing?.id) { mutableStateOf(existing?.price?.toString()?.removeSuffix(".0") ?: "") }
    var halfPriceStr by remember(existing?.id) {
        mutableStateOf(if ((existing?.halfPrice ?: 0.0) > 0.0) existing!!.halfPrice.toString().removeSuffix(".0") else "")
    }
    var veg by remember(existing?.id) { mutableStateOf(existing?.veg ?: true) }
    var available by remember(existing?.id) { mutableStateOf(existing?.available ?: true) }
    var station by remember(existing?.id) { mutableStateOf(existing?.prepStation ?: PrepStation.KITCHEN.name) }
    var modifiersText by remember(existing?.id) { mutableStateOf(existing?.modifiers?.joinToString(", ") ?: "") }
    val parsedPrice = priceStr.toDoubleOrNull()
    val parsedHalfPrice = halfPriceStr.toDoubleOrNull() ?: 0.0
    val halfPriceInvalid = parsedPrice != null && parsedHalfPrice > 0.0 && parsedHalfPrice > parsedPrice

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = CharcoalCard,
        title = { Text(if (existing == null) "Add Menu Dish" else "Edit Menu Dish", color = InkPrimary) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it.take(80) },
                    label = { Text("Dish Name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Text("Category", style = MaterialTheme.typography.labelMedium, color = InkSecondary)
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    categories.forEach { cat ->
                        FilterChip(
                            selected = categoryId == cat.id,
                            onClick = { categoryId = cat.id },
                            label = { Text(cat.name) }
                        )
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = priceStr,
                        onValueChange = { priceStr = sanitizeDecimalInput(it) },
                        label = { Text("Full ($currency)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = halfPriceStr,
                        onValueChange = { halfPriceStr = sanitizeDecimalInput(it) },
                        label = { Text("Half ($currency)") },
                        isError = halfPriceInvalid,
                        supportingText = if (halfPriceInvalid) {
                            { Text("Must be ≤ Full price") }
                        } else null,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }
                OutlinedTextField(
                    value = description,
                    onValueChange = { description = it.take(200) },
                    label = { Text("Short Description") },
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = modifiersText,
                    onValueChange = { modifiersText = it },
                    label = { Text("Modifiers (comma separated)") },
                    placeholder = { Text("Less Spicy, Jain, Extra Butter") },
                    modifier = Modifier.fillMaxWidth()
                )
                Text("Prep Station", style = MaterialTheme.typography.labelMedium, color = InkSecondary)
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    PrepStation.entries.forEach { st ->
                        FilterChip(
                            selected = station == st.name,
                            onClick = { station = st.name },
                            label = { Text(st.label) }
                        )
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Vegetarian Dish", color = InkPrimary)
                    Switch(checked = veg, onCheckedChange = { veg = it })
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Available for Ordering", color = InkPrimary)
                    Switch(checked = available, onCheckedChange = { available = it })
                }
            }
        },
        confirmButton = {
            Button(
                enabled = name.isNotBlank() && categoryId.isNotBlank() && (parsedPrice ?: -1.0) >= 0.0 && !halfPriceInvalid,
                onClick = {
                    val mods = modifiersText.split(",").map { it.trim() }.filter { it.isNotEmpty() }
                    onSave(
                        existing?.id,
                        name.trim(),
                        categoryId,
                        description.trim(),
                        parsedPrice ?: 0.0,
                        parsedHalfPrice.coerceAtLeast(0.0),
                        veg,
                        available,
                        station,
                        mods,
                        existing?.sortOrder ?: defaultSortOrder
                    )
                    onDismiss()
                }
            ) { Text("Save") }
        },
        dismissButton = {
            Row {
                if (existing != null && onDelete != null) {
                    TextButton(onClick = {
                        onDelete(existing.id)
                        onDismiss()
                    }) { Text("Delete", color = MaterialTheme.colorScheme.error) }
                }
                TextButton(onClick = onDismiss) { Text("Cancel") }
            }
        }
    )
}

@Composable
fun TableEditorDialog(
    existing: DiningTable?,
    onSave: (id: String?, code: String, name: String, zone: String, capacity: Long) -> Unit,
    onDelete: ((String) -> Unit)? = null,
    onDismiss: () -> Unit
) {
    var code by remember(existing?.id) { mutableStateOf(existing?.code ?: "") }
    var name by remember(existing?.id) { mutableStateOf(existing?.name ?: "") }
    var zone by remember(existing?.id) { mutableStateOf(existing?.zone ?: "Main Hall") }
    var capStr by remember(existing?.id) { mutableStateOf((existing?.capacity ?: 4L).toString()) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = CharcoalCard,
        title = { Text(if (existing == null) "Add Table" else "Edit Table", color = InkPrimary) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = code,
                    onValueChange = { code = it.uppercase().take(12) },
                    label = { Text("Table Code (e.g., T8, C4)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it.take(40) },
                    label = { Text("Display Name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = zone,
                    onValueChange = { zone = it.take(36) },
                    label = { Text("Section / Zone") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    listOf("Main Hall", "Family Lounge", "Courtyard", "Takeaway").forEach { z ->
                        FilterChip(
                            selected = zone == z,
                            onClick = { zone = z },
                            label = { Text(z) }
                        )
                    }
                }
                OutlinedTextField(
                    value = capStr,
                    onValueChange = { capStr = it.filter { c -> c.isDigit() } },
                    label = { Text("Seat Capacity") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                enabled = code.isNotBlank(),
                onClick = {
                    onSave(existing?.id, code.trim(), name.trim(), zone.trim().ifBlank { "Main Hall" }, (capStr.toLongOrNull() ?: 4L).coerceIn(1L, 50L))
                    onDismiss()
                }
            ) { Text("Save") }
        },
        dismissButton = {
            Row {
                if (existing != null && onDelete != null) {
                    TextButton(onClick = {
                        onDelete(existing.id)
                        onDismiss()
                    }) { Text("Delete", color = MaterialTheme.colorScheme.error) }
                }
                TextButton(onClick = onDismiss) { Text("Cancel") }
            }
        }
    )
}
