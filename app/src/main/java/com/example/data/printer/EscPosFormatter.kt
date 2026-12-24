package com.example.data.printer

import com.example.data.model.OrderLineItem
import com.example.data.model.OrderType
import com.example.data.model.PaymentMode
import com.example.data.model.RestaurantConfig
import com.example.data.model.RestaurantOrder
import com.example.data.model.SettledBill
import com.example.data.model.formatMoney
import java.io.ByteArrayOutputStream
import java.nio.charset.Charset
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class FormattedTicket(
    val previewText: String,
    val escPosBytes: ByteArray
)

object EscPosFormatter {
    private val dateTimeFormat = SimpleDateFormat("dd MMM yyyy  hh:mm a", Locale.getDefault())
    private val timeOnlyFormat = SimpleDateFormat("hh:mm a", Locale.getDefault())

    private fun charsPerLine(config: RestaurantConfig): Int =
        if (config.paperWidthMm >= 80L) 48 else 32

    private fun sanitize(text: String, currencySymbol: String): String {
        // Standard thermal ESC/POS printers often lack the ₹ glyph in CP437; render "Rs." in raw bytes while preview uses ₹
        return text.replace(currencySymbol, if (currencySymbol == "₹") "Rs." else currencySymbol)
            .replace("•", "-")
            .replace("—", "-")
            .replace("–", "-")
            .replace("×", "x")
    }

    private fun padLine(left: String, right: String, width: Int): String {
        val maxLeft = (width - right.length - 1).coerceAtLeast(1)
        val trimmedLeft = if (left.length > maxLeft) left.take(maxLeft) else left
        val spaces = (width - trimmedLeft.length - right.length).coerceAtLeast(1)
        return trimmedLeft + " ".repeat(spaces) + right
    }

    private fun centerText(text: String, width: Int): String {
        if (text.length >= width) return text.take(width)
        val leftPad = (width - text.length) / 2
        return " ".repeat(leftPad) + text
    }

    private fun wrapText(text: String, width: Int): List<String> {
        if (text.length <= width) return listOf(text)
        val words = text.split(" ")
        val lines = mutableListOf<String>()
        var current = ""
        for (word in words) {
            if (current.isEmpty()) {
                current = word
            } else if (current.length + 1 + word.length <= width) {
                current += " $word"
            } else {
                lines.add(current)
                current = word
            }
        }
        if (current.isNotEmpty()) lines.add(current)
        return lines
    }

    private fun buildEscPosBytes(
        previewLines: List<String>,
        headerLinesCount: Int,
        config: RestaurantConfig
    ): ByteArray {
        val out = ByteArrayOutputStream()
        // Initialize printer
        out.write(byteArrayOf(0x1B, 0x40))
        // Line spacing normal
        out.write(byteArrayOf(0x1B, 0x32))

        val charset = Charset.forName("US-ASCII")

        previewLines.forEachIndexed { idx, line ->
            val clean = sanitize(line, config.currencySymbol)
            if (idx < headerLinesCount) {
                // Bold + center for title lines
                out.write(byteArrayOf(0x1B, 0x61, 0x01)) // center
                out.write(byteArrayOf(0x1B, 0x45, 0x01)) // bold on
                if (idx == 0) {
                    out.write(byteArrayOf(0x1D, 0x21, 0x11)) // double width+height
                }
                out.write(clean.trim().toByteArray(charset))
                out.write(byteArrayOf(0x0A))
                out.write(byteArrayOf(0x1D, 0x21, 0x00)) // normal size
                out.write(byteArrayOf(0x1B, 0x45, 0x00)) // bold off
                out.write(byteArrayOf(0x1B, 0x61, 0x00)) // left align
            } else {
                if (line.startsWith("TOTAL") || line.startsWith("GRAND TOTAL")) {
                    out.write(byteArrayOf(0x1B, 0x45, 0x01))
                    out.write(clean.toByteArray(charset))
                    out.write(byteArrayOf(0x0A))
                    out.write(byteArrayOf(0x1B, 0x45, 0x00))
                } else {
                    out.write(clean.toByteArray(charset))
                    out.write(byteArrayOf(0x0A))
                }
            }
        }

        // Feed lines
        out.write(byteArrayOf(0x1B, 0x64, 0x04))

        // Open cash drawer pulse if enabled
        if (config.openCashDrawer) {
            out.write(byteArrayOf(0x1B, 0x70, 0x00, 0x19, 0xFA.toByte()))
        }

        // Auto-cut paper if enabled
        if (config.autoCut) {
            out.write(byteArrayOf(0x1D, 0x56, 0x42, 0x00))
        }
        return out.toByteArray()
    }

