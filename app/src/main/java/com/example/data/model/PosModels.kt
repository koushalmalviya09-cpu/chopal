package com.example.data.model

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp
import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.util.Calendar
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToLong

enum class PrepStation(val label: String) {
    TANDOOR("Tandoor"),
    KITCHEN("Main Kitchen"),
    BEVERAGES("Beverages");

    companion object {
        fun fromRaw(raw: String?): PrepStation =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: KITCHEN
    }
}

enum class TableStatus(val label: String) {
    AVAILABLE("Available"),
    OCCUPIED("Occupied"),
    BILLED("Bill Printed"),
    RESERVED("Reserved");

    companion object {
        fun fromRaw(raw: String?): TableStatus =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: AVAILABLE
    }
}

enum class OrderType(val label: String, val shortLabel: String) {
    DINE_IN("Dine-In", "Dine-In"),
    TAKEAWAY("Takeaway", "Parcel"),
    DELIVERY("Delivery", "Delivery"),
    WEBSITE("Website Order", "Web");

    companion object {
        fun fromRaw(raw: String?): OrderType =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: DINE_IN
    }
}

enum class OrderStatus(val label: String) {
    OPEN("Open"),
    PREPARING("Preparing"),
    READY("Ready"),
    BILLED("Billed"),
    SETTLED("Settled"),
    CANCELLED("Cancelled");

    companion object {
        fun fromRaw(raw: String?): OrderStatus =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: OPEN
    }
}

enum class DiscountType(val label: String) {
    NONE("No Discount"),
    PERCENT("Percent %"),
    FLAT("Flat Amount");

    companion object {
        fun fromRaw(raw: String?): DiscountType =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: NONE
    }
}

enum class PaymentMode(val label: String) {
    CASH("Cash"),
    UPI("UPI"),
    CARD("Card"),
    SPLIT("Split");

    companion object {
        fun fromRaw(raw: String?): PaymentMode =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: CASH
    }
}

