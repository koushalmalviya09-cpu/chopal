package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Entity
import androidx.room.PrimaryKey
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.example.data.model.BillLineSummary
import com.example.data.model.DiningTable
import com.example.data.model.KotBatch
import com.example.data.model.MenuCategory
import com.example.data.model.MenuItem
import com.example.data.model.OrderLineItem
import com.example.data.model.PrepStation
import com.example.data.model.RestaurantConfig
import com.example.data.model.RestaurantOrder
import com.example.data.model.SettledBill
import com.example.data.model.TableStatus
import com.google.firebase.Timestamp
import org.json.JSONArray
import org.json.JSONObject
import java.util.Date

@Entity(tableName = "restaurant_config")
data class ConfigEntity(
    @PrimaryKey val id: String = "default",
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
    val discountPresetsCsv: String = "5,10,15,20",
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
    val createdAtMillis: Long = System.currentTimeMillis(),
    val updatedAtMillis: Long = System.currentTimeMillis()
)

@Entity(tableName = "categories")
data class CategoryEntity(
    @PrimaryKey val id: String,
    val name: String,
    val sortOrder: Long,
    val prepStation: String,
    val createdAtMillis: Long,
    val updatedAtMillis: Long
)

@Entity(tableName = "menu_items")
data class MenuItemEntity(
    @PrimaryKey val id: String,
    val name: String,
    val categoryId: String,
    val description: String,
    val price: Double,
    val halfPrice: Double,
    val veg: Boolean,
    val available: Boolean,
    val prepStation: String,
    val modifiersJson: String,
    val sortOrder: Long,
    val createdAtMillis: Long,
    val updatedAtMillis: Long
)

@Entity(tableName = "tables")
data class TableEntity(
    @PrimaryKey val id: String,
    val code: String,
    val name: String,
    val zone: String,
    val capacity: Long,
    val status: String,
    val guests: Long,
    val activeOrderId: String,
    val occupiedSinceMillis: Long,
    val createdAtMillis: Long,
    val updatedAtMillis: Long
)

@Entity(tableName = "orders")
data class OrderEntity(
    @PrimaryKey val id: String,
    val orderNumber: Long,
    val orderType: String,
    val status: String,
    val tableId: String,
    val tableCode: String,
    val customerName: String,
    val customerPhone: String,
    val externalRef: String,
    val itemsJson: String,
    val kotBatchesJson: String,
    val discountType: String,
    val discountValue: Double,
    val gstRateApplied: Double,
    val packingChargeApplied: Double,
    val serviceChargeApplied: Double,
    val subtotal: Double,
    val discountAmount: Double,
    val taxableAmount: Double,
    val cgstAmount: Double,
    val sgstAmount: Double,
    val roundOffAmount: Double,
    val grandTotal: Double,
    val notes: String,
    val billNumber: String,
    val createdAtMillis: Long,
    val updatedAtMillis: Long
)

@Entity(tableName = "bills")
data class BillEntity(
    @PrimaryKey val id: String,
    val billNumber: String,
    val orderId: String,
    val orderNumber: Long,
    val orderType: String,
    val tableCode: String,
    val customerName: String,
    val customerPhone: String,
    val itemCount: Long,
    val itemsSummaryJson: String,
    val subtotal: Double,
    val discountAmount: Double,
    val gstRateApplied: Double,
    val packingCharge: Double,
    val serviceCharge: Double,
    val cgstAmount: Double,
    val sgstAmount: Double,
    val roundOffAmount: Double,
    val grandTotal: Double,
    val paymentMode: String,
    val cashPaid: Double,
    val upiPaid: Double,
    val cardPaid: Double,
    val status: String,
    val voidReason: String,
    val createdAtMillis: Long,
    val updatedAtMillis: Long
)

@Entity(tableName = "license_state")
data class LicenseEntity(
    @PrimaryKey val id: String = "license",
    val activated: Boolean = false,
    val deviceCode: String = "",
    val utrReference: String = "",
    val activatedAtMillis: Long = 0L
)

@Entity(tableName = "local_accounts")
data class LocalAccountEntity(
    @PrimaryKey val email: String,
    val displayName: String,
    val passwordHash: String,
    val passwordSalt: String,
    val provider: String, // "LOCAL" or "GOOGLE"
    val isActiveSession: Boolean = false,
    val createdAtMillis: Long = System.currentTimeMillis()
)

// --- JSON & Model Mapping Helpers ---

private fun Long.toTimestamp(): Timestamp = Timestamp(Date(this))

internal fun encodeStringList(items: List<String>): String {
    val arr = JSONArray()
    items.forEach { arr.put(it) }
    return arr.toString()
}

internal fun decodeStringList(json: String): List<String> = runCatching {
    val arr = JSONArray(json)
    buildList {
        for (i in 0 until arr.length()) {
            val s = arr.optString(i)
            if (s.isNotEmpty()) add(s)
        }
    }
}.getOrDefault(emptyList())