    fun formatKot(
        kotNumber: Long,
        orderNumber: Long,
        orderType: OrderType,
        tableCode: String,
        customerName: String,
        externalRef: String,
        deltaItems: List<OrderLineItem>,
        config: RestaurantConfig,
        isReprint: Boolean = false,
        timestampMillis: Long = System.currentTimeMillis()
    ): FormattedTicket {
        val w = charsPerLine(config)
        val divider = "-".repeat(w)
        val heavyDivider = "=".repeat(w)
        val lines = mutableListOf<String>()

        lines.add(centerText("KOT #$kotNumber" + if (isReprint) " [REPRINT]" else "", w))
        lines.add(centerText(config.restaurantName.uppercase(), w))
        lines.add(heavyDivider)
        lines.add(padLine("Order: #$orderNumber", orderType.shortLabel.uppercase(), w))
        if (tableCode.isNotBlank()) {
            lines.add(padLine("TABLE: $tableCode", timeOnlyFormat.format(Date(timestampMillis)), w))
        } else {
            lines.add(padLine("Time: ${timeOnlyFormat.format(Date(timestampMillis))}", "NO TABLE", w))
        }
        if (customerName.isNotBlank()) {
            lines.add("Guest: $customerName")
        }
        if (externalRef.isNotBlank()) {
            lines.add("Web Ref: $externalRef")
        }
        lines.add(divider)
        lines.add(padLine("QTY  ITEM", "STN", w))
        lines.add(divider)

        deltaItems.forEach { item ->
            val qty = if (isReprint) item.quantity else item.unsentQty.takeIf { it > 0 } ?: item.quantity
            val stn = item.prepStation.take(3).uppercase()
            val label = "${qty}x ${item.name}" + if (item.portion == "Half") " (H)" else ""
            lines.add(padLine(label, stn, w))
            if (item.modifiers.isNotEmpty()) {
                wrapText("  + ${item.modifiers.joinToString(", ")}", w).forEach { lines.add(it) }
            }
            if (config.showKotNotes && item.note.isNotBlank()) {
                wrapText("  * NOTE: ${item.note}", w).forEach { lines.add(it) }
            }
        }

        lines.add(heavyDivider)
        val totalQty = deltaItems.sumOf {
            if (isReprint) it.quantity else it.unsentQty.takeIf { q -> q > 0 } ?: it.quantity
        }
        lines.add(padLine("Total Items", "$totalQty", w))
        lines.add(centerText("--- KITCHEN COPY ---", w))

        return FormattedTicket(
            previewText = lines.joinToString("\n"),
            escPosBytes = buildEscPosBytes(lines, 2, config)
        )
    }

