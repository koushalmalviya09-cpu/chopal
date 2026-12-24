package com.example.data.firebase

import android.util.Log
import com.example.data.model.BillLineSummary
import com.example.data.model.DiningTable
import com.example.data.model.DiscountType
import com.example.data.model.KotBatch
import com.example.data.model.MenuCategory
import com.example.data.model.MenuItem
import com.example.data.model.OrderCalculator
import com.example.data.model.OrderLineItem
import com.example.data.model.OrderStatus
import com.example.data.model.OrderType
import com.example.data.model.PaymentMode
import com.example.data.model.RestaurantConfig
import com.example.data.model.RestaurantOrder
import com.example.data.model.SettledBill
import com.example.data.model.TableStatus
import com.example.data.seed.ChopalSeedData
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.FirebaseFirestoreSettings
import com.google.firebase.firestore.MetadataChanges
import com.google.firebase.firestore.PersistentCacheSettings
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

data class SnapshotMeta(
    val fromCache: Boolean = false,
    val hasPendingWrites: Boolean = false
)

data class ObservedData<T>(
    val value: T,
    val meta: SnapshotMeta
)

class ChopalRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) {
    init {
        enableOfflinePersistenceSafely()
    }

    private fun enableOfflinePersistenceSafely() {
        try {
            val settings = FirebaseFirestoreSettings.Builder()
                .setLocalCacheSettings(
                    PersistentCacheSettings.newBuilder()
                        .setSizeBytes(FirebaseFirestoreSettings.CACHE_SIZE_UNLIMITED)
                        .build()
                )
                .build()
            db.firestoreSettings = settings
        } catch (e: IllegalStateException) {
            // Firestore settings already configured once for this process; safe to ignore
            Log.d(TAG, "Offline cache already initialized: ${e.message}")
        } catch (e: Exception) {
            Log.w(TAG, "Could not configure offline cache: ${e.message}")
        }
    }

    private fun requireUserId(): String {
        return auth.currentUser?.uid
            ?: throw IllegalStateException("User must be signed in with Google before accessing Chopal POS.")
    }

    private fun restaurantDoc(uid: String) = db.collection("restaurants").document(uid)
    private fun categoriesCol(uid: String) = restaurantDoc(uid).collection("categories")
    private fun menuItemsCol(uid: String) = restaurantDoc(uid).collection("menu_items")
    private fun tablesCol(uid: String) = restaurantDoc(uid).collection("tables")
    private fun ordersCol(uid: String) = restaurantDoc(uid).collection("orders")
    private fun billsCol(uid: String) = restaurantDoc(uid).collection("bills")

    // --- Real-Time Observation Streams ---

