package com.example.data.printer

import android.Manifest
import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothManager
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.content.ContextCompat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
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

    fun requiredRuntimePermissions(): Array<String> {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            arrayOf(
                Manifest.permission.BLUETOOTH_CONNECT,
                Manifest.permission.BLUETOOTH_SCAN
            )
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
                ?.sortedBy { it.name }
                ?: emptyList()
            Result.success(devices)
        } catch (e: SecurityException) {
            Result.failure(e)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    @SuppressLint("MissingPermission")
    suspend fun sendBytes(
        printerAddress: String,
        payload: ByteArray,
        copies: Int = 1,
        ticketLabel: String = "Ticket"
    ): PrintResult = withContext(Dispatchers.IO) {
        if (printerAddress.isBlank()) {
            return@withContext PrintResult.NoPrinterSelected(
                "No Bluetooth printer selected yet. Preview ready — pair & pick a printer in Settings."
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

        try {
            val device: BluetoothDevice = adapter.getRemoteDevice(printerAddress)
            adapter.cancelDiscovery()
            val socket = device.createRfcommSocketToServiceRecord(sppUuid)
            socket.use { activeSocket ->
                activeSocket.connect()
                val outputStream = activeSocket.outputStream
                repeat(copies.coerceIn(1, 5)) {
                    outputStream.write(payload)
                    outputStream.flush()
                }
            }
            PrintResult.Success("$ticketLabel printed to ${device.name ?: printerAddress}")
        } catch (e: SecurityException) {
            PrintResult.PermissionRequired("Bluetooth permission denied: ${e.message ?: ""}")
        } catch (e: IOException) {
            PrintResult.Error("Could not reach printer ($printerAddress). Check power & range.")
        } catch (e: Exception) {
            PrintResult.Error(e.localizedMessage ?: "Thermal print failed.")
        }
    }
}
