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
import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class FormattedTicket(
    val previewText: String,
    val escPosBytes: ByteArray
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is FormattedTicket) return false
        return previewText == other.previewText && escPosBytes.contentEquals(other.escPosBytes)
    }

    override fun hashCode(): Int {
        var result = previewText.hashCode()
        result = 31 * result + escPosBytes.contentHashCode()
        return result
    }
}

object EscPosFormatter {
    private fun dateTimeFormat() = SimpleDateFormat("dd MMM yyyy  hh:mm a", Locale.US)
    private fun timeOnlyFormat() = SimpleDateFormat("hh:mm a", Locale.US)

    private fun charsPerLine(config: RestaurantConfig): Int =
        if (config.paperWidthMm >= 80L) 48 else 32

    private fun sanitize(text: String, currencySymbol: String): String {
        val sym = currencySymbol.trim()
        var result = text
        if (sym == "₹") {
            result = result.replace("₹", "Rs.")
        }
        return result
            .replace("₹", "Rs.")
            .replace("€", "EUR ")
            .replace("£", "GBP ")
            .replace("¥", "JPY ")
            .replace("•", "-")
            .replace("—", "-")
            .replace("–", "-")
            .replace("×", "x")
            .replace("’", "'")
            .replace("‘", "'")
            .replace("“", "\"")
            .replace("”", "\"")
            .replace("…", "...")
            .map { if (it.code in 32..126 || it == '\n' || it == '\t') it else ' ' }
            .joinToString("")
    }

    private fun padLine(left: String, right: String, width: Int): String {
        if (right.length >= width) return right.take(width)
        val maxLeft = (width - right.length - 1).coerceAtLeast(0)
        if (maxLeft == 0) return right.take(width)
        val trimmedLeft = if (left.length > maxLeft) left.take(maxLeft) else left
        val spaces = (width - trimmedLeft.length - right.length).coerceAtLeast(1)
        return trimmedLeft + " ".repeat(spaces) + right
    }

    private fun centerText(text: String, width: Int): String {
        val trimmed = text.trim()
        if (trimmed.length >= width) return trimmed.take(width)
        val leftPad = (width - trimmed.length) / 2
        return " ".repeat(leftPad) + trimmed
    }