    fun observeConfig(userId: String): Flow<ObservedData<RestaurantConfig?>> = flow {
        val path = "restaurants/$userId"
        emitAll(
            restaurantDoc(userId)
                .snapshots(MetadataChanges.INCLUDE)
                .map { snap ->
                    val cfg = snap.toObject(
                        RestaurantConfig::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                    ObservedData(
                        value = cfg,
                        meta = SnapshotMeta(
                            fromCache = snap.metadata.isFromCache,
                            hasPendingWrites = snap.metadata.hasPendingWrites()
                        )
                    )
                }
                .catch { error ->
                    logStreamError(error, OperationType.GET, path, userId)
                    throw error
                }
        )
    }

    fun observeCategories(userId: String): Flow<ObservedData<List<MenuCategory>>> = flow {
        val path = "restaurants/$userId/categories"
        emitAll(
            categoriesCol(userId)
                .snapshots(MetadataChanges.INCLUDE)
                .map { snap ->
                    val list = snap.toObjects(
                        MenuCategory::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedBy { it.sortOrder }
                    ObservedData(
                        value = list,
                        meta = SnapshotMeta(
                            fromCache = snap.metadata.isFromCache,
                            hasPendingWrites = snap.metadata.hasPendingWrites()
                        )
                    )
                }
                .catch { error ->
                    logStreamError(error, OperationType.LIST, path, userId)
                    throw error
                }
        )
    }

    fun observeMenuItems(userId: String): Flow<ObservedData<List<MenuItem>>> = flow {
        val path = "restaurants/$userId/menu_items"
        emitAll(
            menuItemsCol(userId)
                .snapshots(MetadataChanges.INCLUDE)
                .map { snap ->
                    val list = snap.toObjects(
                        MenuItem::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedBy { it.sortOrder }
                    ObservedData(
                        value = list,
                        meta = SnapshotMeta(
                            fromCache = snap.metadata.isFromCache,
                            hasPendingWrites = snap.metadata.hasPendingWrites()
                        )
                    )
                }
                .catch { error ->
                    logStreamError(error, OperationType.LIST, path, userId)
                    throw error
                }
        )
    }

    fun observeTables(userId: String): Flow<ObservedData<List<DiningTable>>> = flow {
        val path = "restaurants/$userId/tables"
        emitAll(
            tablesCol(userId)
                .snapshots(MetadataChanges.INCLUDE)
                .map { snap ->
                    val list = snap.toObjects(
                        DiningTable::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedWith(compareBy({ it.zone }, { it.code }))
                    ObservedData(
                        value = list,
                        meta = SnapshotMeta(
                            fromCache = snap.metadata.isFromCache,
                            hasPendingWrites = snap.metadata.hasPendingWrites()
                        )
                    )
                }
                .catch { error ->
                    logStreamError(error, OperationType.LIST, path, userId)
                    throw error
                }
        )
    }

    fun observeOrders(userId: String): Flow<ObservedData<List<RestaurantOrder>>> = flow {
        val path = "restaurants/$userId/orders"
        emitAll(
            ordersCol(userId)
                .snapshots(MetadataChanges.INCLUDE)
                .map { snap ->
                    val list = snap.toObjects(
                        RestaurantOrder::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedByDescending { it.orderNumber }
                    ObservedData(
                        value = list,
                        meta = SnapshotMeta(
                            fromCache = snap.metadata.isFromCache,
                            hasPendingWrites = snap.metadata.hasPendingWrites()
                        )
                    )
                }
                .catch { error ->
                    logStreamError(error, OperationType.LIST, path, userId)
                    throw error
                }
        )
    }

    fun observeBills(userId: String): Flow<ObservedData<List<SettledBill>>> = flow {
        val path = "restaurants/$userId/bills"
        emitAll(
            billsCol(userId)
                .snapshots(MetadataChanges.INCLUDE)
                .map { snap ->
                    val list = snap.toObjects(
                        SettledBill::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedByDescending { it.createdAt?.seconds ?: 0L }
                    ObservedData(
                        value = list,
                        meta = SnapshotMeta(
                            fromCache = snap.metadata.isFromCache,
                            hasPendingWrites = snap.metadata.hasPendingWrites()
                        )
                    )
                }
                .catch { error ->
                    logStreamError(error, OperationType.LIST, path, userId)
                    throw error
                }
        )
    }

    private fun logStreamError(error: Throwable, op: OperationType, path: String, expectedUid: String) {
        val firestoreError = generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        if (firestoreError == null && error is CancellationException) return
        val ex = firestoreError ?: (error as? Exception) ?: return
        if (auth.currentUser?.uid == expectedUid) {
            handleFirestoreError(ex, op, path)
        }
    }

    // --- Initial Seeding & Reset ---

    suspend fun ensureSeeded(userId: String): Result<Unit> = runMutation(
        op = OperationType.WRITE,
        path = "restaurants/$userId"
    ) {
        val uid = requireUserId()
        check(uid == userId) { "Signed-in user mismatch" }

        val configSnap = restaurantDoc(uid).get().await()
        val batch = db.batch()
        var hasWrites = false

        if (!configSnap.exists()) {
            val defaultConfig = mapOf(
                "userId" to uid,
                "restaurantName" to "Chopal",
                "tagline" to "Royal North Indian Kitchen & Tandoor",
                "address" to "14 Heritage Lane, MG Road, Indore",
                "phone" to "+91 98765 43210",
                "gstin" to "23AABCC1234D1Z5",
                "fssai" to "11424001000456",
                "websiteUrl" to "https://chopalrestaurant.com",
                "invoiceFooter" to "Thank you for dining at Chopal! Visit us again.",
                "currencySymbol" to "₹",
                "gstRatePercent" to 5.0,
                "gstInclusive" to false,
                "serviceChargePercent" to 0.0,
                "packingCharge" to 20.0,
                "roundOffEnabled" to true,
                "discountPresets" to listOf(5L, 10L, 15L, 20L),
                "acceptCash" to true,
                "acceptUpi" to true,
                "acceptCard" to true,
                "kotPrinterName" to "",
                "kotPrinterAddress" to "",
                "billPrinterName" to "",
                "billPrinterAddress" to "",
                "separatePrinters" to false,
                "paperWidthMm" to 58L,
                "printCopies" to 1L,
                "autoCut" to true,
                "openCashDrawer" to false,
                "showGstBreakdown" to true,
                "showFssai" to true,
                "showWebsiteUrl" to true,
                "showKotNotes" to true,
                "accentKey" to "AMBER",
                "gridDensity" to "COMFORTABLE",
                "hapticEnabled" to true,
                "soundEnabled" to true,
                "nextOrderSeq" to 101L,
                "nextKotSeq" to 1L,
                "nextBillSeq" to 1001L,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            batch.set(restaurantDoc(uid), defaultConfig)
            hasWrites = true
        }

        val catSnap = categoriesCol(uid).limit(1).get().await()
        if (catSnap.isEmpty) {
            ChopalSeedData.categories.forEach { cat ->
                batch.set(
                    categoriesCol(uid).document(cat.id),
                    mapOf(
                        "name" to cat.name,
                        "sortOrder" to cat.sortOrder,
                        "prepStation" to cat.prepStation.name,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }
            ChopalSeedData.menuItems.forEach { item ->
                batch.set(
                    menuItemsCol(uid).document(item.id),
                    mapOf(
                        "name" to item.name,
                        "categoryId" to item.categoryId,
                        "description" to item.description,
                        "price" to item.price,
                        "halfPrice" to item.halfPrice,
                        "veg" to item.veg,
                        "available" to true,
                        "prepStation" to item.prepStation.name,
                        "modifiers" to item.modifiers,
                        "sortOrder" to item.sortOrder,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }
            hasWrites = true
        }

        val tblSnap = tablesCol(uid).limit(1).get().await()
        if (tblSnap.isEmpty) {
            ChopalSeedData.tables.forEach { t ->
                batch.set(
                    tablesCol(uid).document(t.id),
                    mapOf(
                        "code" to t.code,
                        "name" to t.name,
                        "zone" to t.zone,
                        "capacity" to t.capacity,
                        "status" to TableStatus.AVAILABLE.name,
                        "guests" to 0L,
                        "activeOrderId" to "",
                        "occupiedSinceMillis" to 0L,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }
            hasWrites = true
        }

        if (hasWrites) {
            batch.commit().await()
        }
    }

    suspend fun reseedDefaultMenu(userId: String): Result<Unit> = runMutation(
        op = OperationType.WRITE,
        path = "restaurants/$userId/menu_items"
    ) {
        val uid = requireUserId()
        check(uid == userId)
        val batch = db.batch()
        ChopalSeedData.categories.forEach { cat ->
            batch.set(
                categoriesCol(uid).document(cat.id),
                mapOf(
                    "name" to cat.name,
                    "sortOrder" to cat.sortOrder,
                    "prepStation" to cat.prepStation.name,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
        }
        ChopalSeedData.menuItems.forEach { item ->
            batch.set(
                menuItemsCol(uid).document(item.id),
                mapOf(
                    "name" to item.name,
                    "categoryId" to item.categoryId,
                    "description" to item.description,
                    "price" to item.price,
                    "halfPrice" to item.halfPrice,
                    "veg" to item.veg,
                    "available" to true,
                    "prepStation" to item.prepStation.name,
                    "modifiers" to item.modifiers,
                    "sortOrder" to item.sortOrder,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
        }
        batch.commit().await()
    }

    // --- Restaurant Config Updates ---

    suspend fun updateConfigFields(userId: String, updates: Map<String, Any>): Result<Unit> =
        runMutation(OperationType.UPDATE, "restaurants/$userId") {
            val uid = requireUserId()
            check(uid == userId)
            val payload = updates.toMutableMap().apply {
                remove("userId")
                remove("createdAt")
                put("updatedAt", FieldValue.serverTimestamp())
            }
            restaurantDoc(uid).update(payload).await()
        }

    // --- Categories CRUD ---

    suspend fun saveCategory(
        userId: String,
        existingId: String?,
        name: String,
        prepStation: String,
        sortOrder: Long
    ): Result<Unit> = runMutation(OperationType.WRITE, "restaurants/$userId/categories") {
        val uid = requireUserId()
        val trimmed = name.trim().take(60)
        require(trimmed.isNotEmpty()) { "Category name cannot be empty" }
        if (existingId.isNullOrBlank()) {
            val ref = categoriesCol(uid).document()
            ref.set(
                mapOf(
                    "name" to trimmed,
                    "sortOrder" to sortOrder.coerceIn(0L, 1000L),
                    "prepStation" to prepStation,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
        } else {
            categoriesCol(uid).document(existingId).update(
                mapOf(
                    "name" to trimmed,
                    "sortOrder" to sortOrder.coerceIn(0L, 1000L),
                    "prepStation" to prepStation,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
        }
    }

    suspend fun deleteCategory(userId: String, categoryId: String): Result<Unit> =
        runMutation(OperationType.DELETE, "restaurants/$userId/categories/$categoryId") {
            val uid = requireUserId()
            categoriesCol(uid).document(categoryId).delete().await()
        }

    // --- Menu Items CRUD ---

    suspend fun saveMenuItem(
        userId: String,
        existingId: String?,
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
    ): Result<Unit> = runMutation(OperationType.WRITE, "restaurants/$userId/menu_items") {
        val uid = requireUserId()
        val trimmedName = name.trim().take(100)
        require(trimmedName.isNotEmpty()) { "Dish name is required" }
        require(categoryId.isNotBlank()) { "Category is required" }
        val cleanMods = modifiers.map { it.trim().take(40) }.filter { it.isNotEmpty() }.take(20)
        if (existingId.isNullOrBlank()) {
            menuItemsCol(uid).document().set(
                mapOf(
                    "name" to trimmedName,
                    "categoryId" to categoryId,
                    "description" to description.trim().take(280),
                    "price" to price.coerceIn(0.0, 100000.0),
                    "halfPrice" to halfPrice.coerceIn(0.0, 100000.0),
                    "veg" to veg,
                    "available" to available,
                    "prepStation" to prepStation,
                    "modifiers" to cleanMods,
                    "sortOrder" to sortOrder.coerceIn(0L, 10000L),
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
        } else {
            menuItemsCol(uid).document(existingId).update(
                mapOf(
                    "name" to trimmedName,
                    "categoryId" to categoryId,
                    "description" to description.trim().take(280),
                    "price" to price.coerceIn(0.0, 100000.0),
                    "halfPrice" to halfPrice.coerceIn(0.0, 100000.0),
                    "veg" to veg,
                    "available" to available,
                    "prepStation" to prepStation,
                    "modifiers" to cleanMods,
                    "sortOrder" to sortOrder.coerceIn(0L, 10000L),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
        }
    }

    suspend fun toggleItemAvailability(userId: String, itemId: String, available: Boolean): Result<Unit> =
        runMutation(OperationType.UPDATE, "restaurants/$userId/menu_items/$itemId") {
            val uid = requireUserId()
            menuItemsCol(uid).document(itemId).update(
                mapOf(
                    "available" to available,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
        }

    suspend fun deleteMenuItem(userId: String, itemId: String): Result<Unit> =
        runMutation(OperationType.DELETE, "restaurants/$userId/menu_items/$itemId") {
            val uid = requireUserId()
            menuItemsCol(uid).document(itemId).delete().await()
        }

    // --- Dining Tables CRUD & Actions ---

    suspend fun saveTable(
        userId: String,
        existingId: String?,
        code: String,
        name: String,
        zone: String,
        capacity: Long
    ): Result<Unit> = runMutation(OperationType.WRITE, "restaurants/$userId/tables") {
        val uid = requireUserId()
        val cleanCode = code.trim().uppercase().take(20)
        val cleanName = name.trim().take(60).ifEmpty { "Table $cleanCode" }
        val cleanZone = zone.trim().take(50).ifEmpty { "Main Hall" }
        require(cleanCode.isNotEmpty()) { "Table code is required" }
        if (existingId.isNullOrBlank()) {
            tablesCol(uid).document().set(
                mapOf(
                    "code" to cleanCode,
                    "name" to cleanName,
                    "zone" to cleanZone,
                    "capacity" to capacity.coerceIn(1L, 50L),
                    "status" to TableStatus.AVAILABLE.name,
                    "guests" to 0L,
                    "activeOrderId" to "",
                    "occupiedSinceMillis" to 0L,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
        } else {
            tablesCol(uid).document(existingId).update(
                mapOf(
                    "code" to cleanCode,
                    "name" to cleanName,
                    "zone" to cleanZone,
                    "capacity" to capacity.coerceIn(1L, 50L),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
        }
    }

    suspend fun deleteTable(userId: String, tableId: String): Result<Unit> =
        runMutation(OperationType.DELETE, "restaurants/$userId/tables/$tableId") {
            val uid = requireUserId()
            tablesCol(uid).document(tableId).delete().await()
        }

    suspend fun setTableReserved(userId: String, tableId: String, reserved: Boolean): Result<Unit> =
        runMutation(OperationType.UPDATE, "restaurants/$userId/tables/$tableId") {
            val uid = requireUserId()
            tablesCol(uid).document(tableId).update(
                mapOf(
                    "status" to if (reserved) TableStatus.RESERVED.name else TableStatus.AVAILABLE.name,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
        }

    suspend fun transferTableOrder(
        userId: String,
        sourceTable: DiningTable,
        targetTable: DiningTable
    ): Result<Unit> = runMutation(OperationType.WRITE, "restaurants/$userId/tables") {
        val uid = requireUserId()
        require(sourceTable.activeOrderId.isNotBlank()) { "Source table has no active order" }
        val batch = db.batch()
        batch.update(
            tablesCol(uid).document(targetTable.id),
            mapOf(
                "status" to sourceTable.status,
                "guests" to sourceTable.guests.coerceAtLeast(1L),
                "activeOrderId" to sourceTable.activeOrderId,
                "occupiedSinceMillis" to (sourceTable.occupiedSinceMillis.takeIf { it > 0L } ?: System.currentTimeMillis()),
                "updatedAt" to FieldValue.serverTimestamp()
            )
        )
        batch.update(
            tablesCol(uid).document(sourceTable.id),
            mapOf(
                "status" to TableStatus.AVAILABLE.name,
                "guests" to 0L,
                "activeOrderId" to "",
                "occupiedSinceMillis" to 0L,
                "updatedAt" to FieldValue.serverTimestamp()
            )
        )
        batch.update(
            ordersCol(uid).document(sourceTable.activeOrderId),
            mapOf(
                "tableId" to targetTable.id,
                "tableCode" to targetTable.code,
                "updatedAt" to FieldValue.serverTimestamp()
            )
        )
        batch.commit().await()
    }

    suspend fun mergeTableOrders(
        userId: String,
        sourceTable: DiningTable,
        targetTable: DiningTable,
        sourceOrder: RestaurantOrder,
        targetOrder: RestaurantOrder,
        config: RestaurantConfig
    ): Result<Unit> = runMutation(OperationType.WRITE, "restaurants/$userId/orders") {
        val uid = requireUserId()
        val combinedItems = targetOrder.parsedItems() + sourceOrder.parsedItems()
        val combinedKots = targetOrder.parsedKotBatches() + sourceOrder.parsedKotBatches()
        val orderType = OrderType.fromRaw(targetOrder.orderType)
        val discountType = DiscountType.fromRaw(targetOrder.discountType)
        val calc = OrderCalculator.calculate(combinedItems, orderType, discountType, targetOrder.discountValue, config)

        val batch = db.batch()
        batch.update(
            ordersCol(uid).document(targetOrder.id),
            mapOf(
                "items" to combinedItems.map { it.toMap() },
                "kotBatches" to combinedKots.map { it.toMap() },
                "packingChargeApplied" to calc.packingCharge,
                "serviceChargeApplied" to calc.serviceCharge,
                "subtotal" to calc.subtotal,
                "discountAmount" to calc.discountAmount,
                "taxableAmount" to calc.taxableAmount,
                "cgstAmount" to calc.cgstAmount,
                "sgstAmount" to calc.sgstAmount,
                "roundOffAmount" to calc.roundOffAmount,
                "grandTotal" to calc.grandTotal,
                "notes" to listOf(targetOrder.notes, "Merged ${sourceTable.code}").filter { it.isNotBlank() }.joinToString(" | ").take(300),
                "updatedAt" to FieldValue.serverTimestamp()
            )
        )
        batch.update(
            ordersCol(uid).document(sourceOrder.id),
            mapOf(
                "status" to OrderStatus.CANCELLED.name,
                "notes" to "Merged into ${targetTable.code} (#${targetOrder.orderNumber})",
                "updatedAt" to FieldValue.serverTimestamp()
            )
        )
        batch.update(
            tablesCol(uid).document(targetTable.id),
            mapOf(
                "guests" to (targetTable.guests + sourceTable.guests).coerceAtMost(60L),
                "updatedAt" to FieldValue.serverTimestamp()
            )
        )
        batch.update(
            tablesCol(uid).document(sourceTable.id),
            mapOf(
                "status" to TableStatus.AVAILABLE.name,
                "guests" to 0L,
                "activeOrderId" to "",
                "occupiedSinceMillis" to 0L,
                "updatedAt" to FieldValue.serverTimestamp()
            )
        )
        batch.commit().await()
    }

    // --- Orders & Delta KOT ---

    suspend fun saveOrUpdateOrder(
        userId: String,
        existingOrderId: String?,
        orderNumber: Long,
        orderType: OrderType,
        tableId: String,
        tableCode: String,
        guests: Long,
        customerName: String,
        customerPhone: String,
        externalRef: String,
        items: List<OrderLineItem>,
        kotBatches: List<KotBatch>,
        status: OrderStatus,
        discountType: DiscountType,
        discountValue: Double,
        notes: String,
        config: RestaurantConfig,
        incrementOrderSeq: Boolean
    ): Result<String> = runMutation(OperationType.WRITE, "restaurants/$userId/orders") {
        val uid = requireUserId()
        val calc = OrderCalculator.calculate(items, orderType, discountType, discountValue, config)
        val batch = db.batch()
        val orderRef = if (existingOrderId.isNullOrBlank()) {
            ordersCol(uid).document()
        } else {
            ordersCol(uid).document(existingOrderId)
        }

        if (existingOrderId.isNullOrBlank()) {
            val payload = mapOf(
                "orderNumber" to orderNumber,
                "orderType" to orderType.name,
                "status" to status.name,
                "tableId" to tableId.take(128),
                "tableCode" to tableCode.take(20),
                "customerName" to customerName.trim().take(100),
                "customerPhone" to customerPhone.trim().take(40),
                "externalRef" to externalRef.trim().take(80),
                "items" to items.take(100).map { it.toMap() },
                "kotBatches" to kotBatches.take(50).map { it.toMap() },
                "discountType" to discountType.name,
                "discountValue" to discountValue.coerceIn(0.0, 1000000.0),
                "packingChargeApplied" to calc.packingCharge,
                "serviceChargeApplied" to calc.serviceCharge,
                "subtotal" to calc.subtotal,
                "discountAmount" to calc.discountAmount,
                "taxableAmount" to calc.taxableAmount,
                "cgstAmount" to calc.cgstAmount,
                "sgstAmount" to calc.sgstAmount,
                "roundOffAmount" to calc.roundOffAmount,
                "grandTotal" to calc.grandTotal,
                "notes" to notes.trim().take(300),
                "billNumber" to "",
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            batch.set(orderRef, payload)
        } else {
            val payload = mapOf(
                "orderType" to orderType.name,
                "status" to status.name,
                "tableId" to tableId.take(128),
                "tableCode" to tableCode.take(20),
                "customerName" to customerName.trim().take(100),
                "customerPhone" to customerPhone.trim().take(40),
                "externalRef" to externalRef.trim().take(80),
                "items" to items.take(100).map { it.toMap() },
                "kotBatches" to kotBatches.take(50).map { it.toMap() },
                "discountType" to discountType.name,
                "discountValue" to discountValue.coerceIn(0.0, 1000000.0),
                "packingChargeApplied" to calc.packingCharge,
                "serviceChargeApplied" to calc.serviceCharge,
                "subtotal" to calc.subtotal,
                "discountAmount" to calc.discountAmount,
                "taxableAmount" to calc.taxableAmount,
                "cgstAmount" to calc.cgstAmount,
                "sgstAmount" to calc.sgstAmount,
                "roundOffAmount" to calc.roundOffAmount,
                "grandTotal" to calc.grandTotal,
                "notes" to notes.trim().take(300),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            batch.update(orderRef, payload)
        }

        if (orderType == OrderType.DINE_IN && tableId.isNotBlank()) {
            val tableStatus = when (status) {
                OrderStatus.BILLED -> TableStatus.BILLED.name
                OrderStatus.SETTLED, OrderStatus.CANCELLED -> TableStatus.AVAILABLE.name
                else -> TableStatus.OCCUPIED.name
            }
            val tblUpdates = mutableMapOf<String, Any>(
                "status" to tableStatus,
                "guests" to if (tableStatus == TableStatus.AVAILABLE.name) 0L else guests.coerceIn(1L, 60L),
                "activeOrderId" to if (tableStatus == TableStatus.AVAILABLE.name) "" else orderRef.id,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (existingOrderId.isNullOrBlank()) {
                tblUpdates["occupiedSinceMillis"] = System.currentTimeMillis()
            } else if (tableStatus == TableStatus.AVAILABLE.name) {
                tblUpdates["occupiedSinceMillis"] = 0L
            }
            batch.update(tablesCol(uid).document(tableId), tblUpdates)
        }

        if (incrementOrderSeq) {
            batch.update(
                restaurantDoc(uid),
                mapOf(
                    "nextOrderSeq" to FieldValue.increment(1L),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
        }

        batch.commit().await()
        orderRef.id
    }

    suspend fun advanceKotSequence(userId: String): Result<Unit> =
        runMutation(OperationType.UPDATE, "restaurants/$userId") {
            val uid = requireUserId()
            restaurantDoc(uid).update(
                mapOf(
                    "nextKotSeq" to FieldValue.increment(1L),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
        }

    suspend fun updateOrderStatus(
        userId: String,
        orderId: String,
        status: OrderStatus,
        tableId: String = ""
    ): Result<Unit> = runMutation(OperationType.UPDATE, "restaurants/$userId/orders/$orderId") {
        val uid = requireUserId()
        val batch = db.batch()
        batch.update(
            ordersCol(uid).document(orderId),
            mapOf(
                "status" to status.name,
                "updatedAt" to FieldValue.serverTimestamp()
            )
        )
        if (tableId.isNotBlank()) {
            val tblStatus = when (status) {
                OrderStatus.BILLED -> TableStatus.BILLED.name
                OrderStatus.CANCELLED, OrderStatus.SETTLED -> TableStatus.AVAILABLE.name
                else -> TableStatus.OCCUPIED.name
            }
            val map = mutableMapOf<String, Any>(
                "status" to tblStatus,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (tblStatus == TableStatus.AVAILABLE.name) {
                map["guests"] = 0L
                map["activeOrderId"] = ""
                map["occupiedSinceMillis"] = 0L
            }
            batch.update(tablesCol(uid).document(tableId), map)
        }
        batch.commit().await()
    }

    // --- Bill Settlement & Void ---

    suspend fun settleOrder(
        userId: String,
        order: RestaurantOrder,
        billNumber: String,
        paymentMode: PaymentMode,
        cashPaid: Double,
        upiPaid: Double,
        cardPaid: Double
    ): Result<SettledBill> = runMutation(OperationType.WRITE, "restaurants/$userId/bills") {
        val uid = requireUserId()
        val parsed = order.parsedItems()
        val summary = parsed.map {
            BillLineSummary(
                name = it.name + if (it.portion == "Half") " (H)" else "",
                qty = it.quantity,
                price = it.unitPrice,
                amount = it.lineTotal
            ).toMap()
        }
        val billRef = billsCol(uid).document()
        val batch = db.batch()

        val billPayload = mapOf(
            "billNumber" to billNumber,
            "orderId" to order.id,
            "orderNumber" to order.orderNumber,
            "orderType" to order.orderType,
            "tableCode" to order.tableCode,
            "customerName" to order.customerName,
            "customerPhone" to order.customerPhone,
            "itemCount" to parsed.sumOf { it.quantity }.toLong(),
            "itemsSummary" to summary.take(100),
            "subtotal" to order.subtotal,
            "discountAmount" to order.discountAmount,
            "packingCharge" to order.packingChargeApplied,
            "serviceCharge" to order.serviceChargeApplied,
            "cgstAmount" to order.cgstAmount,
            "sgstAmount" to order.sgstAmount,
            "roundOffAmount" to order.roundOffAmount,
            "grandTotal" to order.grandTotal,
            "paymentMode" to paymentMode.name,
            "cashPaid" to cashPaid.coerceAtLeast(0.0),
            "upiPaid" to upiPaid.coerceAtLeast(0.0),
            "cardPaid" to cardPaid.coerceAtLeast(0.0),
            "status" to "PAID",
            "voidReason" to "",
            "createdAt" to FieldValue.serverTimestamp(),
            "updatedAt" to FieldValue.serverTimestamp()
        )
        batch.set(billRef, billPayload)

        batch.update(
            ordersCol(uid).document(order.id),
            mapOf(
                "status" to OrderStatus.SETTLED.name,
                "billNumber" to billNumber,
                "updatedAt" to FieldValue.serverTimestamp()
            )
        )

        if (order.tableId.isNotBlank()) {
            batch.update(
                tablesCol(uid).document(order.tableId),
                mapOf(
                    "status" to TableStatus.AVAILABLE.name,
                    "guests" to 0L,
                    "activeOrderId" to "",
                    "occupiedSinceMillis" to 0L,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
        }

        batch.update(
            restaurantDoc(uid),
            mapOf(
                "nextBillSeq" to FieldValue.increment(1L),
                "updatedAt" to FieldValue.serverTimestamp()
            )
        )

        batch.commit().await()

        SettledBill(
            id = billRef.id,
            billNumber = billNumber,
            orderId = order.id,
            orderNumber = order.orderNumber,
            orderType = order.orderType,
            tableCode = order.tableCode,
            customerName = order.customerName,
            customerPhone = order.customerPhone,
            itemCount = parsed.sumOf { it.quantity }.toLong(),
            itemsSummary = summary,
            subtotal = order.subtotal,
            discountAmount = order.discountAmount,
            packingCharge = order.packingChargeApplied,
            serviceCharge = order.serviceChargeApplied,
            cgstAmount = order.cgstAmount,
            sgstAmount = order.sgstAmount,
            roundOffAmount = order.roundOffAmount,
            grandTotal = order.grandTotal,
            paymentMode = paymentMode.name,
            cashPaid = cashPaid,
            upiPaid = upiPaid,
            cardPaid = cardPaid,
            status = "PAID"
        )
    }

    suspend fun voidBill(userId: String, billId: String, reason: String): Result<Unit> =
        runMutation(OperationType.UPDATE, "restaurants/$userId/bills/$billId") {
            val uid = requireUserId()
            billsCol(uid).document(billId).update(
                mapOf(
                    "status" to "VOID",
                    "voidReason" to reason.trim().take(200).ifEmpty { "Voided by cashier" },
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
        }

    // --- Safe Mutation Wrapper ---

    private suspend fun <T> runMutation(
        op: OperationType,
        path: String,
        block: suspend () -> T
    ): Result<T> {
        return try {
            Result.success(block())
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, op, path)
            Result.failure(e)
        }
    }

    companion object {
        private const val TAG = "ChopalRepo"
    }
}