internal fun encodeOrderLines(items: List<OrderLineItem>): String {
    val arr = JSONArray()
    items.forEach { line ->
        val obj = JSONObject()
        obj.put("lineId", line.lineId)
        obj.put("menuItemId", line.menuItemId)
        obj.put("name", line.name)
        obj.put("unitPrice", line.unitPrice)
        obj.put("quantity", line.quantity)
        obj.put("sentToKitchenQty", line.sentToKitchenQty)
        obj.put("veg", line.veg)
        obj.put("prepStation", line.prepStation)
        obj.put("portion", line.portion)
        obj.put("modifiers", JSONArray(line.modifiers))
        obj.put("note", line.note)
        arr.put(obj)
    }
    return arr.toString()
}

internal fun decodeOrderLineMaps(json: String): List<Map<String, Any>> = runCatching {
    val arr = JSONArray(json)
    buildList {
        for (i in 0 until arr.length()) {
            val obj = arr.optJSONObject(i) ?: continue
            val modArr = obj.optJSONArray("modifiers")
            val mods = buildList {
                if (modArr != null) {
                    for (j in 0 until modArr.length()) {
                        add(modArr.optString(j))
                    }
                }
            }
            add(
                mapOf(
                    "lineId" to obj.optString("lineId"),
                    "menuItemId" to obj.optString("menuItemId"),
                    "name" to obj.optString("name"),
                    "unitPrice" to obj.optDouble("unitPrice", 0.0),
                    "quantity" to obj.optInt("quantity", 1),
                    "sentToKitchenQty" to obj.optInt("sentToKitchenQty", 0),
                    "veg" to obj.optBoolean("veg", true),
                    "prepStation" to obj.optString("prepStation", PrepStation.KITCHEN.name),
                    "portion" to obj.optString("portion", "Full"),
                    "modifiers" to mods,
                    "note" to obj.optString("note")
                )
            )
        }
    }
}.getOrDefault(emptyList())

internal fun encodeKotBatches(batches: List<KotBatch>): String {
    val arr = JSONArray()
    batches.forEach { batch ->
        val obj = JSONObject()
        obj.put("kotNumber", batch.kotNumber)
        obj.put("printedAtMillis", batch.printedAtMillis)
        obj.put("lines", JSONArray(batch.lines))
        arr.put(obj)
    }
    return arr.toString()
}

internal fun decodeKotBatchMaps(json: String): List<Map<String, Any>> = runCatching {
    val arr = JSONArray(json)
    buildList {
        for (i in 0 until arr.length()) {
            val obj = arr.optJSONObject(i) ?: continue
            val linesArr = obj.optJSONArray("lines")
            val lines = buildList {
                if (linesArr != null) {
                    for (j in 0 until linesArr.length()) {
                        add(linesArr.optString(j))
                    }
                }
            }
            add(
                mapOf(
                    "kotNumber" to obj.optLong("kotNumber", 1L),
                    "printedAtMillis" to obj.optLong("printedAtMillis", 0L),
                    "lines" to lines
                )
            )
        }
    }
}.getOrDefault(emptyList())

internal fun encodeBillSummary(items: List<BillLineSummary>): String {
    val arr = JSONArray()
    items.forEach { row ->
        val obj = JSONObject()
        obj.put("name", row.name)
        obj.put("qty", row.qty)
        obj.put("price", row.price)
        obj.put("amount", row.amount)
        arr.put(obj)
    }
    return arr.toString()
}

internal fun decodeBillSummaryMaps(json: String): List<Map<String, Any>> = runCatching {
    val arr = JSONArray(json)
    buildList {
        for (i in 0 until arr.length()) {
            val obj = arr.optJSONObject(i) ?: continue
            add(
                mapOf(
                    "name" to obj.optString("name"),
                    "qty" to obj.optInt("qty", 1),
                    "price" to obj.optDouble("price", 0.0),
                    "amount" to obj.optDouble("amount", 0.0)
                )
            )
        }
    }
}.getOrDefault(emptyList())

fun ConfigEntity.toModel(): RestaurantConfig = RestaurantConfig(
    id = id,
    userId = "local",
    restaurantName = restaurantName,
    tagline = tagline,
    address = address,
    phone = phone,
    gstin = gstin,
    fssai = fssai,
    websiteUrl = websiteUrl,
    invoiceFooter = invoiceFooter,
    currencySymbol = currencySymbol,
    gstRatePercent = gstRatePercent,
    gstInclusive = gstInclusive,
    serviceChargePercent = serviceChargePercent,
    packingCharge = packingCharge,
    roundOffEnabled = roundOffEnabled,
    discountPresets = discountPresetsCsv.split(",")
        .mapNotNull { it.trim().toLongOrNull() }
        .filter { it in 1..100 }
        .take(10),
    acceptCash = acceptCash,
    acceptUpi = acceptUpi,
    acceptCard = acceptCard,
    kotPrinterName = kotPrinterName,
    kotPrinterAddress = kotPrinterAddress,
    billPrinterName = billPrinterName,
    billPrinterAddress = billPrinterAddress,
    separatePrinters = separatePrinters,
    paperWidthMm = paperWidthMm,
    printCopies = printCopies,
    autoCut = autoCut,
    openCashDrawer = openCashDrawer,
    showGstBreakdown = showGstBreakdown,
    showFssai = showFssai,
    showWebsiteUrl = showWebsiteUrl,
    showKotNotes = showKotNotes,
    accentKey = accentKey,
    gridDensity = gridDensity,
    hapticEnabled = hapticEnabled,
    soundEnabled = soundEnabled,
    nextOrderSeq = nextOrderSeq,
    nextKotSeq = nextKotSeq,
    nextBillSeq = nextBillSeq,
    createdAt = createdAtMillis.toTimestamp(),
    updatedAt = updatedAtMillis.toTimestamp()
)