    fun formatBillFromOrder(
        order: RestaurantOrder,
        config: RestaurantConfig,
        paymentModeLabel: String = "UNPAID / PREVIEW",
        billNumberOverride: String = ""
    ): FormattedTicket {
        val w = charsPerLine(config)
        val sym = config.currencySymbol
        val divider = "-".repeat(w)
        val heavyDivider = "=".repeat(w)
        val lines = mutableListOf<String>()
        var headerLines = 1

        lines.add(centerText(config.restaurantName.uppercase(), w))
        if (config.tagline.isNotBlank()) {
            wrapText(config.tagline, w).forEach { lines.add(centerText(it, w)) }
            headerLines++
        }
        if (config.address.isNotBlank()) {
            wrapText(config.address, w).forEach { lines.add(centerText(it, w)) }
        }
        if (config.phone.isNotBlank()) {
            lines.add(centerText("Ph: ${config.phone}", w))
        }
        if (config.gstin.isNotBlank()) {
            lines.add(centerText("GSTIN: ${config.gstin}", w))
        }
        if (config.showFssai && config.fssai.isNotBlank()) {
            lines.add(centerText("FSSAI: ${config.fssai}", w))
        }
        lines.add(heavyDivider)
        lines.add(centerText("TAX INVOICE", w))
        val billNo = billNumberOverride.ifBlank { order.billNumber.ifBlank { "DRAFT-${order.orderNumber}" } }
        lines.add(padLine("Bill: $billNo", OrderType.fromRaw(order.orderType).shortLabel, w))
        if (order.tableCode.isNotBlank()) {
            lines.add(padLine("Table: ${order.tableCode}", "Ord #${order.orderNumber}", w))
        } else {
            lines.add("Order #: ${order.orderNumber}")
        }
        lines.add("Date: ${dateTimeFormat.format(Date())}")
        if (order.customerName.isNotBlank()) {
            lines.add("Customer: ${order.customerName}")
        }
        if (order.customerPhone.isNotBlank()) {
            lines.add("Phone: ${order.customerPhone}")
        }
        if (order.externalRef.isNotBlank()) {
            lines.add("Web Ref: ${order.externalRef}")
        }
        lines.add(divider)
        lines.add(padLine("ITEM            QTY", "AMT", w))
        lines.add(divider)

        order.parsedItems().forEach { item ->
            val name = item.name + if (item.portion == "Half") " (H)" else ""
            val qtyAndPrice = "${item.quantity} x ${formatMoney(item.unitPrice, sym, false)}"
            lines.add(padLine(name, formatMoney(item.lineTotal, sym), w))
            lines.add("  $qtyAndPrice")
        }

        lines.add(divider)
        lines.add(padLine("Subtotal", formatMoney(order.subtotal, sym), w))
        if (order.discountAmount > 0.0) {
            lines.add(padLine("Discount", "-${formatMoney(order.discountAmount, sym)}", w))
        }
        if (order.serviceChargeApplied > 0.0) {
            lines.add(padLine("Service Chg", formatMoney(order.serviceChargeApplied, sym), w))
        }
        if (order.packingChargeApplied > 0.0) {
            lines.add(padLine("Packing Chg", formatMoney(order.packingChargeApplied, sym), w))
        }
        if (config.showGstBreakdown && config.gstRatePercent > 0.0) {
            val halfRate = config.gstRatePercent / 2.0
            val rateStr = if (halfRate % 1.0 == 0.0) halfRate.toInt().toString() else halfRate.toString()
            lines.add(padLine("CGST ($rateStr%)", formatMoney(order.cgstAmount, sym), w))
            lines.add(padLine("SGST ($rateStr%)", formatMoney(order.sgstAmount, sym), w))
        }
        if (order.roundOffAmount != 0.0) {
            lines.add(padLine("Round Off", formatMoney(order.roundOffAmount, sym), w))
        }
        lines.add(heavyDivider)
        lines.add(padLine("GRAND TOTAL", formatMoney(order.grandTotal, sym), w))
        lines.add(heavyDivider)
        lines.add(padLine("Payment", paymentModeLabel, w))

        if (config.invoiceFooter.isNotBlank()) {
            lines.add("")
            wrapText(config.invoiceFooter, w).forEach { lines.add(centerText(it, w)) }
        }
        if (config.showWebsiteUrl && config.websiteUrl.isNotBlank()) {
            wrapText(config.websiteUrl, w).forEach { lines.add(centerText(it, w)) }
        }

        return FormattedTicket(
            previewText = lines.joinToString("\n"),
            escPosBytes = buildEscPosBytes(lines, headerLines.coerceAtMost(2), config)
        )
    }

