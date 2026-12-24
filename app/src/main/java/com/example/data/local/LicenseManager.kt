package com.example.data.local

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import java.security.MessageDigest
import java.util.Locale
import java.util.UUID

object LicenseManager {
    const val OWNER_EMAIL = "koushalmalviya222@gmail.com"
    const val OWNER_UPI_ID = "8319070231@fam"
    const val OWNER_DISPLAY_NAME = "Chopal POS"

    private const val PREFS_NAME = "chopal_device_prefs"
    private const val KEY_FALLBACK_ID = "fallback_device_id"

    @SuppressLint("HardwareIds")
    fun getDeviceCode(context: Context): String {
        val rawId = runCatching {
            Settings.Secure.getString(context.contentResolver, Settings.Secure.ANDROID_ID)
        }.getOrNull()?.takeIf { it.isNotBlank() && it != "9774d56d682e549c" }
            ?: getOrCreateFallbackId(context)

        val hash = sha256Hex("CHOPAL-DEVICE:$rawId")
        return "CHOP-${hash.substring(0, 4)}-${hash.substring(4, 8)}"
    }

    private fun getOrCreateFallbackId(context: Context): String {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val existing = prefs.getString(KEY_FALLBACK_ID, null)
        if (!existing.isNullOrBlank()) return existing
        val created = UUID.randomUUID().toString()
        prefs.edit().putString(KEY_FALLBACK_ID, created).apply()
        return created
    }

    /**
     * Computes the deterministic 8-character activation code (`XXXX-XXXX`) for a device code.
     * Note: Local-only validation is intended for offline distribution; for tamper-proof
     * billing verification, connect a server-side payment gateway webhook (e.g. Razorpay).
     */
    fun expectedActivationCode(deviceCode: String): String {
        val normalized = deviceCode.trim().uppercase(Locale.US)
        val digest = sha256Hex("CHOPAL-ACCESS:$normalized:$OWNER_UPI_ID:$OWNER_EMAIL")
        return "${digest.substring(0, 4)}-${digest.substring(4, 8)}"
    }

    fun verifyActivationCode(deviceCode: String, enteredCode: String): Boolean {
        val cleanEntered = enteredCode.trim().uppercase(Locale.US).replace("-", "").replace(" ", "")
        if (cleanEntered.length != 8) return false
        val cleanExpected = expectedActivationCode(deviceCode).replace("-", "")
        return MessageDigest.isEqual(
            cleanEntered.toByteArray(Charsets.UTF_8),
            cleanExpected.toByteArray(Charsets.UTF_8)
        )
    }

    fun buildUpiPaymentUri(deviceCode: String, amountInr: String = ""): Uri {
        val note = "Chopal POS Access $deviceCode"
        val builder = Uri.Builder()
            .scheme("upi")
            .authority("pay")
            .appendQueryParameter("pa", OWNER_UPI_ID)
            .appendQueryParameter("pn", OWNER_DISPLAY_NAME)
            .appendQueryParameter("cu", "INR")
            .appendQueryParameter("tn", note)
        val parsedAmount = amountInr.trim().toDoubleOrNull()
        if (parsedAmount != null && parsedAmount.isFinite() && parsedAmount > 0.0) {
            builder.appendQueryParameter("am", String.format(Locale.US, "%.2f", parsedAmount))
        }
        return builder.build()
    }

    fun buildProofEmailIntent(
        deviceCode: String,
        utrReference: String,
        amountInr: String
    ): Intent {
        val amountLine = amountInr.trim().takeIf { it.isNotEmpty() }?.let { "Amount Paid: ₹$it\n" } ?: ""
        val body = """
            Hi,

            I have paid for Chopal POS access via UPI ($OWNER_UPI_ID).

            Device Code: $deviceCode
            ${amountLine}UPI UTR / Ref ID: ${utrReference.trim()}

            Please reply with my Activation Code.
            Thanks!
        """.trimIndent()
        return Intent(Intent.ACTION_SENDTO).apply {
            data = Uri.parse("mailto:$OWNER_EMAIL")
            putExtra(Intent.EXTRA_SUBJECT, "Chopal POS Activation Request - $deviceCode")
            putExtra(Intent.EXTRA_TEXT, body)
        }
    }

    private fun sha256Hex(input: String): String {
        val bytes = MessageDigest.getInstance("SHA-256").digest(input.toByteArray(Charsets.UTF_8))
        return bytes.joinToString("") { "%02X".format(it) }
    }
}
