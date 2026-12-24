package com.example

import com.example.data.local.LicenseManager
import com.example.data.local.LocalAuthManager
import com.example.data.model.DiscountType
import com.example.data.model.OrderCalculator
import com.example.data.model.OrderLineItem
import com.example.data.model.OrderType
import com.example.data.model.RestaurantConfig
import com.example.data.model.RestaurantOrder
import com.example.data.model.SettledBill
import com.example.data.model.formatMoney
import com.example.data.model.isSameLocalDay
import com.example.data.model.naturalCodeComparator
import com.example.data.model.normalizeWebUrl
import com.example.data.model.sanitizeDecimalInput
import com.example.data.printer.EscPosFormatter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar

class ChopalPosLogicTest {

    @Test
    fun orderCalculator_handlesNaNInfinityAndPercentClamp() {
        val config = RestaurantConfig(
            gstRatePercent = 5.0,
            gstInclusive = false,
            serviceChargePercent = 10.0,
            packingCharge = 25.0,
            roundOffEnabled = true
        )
        val items = listOf(
            OrderLineItem(lineId = "1", name = "Dal Makhani", unitPrice = 200.0, quantity = 2)
        )
        val calc = OrderCalculator.calculate(items, OrderType.DINE_IN, DiscountType.PERCENT, 150.0, config)
        assertEquals(400.0, calc.subtotal, 0.001)
        assertEquals(400.0, calc.discountAmount, 0.001)
        assertEquals(0.0, calc.grandTotal, 0.001)

        val nanCalc = OrderCalculator.calculate(
            listOf(OrderLineItem(lineId = "2", name = "Bad", unitPrice = Double.NaN, quantity = 2)),
            OrderType.DINE_IN,
            DiscountType.FLAT,
            Double.POSITIVE_INFINITY,
            config
        )
        assertEquals(0.0, nanCalc.subtotal, 0.001)
        assertEquals(0.0, nanCalc.grandTotal, 0.001)
    }

    @Test
    fun orderCalculator_emptyDineInHasNoServiceOrPackingCharge() {
        val config = RestaurantConfig(serviceChargePercent = 10.0, packingCharge = 30.0)
        val dineIn = OrderCalculator.calculate(emptyList(), OrderType.DINE_IN, DiscountType.NONE, 0.0, config)
        assertEquals(0.0, dineIn.serviceCharge, 0.001)
        assertEquals(0.0, dineIn.packingCharge, 0.001)

        val takeaway = OrderCalculator.calculate(emptyList(), OrderType.TAKEAWAY, DiscountType.NONE, 0.0, config)
        assertEquals(0.0, takeaway.packingCharge, 0.001)
    }

    @Test
    fun orderCalculator_gstInclusiveSplitsCgstAndSgst() {
        val config = RestaurantConfig(gstRatePercent = 5.0, gstInclusive = true, roundOffEnabled = false)
        val items = listOf(OrderLineItem(lineId = "1", name = "Thali", unitPrice = 210.0, quantity = 1))
        val calc = OrderCalculator.calculate(items, OrderType.DINE_IN, DiscountType.NONE, 0.0, config)
        assertEquals(200.0, calc.taxableAmount, 0.01)
        assertEquals(5.0, calc.cgstAmount, 0.01)
        assertEquals(5.0, calc.sgstAmount, 0.01)
        assertEquals(210.0, calc.grandTotal, 0.01)
    }

    @Test
    fun formatMoney_preventsNegativeZeroAndUsesIndianGrouping() {
        assertEquals("₹0.00", formatMoney(-0.001, "₹"))
        assertEquals("₹0.00", formatMoney(Double.NaN, "₹"))
        assertEquals("₹1,23,456.50", formatMoney(123456.5, "₹"))
        assertEquals("₹500", formatMoney(500.0, "", includeDecimals = false))
        assertEquals("-$12.50", formatMoney(-12.5, "$"))
    }

