package com.example.data.printer

import android.Manifest
import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothSocket
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.content.ContextCompat
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.io.IOException
import java.util.UUID

data class PairedPrinterDevice(
    val name: String,
    val address: String
)

sealed interface PrintResult {
    data class Success(val message: String) : PrintResult
    data class NoPrinterSelected(val message: String) : PrintResult
    data class PermissionRequired(val message: String) : PrintResult
    data class Error(val message: String) : PrintResult
}

class BluetoothPrinterManager(private val context: Context) {
    private val sppUuid: UUID = UUID.fromString("00001101-0000-1000-8000-00805F9B34FB")

    private fun bluetoothAdapter(): BluetoothAdapter? {
        val manager = context.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager
        return manager?.adapter
    }

    fun hasBluetoothPermission(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.BLUETOOTH_CONNECT
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
    }

    private fun hasScanPermission(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.BLUETOOTH_SCAN
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
    }

    fun requiredRuntimePermissions(): Array<String> {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            arrayOf(Manifest.permission.BLUETOOTH_CONNECT)
        } else {
            emptyArray()
        }
    }

    fun isBluetoothAvailable(): Boolean = bluetoothAdapter() != null

    fun isBluetoothEnabled(): Boolean = try {
        bluetoothAdapter()?.isEnabled == true
    } catch (_: SecurityException) {
        false
    }

    @SuppressLint("MissingPermission")
    fun listPairedDevices(): Result<List<PairedPrinterDevice>> {
        if (!hasBluetoothPermission()) {
            return Result.failure(SecurityException("Bluetooth Connect permission is required."))
        }
        val adapter = bluetoothAdapter()
            ?: return Result.failure(IllegalStateException("Bluetooth hardware is not available on this device."))
        if (!adapter.isEnabled) {
            return Result.failure(IllegalStateException("Please turn on Bluetooth to list paired printers."))
        }
        return try {
            val devices = adapter.bondedDevices
                ?.map { dev ->
                    PairedPrinterDevice(
                        name = dev.name ?: "Thermal Printer",
                        address = dev.address
                    )
                }
                ?.sortedBy { it.name.lowercase() }
                ?: emptyList()
            Result.success(devices)
        } catch (e: SecurityException) {
            Result.failure(e)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    @SuppressLint("MissingPermission")
    private fun connectWithFallback(device: BluetoothDevice): BluetoothSocket {
        val primary = device.createRfcommSocketToServiceRecord(sppUuid)
        return try {
            primary.connect()
            primary
        } catch (primaryErr: IOException) {
            runCatching { primary.close() }
            val fallback = device.createInsecureRfcommSocketToServiceRecord(sppUuid)
            try {
                fallback.connect()
                fallback
            } catch (fallbackErr: IOException) {
                runCatching { fallback.close() }
                throw fallbackErr
            }
        }
    }

    @SuppressLint("MissingPermission")
    suspend fun sendBytes(
        printerAddress: String,
        payload: ByteArray,
        copies: Int = 1,
        ticketLabel: String = "Ticket"
    ): PrintResult = withContext(Dispatchers.IO) {
        val cleanAddr = printerAddress.trim().uppercase()
        if (cleanAddr.isBlank()) {
            return@withContext PrintResult.NoPrinterSelected(
                "No Bluetooth printer selected yet. Preview ready — pair & pick a printer in Settings."
            )
        }
        if (!BluetoothAdapter.checkBluetoothAddress(cleanAddr)) {
            return@withContext PrintResult.Error(
                "Invalid Bluetooth printer address ($cleanAddr). Re-select your printer in Settings."
            )
        }
        if (!hasBluetoothPermission()) {
            return@withContext PrintResult.PermissionRequired(
                "Grant Bluetooth permission in Settings to print directly to your thermal printer."
            )
        }
        val adapter = bluetoothAdapter()
            ?: return@withContext PrintResult.Error("Bluetooth is unavailable on this device.")
        if (!adapter.isEnabled) {
            return@withContext PrintResult.Error("Bluetooth is turned off. Enable Bluetooth and retry.")
        }

        var activeSocket: BluetoothSocket? = null
        try {
            val device: BluetoothDevice = adapter.getRemoteDevice(cleanAddr)
            if (hasScanPermission()) {
                runCatching { adapter.cancelDiscovery() }
            }
            val connected = withTimeoutOrNull(CONNECT_TIMEOUT_MS) {
                withContext(Dispatchers.IO) {
                    connectWithFallback(device)
                }
            } ?: return@withContext PrintResult.Error(
                "Printer connection timed out ($cleanAddr). Check power & range."
            )
            activeSocket = connected

            val outputStream = connected.outputStream
            val safeCopies = copies.coerceIn(1, 5)
            repeat(safeCopies) { idx ->
                outputStream.write(payload)
                outputStream.flush()
                if (idx < safeCopies - 1) {
                    delay(250L)
                }
            }
            PrintResult.Success("$ticketLabel printed to ${device.name ?: cleanAddr}")
        } catch (e: CancellationException) {
            throw e
        } catch (e: SecurityException) {
            PrintResult.PermissionRequired("Bluetooth permission denied: ${e.message ?: ""}")
        } catch (e: IOException) {
            PrintResult.Error("Could not reach printer ($cleanAddr). Check power & range.")
        } catch (e: Exception) {
            PrintResult.Error(e.localizedMessage ?: "Thermal print failed.")
        } finally {
            runCatching { activeSocket?.close() }
        }
    }

    companion object {
        private const val CONNECT_TIMEOUT_MS = 10_000L
    }
}