@Keep
@IgnoreExtraProperties
data class RestaurantConfig(
    @DocumentId val id: String = "",
    val userId: String = "",
    val restaurantName: String = "Chopal",
    val tagline: String = "Royal North Indian Kitchen & Tandoor",
    val address: String = "14 Heritage Lane, MG Road, Indore",
    val phone: String = "+91 98765 43210",
    val gstin: String = "23AABCC1234D1Z5",
    val fssai: String = "11424001000456",
    val websiteUrl: String = "https://chopalrestaurant.com",
    val invoiceFooter: String = "Thank you for dining at Chopal! Visit us again.",
    val currencySymbol: String = "₹",
    val gstRatePercent: Double = 5.0,
    val gstInclusive: Boolean = false,
    val serviceChargePercent: Double = 0.0,
    val packingCharge: Double = 20.0,
    val roundOffEnabled: Boolean = true,
    val discountPresets: List<Long> = listOf(5L, 10L, 15L, 20L),
    val acceptCash: Boolean = true,
    val acceptUpi: Boolean = true,
    val acceptCard: Boolean = true,
    val kotPrinterName: String = "",
    val kotPrinterAddress: String = "",
    val billPrinterName: String = "",
    val billPrinterAddress: String = "",
    val separatePrinters: Boolean = false,
    val paperWidthMm: Long = 58L,
    val printCopies: Long = 1L,
    val autoCut: Boolean = true,
    val openCashDrawer: Boolean = false,
    val showGstBreakdown: Boolean = true,
    val showFssai: Boolean = true,
    val showWebsiteUrl: Boolean = true,
    val showKotNotes: Boolean = true,
    val accentKey: String = "AMBER",
    val gridDensity: String = "COMFORTABLE",
    val hapticEnabled: Boolean = true,
    val soundEnabled: Boolean = true,
    val nextOrderSeq: Long = 101L,
    val nextKotSeq: Long = 1L,
    val nextBillSeq: Long = 1001L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class MenuCategory(
    @DocumentId val id: String = "",
    val name: String = "",
    val sortOrder: Long = 0L,
    val prepStation: String = PrepStation.KITCHEN.name,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class MenuItem(
    @DocumentId val id: String = "",
    val name: String = "",
    val categoryId: String = "",
    val description: String = "",
    val price: Double = 0.0,
    val halfPrice: Double = 0.0,
    val veg: Boolean = true,
    val available: Boolean = true,
    val prepStation: String = PrepStation.KITCHEN.name,
    val modifiers: List<String> = emptyList(),
    val sortOrder: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class DiningTable(
    @DocumentId val id: String = "",
    val code: String = "",
    val name: String = "",
    val zone: String = "Main Hall",
    val capacity: Long = 4L,
    val status: String = TableStatus.AVAILABLE.name,
    val guests: Long = 0L,
    val activeOrderId: String = "",
    val occupiedSinceMillis: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

data class OrderLineItem(
    val lineId: String = "",
    val menuItemId: String = "",
    val name: String = "",
    val unitPrice: Double = 0.0,
    val quantity: Int = 1,
    val sentToKitchenQty: Int = 0,
    val veg: Boolean = true,
    val prepStation: String = PrepStation.KITCHEN.name,
    val portion: String = "Full",
    val modifiers: List<String> = emptyList(),
    val note: String = ""
) {
    val unsentQty: Int get() = (quantity - sentToKitchenQty).coerceAtLeast(0)
    val lineTotal: Double get() = unitPrice * quantity

    fun toMap(): Map<String, Any> = mapOf(
        "lineId" to lineId,
        "menuItemId" to menuItemId,
        "name" to name,
        "unitPrice" to unitPrice,
        "quantity" to quantity,
        "sentToKitchenQty" to sentToKitchenQty,
        "veg" to veg,
        "prepStation" to prepStation,
        "portion" to portion,
        "modifiers" to modifiers,
        "note" to note
    )

    companion object {
        @Suppress("UNCHECKED_CAST")
        fun fromMap(map: Map<String, Any?>): OrderLineItem {
            val qty = ((map["quantity"] as? Number)?.toInt() ?: 1).coerceIn(1, 999)
            val sent = ((map["sentToKitchenQty"] as? Number)?.toInt() ?: 0).coerceIn(0, qty)
            val price = safeFinite((map["unitPrice"] as? Number)?.toDouble() ?: 0.0, 0.0, 100000.0)
            return OrderLineItem(
                lineId = map["lineId"] as? String ?: "",
                menuItemId = map["menuItemId"] as? String ?: "",
                name = map["name"] as? String ?: "",
                unitPrice = price,
                quantity = qty,
                sentToKitchenQty = sent,
                veg = map["veg"] as? Boolean ?: true,
                prepStation = map["prepStation"] as? String ?: PrepStation.KITCHEN.name,
                portion = map["portion"] as? String ?: "Full",
                modifiers = (map["modifiers"] as? List<*>)?.mapNotNull { it as? String } ?: emptyList(),
                note = map["note"] as? String ?: ""
            )
        }
    }
}

data class KotBatch(
    val kotNumber: Long = 1L,
    val printedAtMillis: Long = 0L,
    val lines: List<String> = emptyList()
) {
    fun toMap(): Map<String, Any> = mapOf(
        "kotNumber" to kotNumber,
        "printedAtMillis" to printedAtMillis,
        "lines" to lines
    )

    companion object {
        fun fromMap(map: Map<String, Any?>): KotBatch = KotBatch(
            kotNumber = (map["kotNumber"] as? Number)?.toLong() ?: 1L,
            printedAtMillis = (map["printedAtMillis"] as? Number)?.toLong() ?: 0L,
            lines = (map["lines"] as? List<*>)?.mapNotNull { it as? String } ?: emptyList()
        )
    }
}

@Keep
@IgnoreExtraProperties
data class RestaurantOrder(
    @DocumentId val id: String = "",
    val orderNumber: Long = 101L,
    val orderType: String = OrderType.DINE_IN.name,
    val status: String = OrderStatus.OPEN.name,
    val tableId: String = "",
    val tableCode: String = "",
    val customerName: String = "",
    val customerPhone: String = "",
    val externalRef: String = "",
    val items: List<Map<String, Any>> = emptyList(),
    val kotBatches: List<Map<String, Any>> = emptyList(),
    val discountType: String = DiscountType.NONE.name,
    val discountValue: Double = 0.0,
    val gstRateApplied: Double = -1.0,
    val packingChargeApplied: Double = 0.0,
    val serviceChargeApplied: Double = 0.0,
    val subtotal: Double = 0.0,
    val discountAmount: Double = 0.0,
    val taxableAmount: Double = 0.0,
    val cgstAmount: Double = 0.0,
    val sgstAmount: Double = 0.0,
    val roundOffAmount: Double = 0.0,
    val grandTotal: Double = 0.0,
    val notes: String = "",
    val billNumber: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun parsedItems(): List<OrderLineItem> = items.map { OrderLineItem.fromMap(it) }
    fun parsedKotBatches(): List<KotBatch> = kotBatches.map { KotBatch.fromMap(it) }
    fun pendingKotCount(): Int = parsedItems().sumOf { it.unsentQty }
}

data class BillLineSummary(
    val name: String = "",
    val qty: Int = 1,
    val price: Double = 0.0,
    val amount: Double = 0.0
) {
    fun toMap(): Map<String, Any> = mapOf(
        "name" to name,
        "qty" to qty,
        "price" to price,
        "amount" to amount
    )

    companion object {
        fun fromMap(map: Map<String, Any?>): BillLineSummary = BillLineSummary(
            name = map["name"] as? String ?: "",
            qty = ((map["qty"] as? Number)?.toInt() ?: 1).coerceIn(0, 999),
            price = safeFinite((map["price"] as? Number)?.toDouble() ?: 0.0, 0.0, 100000.0),
            amount = safeFinite((map["amount"] as? Number)?.toDouble() ?: 0.0, 0.0, 10000000.0)
        )
    }
}

@Keep
@IgnoreExtraProperties
data class SettledBill(
    @DocumentId val id: String = "",
    val billNumber: String = "",
    val orderId: String = "",
    val orderNumber: Long = 0L,
    val orderType: String = OrderType.DINE_IN.name,
    val tableCode: String = "",
    val customerName: String = "",
    val customerPhone: String = "",
    val itemCount: Long = 0L,
    val itemsSummary: List<Map<String, Any>> = emptyList(),
    val subtotal: Double = 0.0,
    val discountAmount: Double = 0.0,
    val gstRateApplied: Double = -1.0,
    val packingCharge: Double = 0.0,
    val serviceCharge: Double = 0.0,
    val cgstAmount: Double = 0.0,
    val sgstAmount: Double = 0.0,
    val roundOffAmount: Double = 0.0,
    val grandTotal: Double = 0.0,
    val paymentMode: String = PaymentMode.CASH.name,
    val cashPaid: Double = 0.0,
    val upiPaid: Double = 0.0,
    val cardPaid: Double = 0.0,
    val status: String = "PAID",
    val voidReason: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun parsedSummary(): List<BillLineSummary> = itemsSummary.map { BillLineSummary.fromMap(it) }
}

data class BillCalculation(
    val subtotal: Double,
    val discountAmount: Double,
    val serviceCharge: Double,
    val packingCharge: Double,
    val taxableAmount: Double,
    val cgstAmount: Double,
    val sgstAmount: Double,
    val roundOffAmount: Double,
    val grandTotal: Double
)

object OrderCalculator {
    private fun round2(value: Double): Double {
        if (!value.isFinite()) return 0.0
        val rounded = (value * 100.0).roundToLong() / 100.0
        return if (rounded == 0.0) 0.0 else rounded
    }

    fun calculate(
        items: List<OrderLineItem>,
        orderType: OrderType,
        discountType: DiscountType,
        discountValue: Double,
        config: RestaurantConfig
    ): BillCalculation {
        val rawSubtotal = round2(
            items.sumOf { line ->
                val price = safeFinite(line.unitPrice, 0.0, 100000.0)
                val qty = line.quantity.coerceIn(0, 999)
                price * qty
            }
        )
        val safeDiscountVal = safeFinite(discountValue, 0.0, 1000000.0)
        val discount = when (discountType) {
            DiscountType.NONE -> 0.0
            DiscountType.PERCENT -> round2(rawSubtotal * (safeDiscountVal.coerceIn(0.0, 100.0) / 100.0))
            DiscountType.FLAT -> round2(safeDiscountVal.coerceIn(0.0, rawSubtotal))
        }
        val afterDiscount = (rawSubtotal - discount).coerceAtLeast(0.0)
        val safeServicePct = safeFinite(config.serviceChargePercent, 0.0, 30.0)
        val serviceCharge = if (orderType == OrderType.DINE_IN && safeServicePct > 0.0 && items.isNotEmpty()) {
            round2(afterDiscount * (safeServicePct / 100.0))
        } else {
            0.0
        }
        val safePacking = safeFinite(config.packingCharge, 0.0, 5000.0)
        val packingCharge = if (
            (orderType == OrderType.TAKEAWAY || orderType == OrderType.DELIVERY || orderType == OrderType.WEBSITE) &&
            items.isNotEmpty()
        ) {
            round2(safePacking)
        } else {
            0.0
        }
        val baseAmount = round2(afterDiscount + serviceCharge + packingCharge)
        val gstRate = safeFinite(config.gstRatePercent, 0.0, 40.0)

        val taxableAmount: Double
        val totalGst: Double
        val preRoundTotal: Double

        if (config.gstInclusive && gstRate > 0.0) {
            taxableAmount = round2(baseAmount / (1.0 + gstRate / 100.0))
            totalGst = round2(baseAmount - taxableAmount)
            preRoundTotal = baseAmount
        } else {
            taxableAmount = baseAmount
            totalGst = round2(baseAmount * (gstRate / 100.0))
            preRoundTotal = round2(baseAmount + totalGst)
        }

        val cgst = round2(totalGst / 2.0)
        val sgst = round2(totalGst - cgst)

        val grandTotal: Double
        val roundOff: Double
        if (config.roundOffEnabled) {
            val rounded = preRoundTotal.roundToLong().toDouble()
            roundOff = round2(rounded - preRoundTotal)
            grandTotal = rounded
        } else {
            roundOff = 0.0
            grandTotal = preRoundTotal
        }

        return BillCalculation(
            subtotal = rawSubtotal,
            discountAmount = discount,
            serviceCharge = serviceCharge,
            packingCharge = packingCharge,
            taxableAmount = taxableAmount,
            cgstAmount = cgst,
            sgstAmount = sgst,
            roundOffAmount = roundOff,
            grandTotal = grandTotal
        )
    }
}

fun safeFinite(value: Double, min: Double = 0.0, max: Double = Double.MAX_VALUE): Double {
    return if (value.isFinite()) value.coerceIn(min, max) else min
}

fun sanitizeDecimalInput(raw: String, maxDecimals: Int = 2): String {
    val sb = StringBuilder()
    var seenDot = false
    var decimals = 0
    for (c in raw) {
        if (c.isDigit()) {
            if (seenDot) {
                if (decimals >= maxDecimals) continue
                decimals++
            }
            sb.append(c)
        } else if (c == '.' && !seenDot) {
            seenDot = true
            sb.append(c)
        }
    }
    return sb.toString()
}

fun normalizeWebUrl(raw: String): String? {
    val trimmed = raw.trim()
    if (trimmed.isEmpty()) return null
    val lower = trimmed.lowercase(Locale.US)
    val candidate = when {
        lower.startsWith("http://") || lower.startsWith("https://") -> trimmed
        trimmed.contains("://") -> return null // Reject non-http schemes like javascript:, file:, etc.
        else -> "https://$trimmed"
    }
    val hostPart = candidate.substringAfter("://").substringBefore("/").substringBefore("?")
    return if (hostPart.contains(".") && !hostPart.contains(" ")) candidate else null
}

fun isSameLocalDay(millisA: Long, millisB: Long = System.currentTimeMillis()): Boolean {
    val calA = Calendar.getInstance().apply { timeInMillis = millisA }
    val calB = Calendar.getInstance().apply { timeInMillis = millisB }
    return calA.get(Calendar.YEAR) == calB.get(Calendar.YEAR) &&
        calA.get(Calendar.DAY_OF_YEAR) == calB.get(Calendar.DAY_OF_YEAR)
}

fun naturalCodeComparator(a: String, b: String): Int {
    val regex = Regex("(\\d+|\\D+)")
    val partsA = regex.findAll(a.trim()).map { it.value }.toList()
    val partsB = regex.findAll(b.trim()).map { it.value }.toList()
    val minSize = minOf(partsA.size, partsB.size)
    for (i in 0 until minSize) {
        val pa = partsA[i]
        val pb = partsB[i]
        val na = pa.toLongOrNull()
        val nb = pb.toLongOrNull()
        val cmp = if (na != null && nb != null) {
            na.compareTo(nb)
        } else {
            pa.compareTo(pb, ignoreCase = true)
        }
        if (cmp != 0) return cmp
    }
    return partsA.size.compareTo(partsB.size)
}

data class SyncStatus(
    val isOnline: Boolean = true,
    val fromCache: Boolean = false,
    val hasPendingWrites: Boolean = false,
    val isLocalOnly: Boolean = true
) {
    val label: String
        get() = when {
            isLocalOnly -> "On-Device"
            !isOnline && hasPendingWrites -> "Offline • Queued"
            !isOnline -> "Offline Mode"
            hasPendingWrites -> "Syncing..."
            else -> "Synced"
        }
}

private fun formatIndianGrouping(integerDigits: String): String {
    if (integerDigits.length <= 3) return integerDigits
    val last3 = integerDigits.takeLast(3)
    val rest = integerDigits.dropLast(3)
    val groupedRest = rest.reversed().chunked(2).joinToString(",").reversed()
    return "$groupedRest,$last3"
}

fun formatMoney(amount: Double, symbol: String = "₹", includeDecimals: Boolean = true): String {
    val safe = if (amount.isFinite()) amount else 0.0
    val cents = (safe * 100.0).roundToLong()
    val isNegative = cents < 0L
    val absCents = abs(cents)
    val whole = absCents / 100L
    val frac = absCents % 100L

    val useIndian = symbol == "₹"
    val wholeStr = if (useIndian) {
        formatIndianGrouping(whole.toString())
    } else {
        DecimalFormat("#,##0", DecimalFormatSymbols(Locale.US)).format(whole)
    }

    val formatted = if (!includeDecimals && frac == 0L) {
        wholeStr
    } else {
        val fracStr = frac.toString().padStart(2, '0')
        "$wholeStr.$fracStr"
    }
    val prefix = symbol.ifBlank { "₹" }
    return if (isNegative) "-$prefix$formatted" else "$prefix$formatted"
}

fun formatElapsedTime(sinceMillis: Long, nowMillis: Long = System.currentTimeMillis()): String {
    if (sinceMillis <= 0L) return "0m"
    val diffSec = ((nowMillis - sinceMillis) / 1000L).coerceAtLeast(0L)
    val hours = diffSec / 3600L
    val mins = (diffSec % 3600L) / 60L
    return if (hours > 0L) "${hours}h ${mins}m" else "${mins}m"
}

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}