    @Test
    fun sanitizeDecimalInput_allowsSingleDotAndCapsDecimals() {
        assertEquals("12.34", sanitizeDecimalInput("12.3.45a"))
        assertEquals("100", sanitizeDecimalInput("100abc"))
        assertEquals(".5", sanitizeDecimalInput(".567", maxDecimals = 1))
    }

    @Test
    fun normalizeWebUrl_rejectsUnsafeSchemesAndAddsHttps() {
        assertEquals("https://chopal.in", normalizeWebUrl("chopal.in"))
        assertEquals("HTTP://example.com/order", normalizeWebUrl("  HTTP://example.com/order "))
        assertNull(normalizeWebUrl("javascript:alert(1)"))
        assertNull(normalizeWebUrl("file:///etc/passwd"))
        assertNull(normalizeWebUrl("not a url"))
        assertNull(normalizeWebUrl(""))
    }

    @Test
    fun naturalCodeComparator_ordersT2BeforeT10() {
        val codes = listOf("T10", "T2", "T1", "C12", "C3")
        assertEquals(listOf("C3", "C12", "T1", "T2", "T10"), codes.sortedWith(::naturalCodeComparator))
    }

    @Test
    fun isSameLocalDay_comparesCalendarDates() {
        val cal = Calendar.getInstance().apply {
            set(2026, Calendar.MAY, 10, 0, 5, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val early = cal.timeInMillis
        cal.set(Calendar.HOUR_OF_DAY, 23)
        val late = cal.timeInMillis
        cal.add(Calendar.DAY_OF_YEAR, 1)
        val nextDay = cal.timeInMillis

        assertTrue(isSameLocalDay(early, late))
        assertFalse(isSameLocalDay(late, nextDay))
    }

    @Test
    fun escPosFormatter_gatesCashDrawerPrintsOrderNotesAndVoidStatus() {
        val config = RestaurantConfig(
            currencySymbol = "",
            paperWidthMm = 58L,
            openCashDrawer = true,
            autoCut = false,
            showKotNotes = true,
            gstRatePercent = 18.0,
            websiteUrl = "https://chopalrestaurant.com/order-super-long-path-without-spaces-123456789"
        )
        val drawerCmd = byteArrayOf(0x1B, 0x70, 0x00, 0x19, 0xFA.toByte())

        val kot = EscPosFormatter.formatKot(
            kotNumber = 7,
            orderNumber = 105,
            orderType = OrderType.DINE_IN,
            tableCode = "T2",
            customerName = "Aarav",
            externalRef = "",
            deltaItems = listOf(OrderLineItem(lineId = "1", name = "Naan", unitPrice = 50.0, quantity = 2)),
            config = config,
            orderNotes = "Serve piping hot"
        )
        assertTrue(kot.previewText.contains("ORDER NOTE: Serve piping hot"))
        assertFalse(containsBytes(kot.escPosBytes, drawerCmd))

        val voidBill = EscPosFormatter.formatSettledBill(
            SettledBill(
                billNumber = "CH-1001",
                orderNumber = 101,
                gstRateApplied = 5.0,
                subtotal = 200.0,
                cgstAmount = 5.0,
                sgstAmount = 5.0,
                grandTotal = 210.0,
                paymentMode = "CASH",
                status = "VOID",
                voidReason = "Duplicate entry"
            ),
            config
        )
        assertTrue(voidBill.previewText.contains("VOIDED INVOICE"))
        assertTrue(voidBill.previewText.contains("Status"))
        assertTrue(voidBill.previewText.contains("VOIDED"))
        assertTrue(voidBill.previewText.contains("CGST (2.5%)"))
        assertFalse(voidBill.previewText.contains("Paid via"))
        assertFalse(containsBytes(voidBill.escPosBytes, drawerCmd))

        val paidOrderBill = EscPosFormatter.formatBillFromOrder(
            RestaurantOrder(
                orderNumber = 102,
                gstRateApplied = 5.0,
                subtotal = 100.0,
                cgstAmount = 2.5,
                sgstAmount = 2.5,
                grandTotal = 105.0
            ),
            config,
            paymentModeLabel = "UPI"
        )
        assertTrue(paidOrderBill.previewText.contains("CGST (2.5%)"))
        assertTrue(containsBytes(paidOrderBill.escPosBytes, drawerCmd))

        val report = EscPosFormatter.formatSalesSummary("TODAY", 2, 500.0, 0.0, 12.5, 12.5, 525.0, 200.0, 325.0, 0.0, config)
        assertFalse(containsBytes(report.escPosBytes, drawerCmd))
    }

    @Test
    fun escPosFormatter_preservesEuroAndPoundLabels() {
        val eurConfig = RestaurantConfig(currencySymbol = "€", paperWidthMm = 58L)
        val bill = EscPosFormatter.formatBillFromOrder(
            RestaurantOrder(orderNumber = 1, subtotal = 20.0, grandTotal = 20.0),
            eurConfig
        )
        val ascii = String(bill.escPosBytes, Charsets.US_ASCII)
        assertTrue(ascii.contains("EUR "))
        assertFalse(ascii.contains("Rs."))
    }

    @Test
    fun licenseManager_verifiesActivationCodeAcrossFormattingVariants() {
        val deviceCode = "CHOP-12AB-34CD"
        val expected = LicenseManager.expectedActivationCode(deviceCode)
        assertEquals(9, expected.length)
        assertEquals('-', expected[4])

        assertTrue(LicenseManager.verifyActivationCode(deviceCode, expected))
        assertTrue(LicenseManager.verifyActivationCode(deviceCode, expected.lowercase()))
        assertTrue(LicenseManager.verifyActivationCode(deviceCode, expected.replace("-", "")))
        assertTrue(LicenseManager.verifyActivationCode(deviceCode, "  ${expected.replace("-", " ")}  "))
        assertTrue(LicenseManager.verifyActivationCode("chop-12ab-34cd", expected))

        assertFalse(LicenseManager.verifyActivationCode(deviceCode, ""))
        assertFalse(LicenseManager.verifyActivationCode(deviceCode, "ABCD-1234"))
        assertFalse(LicenseManager.verifyActivationCode("CHOP-99ZZ-00YY", expected))
        assertFalse(LicenseManager.verifyActivationCode(deviceCode, expected + "A"))
    }

    @Test
    fun localAuthManager_validatesEmailAndSaltedPasswordHash() {
        assertTrue(LocalAuthManager.isValidEmail("koushalmalviya222@gmail.com"))
        assertEquals("koushal@example.com", LocalAuthManager.normalizeEmail("  Koushal@Example.COM "))
        assertFalse(LocalAuthManager.isValidEmail("not-an-email"))
        assertFalse(LocalAuthManager.isValidEmail(""))

        val salt1 = LocalAuthManager.generateSaltHex()
        val salt2 = LocalAuthManager.generateSaltHex()
        val hash1 = LocalAuthManager.hashPassword("secret123", salt1)
        val hash2 = LocalAuthManager.hashPassword("secret123", salt2)

        assertFalse(salt1 == salt2)
        assertFalse(hash1 == hash2)
        assertTrue(LocalAuthManager.verifyPassword("secret123", salt1, hash1))
        assertFalse(LocalAuthManager.verifyPassword("wrong", salt1, hash1))
        assertFalse(LocalAuthManager.verifyPassword("", salt1, hash1))
    }

    private fun containsBytes(haystack: ByteArray, needle: ByteArray): Boolean {
        outer@ for (i in 0..haystack.size - needle.size) {
            for (j in needle.indices) {
                if (haystack[i + j] != needle[j]) continue@outer
            }
            return true
        }
        return false
    }
}