    fun formatSettledBill(
        bill: SettledBill,
        config: RestaurantConfig
    ): FormattedTicket {
        val w = charsPerLine(config)
        val sym = config.currencySymbol
        val divider = "-".repeat(w)
        val heavyDivider = "=".repeat(w)
        val lines = mutableListOf<String>()

        lines.add(centerText(config.restaurantName.uppercase(), w))
        if (config.address.isNotBlank()) {
            wrapText(config.address, w).forEach { lines.add(centerText(it, w)) }
        }
        if (config.phone.isNotBlank()) lines.add(centerText("Ph: ${config.phone}", w))
        if (config.gstin.isNotBlank()) lines.add(centerText("GSTIN: ${config.gstin}", w))
        if (config.showFssai && config.fssai.isNotBlank()) {
            lines.add(centerText("FSSAI: ${config.fssai}", w))
        }
        lines.add(heavyDivider)
        lines.add(centerText(if (bill.status == "VOID") "VOIDED INVOICE" else "TAX INVOICE", w))
        lines.add(padLine("Bill: ${bill.billNumber}", OrderType.fromRaw(bill.orderType).shortLabel, w))
        if (bill.tableCode.isNotBlank()) {
            lines.add(padLine("Table: ${bill.tableCode}", "Ord #${bill.orderNumber}", w))
        } else {
            lines.add("Order #: ${bill.orderNumber}")
        }
        val ts = bill.createdAt?.toDate() ?: Date()
        lines.add("Date: ${dateTimeFormat.format(ts)}")
        lines.add(divider)
        bill.parsedSummary().forEach { row ->
            lines.add(padLine("${row.qty}x ${row.name}", formatMoney(row.amount, sym), w))
        }
        lines.add(divider)
        lines.add(padLine("Subtotal", formatMoney(bill.subtotal, sym), w))
        if (bill.discountAmount > 0.0) {
            lines.add(padLine("Discount", "-${formatMoney(bill.discountAmount, sym)}", w))
        }
        if (bill.serviceCharge > 0.0) {
            lines.add(padLine("Service Chg", formatMoney(bill.serviceCharge, sym), w))
        }
        if (bill.packingCharge > 0.0) {
            lines.add(padLine("Packing Chg", formatMoney(bill.packingCharge, sym), w))
        }
        if (config.showGstBreakdown && config.gstRatePercent > 0.0) {
            val halfRate = config.gstRatePercent / 2.0
            val rateStr = if (halfRate % 1.0 == 0.0) halfRate.toInt().toString() else halfRate.toString()
            lines.add(padLine("CGST ($rateStr%)", formatMoney(bill.cgstAmount, sym), w))
            lines.add(padLine("SGST ($rateStr%)", formatMoney(bill.sgstAmount, sym), w))
        }
        if (bill.roundOffAmount != 0.0) {
            lines.add(padLine("Round Off", formatMoney(bill.roundOffAmount, sym), w))
        }
        lines.add(heavyDivider)
        lines.add(padLine("GRAND TOTAL", formatMoney(bill.grandTotal, sym), w))
        lines.add(heavyDivider)
        val mode = PaymentMode.fromRaw(bill.paymentMode)
        lines.add(padLine("Paid via", mode.label.uppercase(), w))
        if (mode == PaymentMode.SPLIT) {
            if (bill.cashPaid > 0.0) lines.add(padLine("  Cash", formatMoney(bill.cashPaid, sym), w))
            if (bill.upiPaid > 0.0) lines.add(padLine("  UPI", formatMoney(bill.upiPaid, sym), w))
            if (bill.cardPaid > 0.0) lines.add(padLine("  Card", formatMoney(bill.cardPaid, sym), w))
        }
        if (bill.status == "VOID" && bill.voidReason.isNotBlank()) {
            lines.add("Reason: ${bill.voidReason}")
        }
        if (config.invoiceFooter.isNotBlank()) {
            lines.add("")
            wrapText(config.invoiceFooter, w).forEach { lines.add(centerText(it, w)) }
        }
        if (config.showWebsiteUrl && config.websiteUrl.isNotBlank()) {
            wrapText(config.websiteUrl, w).forEach { lines.add(centerText(it, w)) }
        }

        return FormattedTicket(
            previewText = lines.joinToString("\n"),
            escPosBytes = buildEscPosBytes(lines, 1, config)
        )
    }

    fun formatSalesSummary(
        title: String,
        billCount: Int,
        grossSales: Double,
        discounts: Double,
        cgst: Double,
        sgst: Double,
        netSales: Double,
        cashTotal: Double,
        upiTotal: Double,
        cardTotal: Double,
        config: RestaurantConfig
    ): FormattedTicket {
        val w = charsPerLine(config)
        val sym = config.currencySymbol
        val divider = "-".repeat(w)
        val heavyDivider = "=".repeat(w)
        val lines = mutableListOf(
            centerText(config.restaurantName.uppercase(), w),
            centerText(title, w),
            heavyDivider,
            "Date: ${dateTimeFormat.format(Date())}",
            divider,
            padLine("Settled Bills", "$billCount", w),
            padLine("Gross Sales", formatMoney(grossSales, sym), w),
            padLine("Discounts", "-${formatMoney(discounts, sym)}", w),
            padLine("CGST Collected", formatMoney(cgst, sym), w),
            padLine("SGST Collected", formatMoney(sgst, sym), w),
            heavyDivider,
            padLine("TOTAL REVENUE", formatMoney(netSales, sym), w),
            heavyDivider,
            padLine("Cash", formatMoney(cashTotal, sym), w),
            padLine("UPI", formatMoney(upiTotal, sym), w),
            padLine("Card", formatMoney(cardTotal, sym), w),
            divider,
            centerText("END OF SHIFT REPORT", w)
        )
        return FormattedTicket(
            previewText = lines.joinToString("\n"),
            escPosBytes = buildEscPosBytes(lines, 2, config)
        )
    }
}