    private fun wrapText(text: String, width: Int): List<String> {
        if (width <= 0) return listOf(text)
        if (text.length <= width) return listOf(text)
        val words = text.split(" ").filter { it.isNotEmpty() }
        val lines = mutableListOf<String>()
        var current = ""
        for (word in words) {
            if (word.length > width) {
                if (current.isNotEmpty()) {
                    lines.add(current)
                    current = ""
                }
                word.chunked(width).forEachIndexed { idx, chunk ->
                    if (idx < (word.length - 1) / width) lines.add(chunk) else current = chunk
                }
            } else if (current.isEmpty()) {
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
        centeredHeaderLines: Int,
        config: RestaurantConfig,
        kickCashDrawer: Boolean
    ): ByteArray {
        val w = charsPerLine(config)
        val out = ByteArrayOutputStream()
        out.write(byteArrayOf(0x1B, 0x40)) // Initialize printer
        out.write(byteArrayOf(0x1B, 0x32)) // Normal line spacing

        val charset = Charset.forName("US-ASCII")

        previewLines.forEachIndexed { idx, line ->
            val clean = sanitize(line, config.currencySymbol)
            val trimmed = clean.trim()
            if (idx < centeredHeaderLines) {
                out.write(byteArrayOf(0x1B, 0x61, 0x01)) // center
                out.write(byteArrayOf(0x1B, 0x45, 0x01)) // bold on
                if (idx == 0) {
                    // Use double-width + double-height only if text fits half width; otherwise double-height
                    val sizeCmd: Byte = if (trimmed.length <= w / 2) 0x11 else 0x01
                    out.write(byteArrayOf(0x1D, 0x21, sizeCmd))
                }
                out.write(trimmed.toByteArray(charset))
                out.write(byteArrayOf(0x0A))
                out.write(byteArrayOf(0x1D, 0x21, 0x00)) // normal size
                out.write(byteArrayOf(0x1B, 0x45, 0x00)) // bold off
                out.write(byteArrayOf(0x1B, 0x61, 0x00)) // left align
            } else {
                val shouldBold = trimmed.startsWith("TOTAL") ||
                    trimmed.startsWith("GRAND TOTAL") ||
                    trimmed == "TAX INVOICE" ||
                    trimmed == "VOIDED INVOICE"
                if (shouldBold) {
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

        out.write(byteArrayOf(0x1B, 0x64, 0x04)) // Feed 4 lines

        // Only kick cash drawer on customer bills/settlements (never KOTs or reports)
        if (kickCashDrawer && config.openCashDrawer) {
            out.write(byteArrayOf(0x1B, 0x70, 0x00, 0x19, 0xFA.toByte()))
        }

        if (config.autoCut) {
            out.write(byteArrayOf(0x1D, 0x56, 0x42, 0x00))
        }
        return out.toByteArray()
    }

    private fun resolveGstRate(storedRate: Double, config: RestaurantConfig): Double =
        if (storedRate >= 0.0) storedRate else config.gstRatePercent

    private fun formatRateLabel(halfRate: Double): String =
        DecimalFormat("0.##", DecimalFormatSymbols(Locale.US)).format(halfRate)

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
        orderNotes: String = "",
        timestampMillis: Long = System.currentTimeMillis()
    ): FormattedTicket {
        val w = charsPerLine(config)
        val divider = "-".repeat(w)
        val heavyDivider = "=".repeat(w)
        val lines = mutableListOf<String>()

        lines.add(centerText("KOT #$kotNumber" + if (isReprint) " [REPRINT]" else "", w))
        lines.add(centerText(config.restaurantName.uppercase(Locale.US), w))
        val headerLines = 2
        lines.add(heavyDivider)
        lines.add(padLine("Order: #$orderNumber", orderType.shortLabel.uppercase(Locale.US), w))
        val timeStr = timeOnlyFormat().format(Date(timestampMillis))
        if (tableCode.isNotBlank()) {
            lines.add(padLine("TABLE: $tableCode", timeStr, w))
        } else {
            lines.add(padLine("Time: $timeStr", orderType.shortLabel.uppercase(Locale.US), w))
        }
        if (customerName.isNotBlank()) {
            wrapText("Guest: $customerName", w).forEach { lines.add(it) }
        }
        if (externalRef.isNotBlank()) {
            wrapText("Web Ref: $externalRef", w).forEach { lines.add(it) }
        }
        lines.add(divider)
        lines.add(padLine("QTY  ITEM", "STN", w))
        lines.add(divider)

        var totalQty = 0
        deltaItems.forEach { item ->
            val qty = if (isReprint) item.quantity else item.unsentQty.takeIf { it > 0 } ?: item.quantity
            totalQty += qty
            val stn = item.prepStation.take(3).uppercase(Locale.US)
            val label = "${qty}x ${item.name}" + if (item.portion == "Half") " (H)" else ""
            lines.add(padLine(label, stn, w))
            if (item.modifiers.isNotEmpty()) {
                wrapText("  + ${item.modifiers.joinToString(", ")}", w).forEach { lines.add(it) }
            }
            if (config.showKotNotes && item.note.isNotBlank()) {
                wrapText("  * NOTE: ${item.note}", w).forEach { lines.add(it) }
            }
        }

        if (config.showKotNotes && orderNotes.isNotBlank()) {
            lines.add(divider)
            wrapText("ORDER NOTE: $orderNotes", w).forEach { lines.add(it) }
        }

        lines.add(heavyDivider)
        lines.add(padLine("Total Items", "$totalQty", w))
        lines.add(centerText("--- KITCHEN COPY ---", w))

        return FormattedTicket(
            previewText = lines.joinToString("\n"),
            escPosBytes = buildEscPosBytes(lines, headerLines, config, kickCashDrawer = false)
        )
    }

    fun formatBillFromOrder(
        order: RestaurantOrder,
        config: RestaurantConfig,
        paymentModeLabel: String = "UNPAID / PREVIEW",
        billNumberOverride: String = ""
    ): FormattedTicket {
        val w = charsPerLine(config)
        val sym = config.currencySymbol.ifBlank { "₹" }
        val divider = "-".repeat(w)
        val heavyDivider = "=".repeat(w)
        val lines = mutableListOf<String>()

        lines.add(centerText(config.restaurantName.uppercase(Locale.US), w))
        var headerLines = 1
        if (config.tagline.isNotBlank()) {
            val wrappedTagline = wrapText(config.tagline, w)
            wrappedTagline.forEach { lines.add(centerText(it, w)) }
            headerLines += wrappedTagline.size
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
        val orderDate = order.createdAt?.toDate() ?: Date()
        lines.add("Date: ${dateTimeFormat().format(orderDate)}")
        if (order.customerName.isNotBlank()) {
            wrapText("Customer: ${order.customerName}", w).forEach { lines.add(it) }
        }
        if (order.customerPhone.isNotBlank()) {
            lines.add("Phone: ${order.customerPhone}")
        }
        if (order.externalRef.isNotBlank()) {
            wrapText("Web Ref: ${order.externalRef}", w).forEach { lines.add(it) }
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
        val appliedGst = resolveGstRate(order.gstRateApplied, config)
        if (config.showGstBreakdown && (appliedGst > 0.0 || order.cgstAmount > 0.0 || order.sgstAmount > 0.0)) {
            val rateStr = formatRateLabel(appliedGst / 2.0)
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
            escPosBytes = buildEscPosBytes(lines, headerLines, config, kickCashDrawer = true)
        )
    }

    fun formatSettledBill(
        bill: SettledBill,
        config: RestaurantConfig
    ): FormattedTicket {
        val w = charsPerLine(config)
        val sym = config.currencySymbol.ifBlank { "₹" }
        val divider = "-".repeat(w)
        val heavyDivider = "=".repeat(w)
        val lines = mutableListOf<String>()

        lines.add(centerText(config.restaurantName.uppercase(Locale.US), w))
        var headerLines = 1
        if (config.tagline.isNotBlank()) {
            val wrappedTagline = wrapText(config.tagline, w)
            wrappedTagline.forEach { lines.add(centerText(it, w)) }
            headerLines += wrappedTagline.size
        }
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
        lines.add("Date: ${dateTimeFormat().format(ts)}")
        if (bill.customerName.isNotBlank()) {
            wrapText("Customer: ${bill.customerName}", w).forEach { lines.add(it) }
        }
        if (bill.customerPhone.isNotBlank()) {
            lines.add("Phone: ${bill.customerPhone}")
        }
        lines.add(divider)
        bill.parsedSummary().forEach { row ->
            lines.add(padLine(row.name, formatMoney(row.amount, sym), w))
            if (row.price > 0.0) {
                lines.add("  ${row.qty} x ${formatMoney(row.price, sym, false)}")
            }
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
        val appliedGst = resolveGstRate(bill.gstRateApplied, config)
        if (config.showGstBreakdown && (appliedGst > 0.0 || bill.cgstAmount > 0.0 || bill.sgstAmount > 0.0)) {
            val rateStr = formatRateLabel(appliedGst / 2.0)
            lines.add(padLine("CGST ($rateStr%)", formatMoney(bill.cgstAmount, sym), w))
            lines.add(padLine("SGST ($rateStr%)", formatMoney(bill.sgstAmount, sym), w))
        }
        if (bill.roundOffAmount != 0.0) {
            lines.add(padLine("Round Off", formatMoney(bill.roundOffAmount, sym), w))
        }
        lines.add(heavyDivider)
        lines.add(padLine("GRAND TOTAL", formatMoney(bill.grandTotal, sym), w))
        lines.add(heavyDivider)
        if (bill.status == "VOID") {
            lines.add(padLine("Status", "VOIDED", w))
            if (bill.voidReason.isNotBlank()) {
                wrapText("Reason: ${bill.voidReason}", w).forEach { lines.add(it) }
            }
        } else {
            val mode = PaymentMode.fromRaw(bill.paymentMode)
            lines.add(padLine("Paid via", mode.label.uppercase(Locale.US), w))
            if (mode == PaymentMode.SPLIT) {
                if (bill.cashPaid > 0.0) lines.add(padLine("  Cash", formatMoney(bill.cashPaid, sym), w))
                if (bill.upiPaid > 0.0) lines.add(padLine("  UPI", formatMoney(bill.upiPaid, sym), w))
                if (bill.cardPaid > 0.0) lines.add(padLine("  Card", formatMoney(bill.cardPaid, sym), w))
            }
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
            escPosBytes = buildEscPosBytes(lines, headerLines, config, kickCashDrawer = bill.status != "VOID")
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
        val sym = config.currencySymbol.ifBlank { "₹" }
        val divider = "-".repeat(w)
        val heavyDivider = "=".repeat(w)
        val lines = mutableListOf(
            centerText(config.restaurantName.uppercase(Locale.US), w),
            centerText(title, w),
            heavyDivider,
            "Date: ${dateTimeFormat().format(Date())}",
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
            escPosBytes = buildEscPosBytes(lines, 2, config, kickCashDrawer = false)
        )
    }
}