fun CategoryEntity.toModel(): MenuCategory = MenuCategory(
    id = id,
    name = name,
    sortOrder = sortOrder,
    prepStation = prepStation,
    createdAt = createdAtMillis.toTimestamp(),
    updatedAt = updatedAtMillis.toTimestamp()
)

fun MenuItemEntity.toModel(): MenuItem = MenuItem(
    id = id,
    name = name,
    categoryId = categoryId,
    description = description,
    price = price,
    halfPrice = halfPrice,
    veg = veg,
    available = available,
    prepStation = prepStation,
    modifiers = decodeStringList(modifiersJson),
    sortOrder = sortOrder,
    createdAt = createdAtMillis.toTimestamp(),
    updatedAt = updatedAtMillis.toTimestamp()
)

fun TableEntity.toModel(): DiningTable = DiningTable(
    id = id,
    code = code,
    name = name,
    zone = zone,
    capacity = capacity,
    status = status.ifBlank { TableStatus.AVAILABLE.name },
    guests = guests,
    activeOrderId = activeOrderId,
    occupiedSinceMillis = occupiedSinceMillis,
    createdAt = createdAtMillis.toTimestamp(),
    updatedAt = updatedAtMillis.toTimestamp()
)

fun OrderEntity.toModel(): RestaurantOrder = RestaurantOrder(
    id = id,
    orderNumber = orderNumber,
    orderType = orderType,
    status = status,
    tableId = tableId,
    tableCode = tableCode,
    customerName = customerName,
    customerPhone = customerPhone,
    externalRef = externalRef,
    items = decodeOrderLineMaps(itemsJson),
    kotBatches = decodeKotBatchMaps(kotBatchesJson),
    discountType = discountType,
    discountValue = discountValue,
    gstRateApplied = gstRateApplied,
    packingChargeApplied = packingChargeApplied,
    serviceChargeApplied = serviceChargeApplied,
    subtotal = subtotal,
    discountAmount = discountAmount,
    taxableAmount = taxableAmount,
    cgstAmount = cgstAmount,
    sgstAmount = sgstAmount,
    roundOffAmount = roundOffAmount,
    grandTotal = grandTotal,
    notes = notes,
    billNumber = billNumber,
    createdAt = createdAtMillis.toTimestamp(),
    updatedAt = updatedAtMillis.toTimestamp()
)

fun BillEntity.toModel(): SettledBill = SettledBill(
    id = id,
    billNumber = billNumber,
    orderId = orderId,
    orderNumber = orderNumber,
    orderType = orderType,
    tableCode = tableCode,
    customerName = customerName,
    customerPhone = customerPhone,
    itemCount = itemCount,
    itemsSummary = decodeBillSummaryMaps(itemsSummaryJson),
    subtotal = subtotal,
    discountAmount = discountAmount,
    gstRateApplied = gstRateApplied,
    packingCharge = packingCharge,
    serviceCharge = serviceCharge,
    cgstAmount = cgstAmount,
    sgstAmount = sgstAmount,
    roundOffAmount = roundOffAmount,
    grandTotal = grandTotal,
    paymentMode = paymentMode,
    cashPaid = cashPaid,
    upiPaid = upiPaid,
    cardPaid = cardPaid,
    status = status,
    voidReason = voidReason,
    createdAt = createdAtMillis.toTimestamp(),
    updatedAt = updatedAtMillis.toTimestamp()
)

@Database(
    entities = [
        ConfigEntity::class,
        CategoryEntity::class,
        MenuItemEntity::class,
        TableEntity::class,
        OrderEntity::class,
        BillEntity::class,
        LicenseEntity::class,
        LocalAccountEntity::class
    ],
    version = 2,
    exportSchema = false
)
abstract class ChopalDatabase : RoomDatabase() {
    abstract fun chopalDao(): ChopalDao

    companion object {
        @Volatile
        private var INSTANCE: ChopalDatabase? = null

        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `local_accounts` (
                        `email` TEXT NOT NULL,
                        `displayName` TEXT NOT NULL,
                        `passwordHash` TEXT NOT NULL,
                        `passwordSalt` TEXT NOT NULL,
                        `provider` TEXT NOT NULL,
                        `isActiveSession` INTEGER NOT NULL DEFAULT 0,
                        `createdAtMillis` INTEGER NOT NULL DEFAULT 0,
                        PRIMARY KEY(`email`)
                    )
                    """.trimIndent()
                )
            }
        }

        fun getInstance(context: Context): ChopalDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    ChopalDatabase::class.java,
                    "chopal_pos_local.db"
                )
                    .addMigrations(MIGRATION_1_2)
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}
