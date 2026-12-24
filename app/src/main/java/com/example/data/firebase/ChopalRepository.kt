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
import com.example.data.model.naturalCodeComparator
import com.example.data.model.safeFinite
import com.example.data.seed.ChopalSeedData
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import java.util.UUID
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
                    ).sortedWith(Comparator { a, b ->
                        val zoneCmp = a.zone.compareTo(b.zone, ignoreCase = true)
                        if (zoneCmp != 0) zoneCmp else naturalCodeComparator(a.code, b.code)
                    })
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
                    ).sortedWith(
                        compareByDescending<SettledBill> { it.createdAt?.seconds ?: 0L }
                            .thenByDescending { it.createdAt?.nanoseconds ?: 0 }
                    )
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
        check(uid == userId) { "Signed-in user mismatch" }

        // Read existing IDs so we call update() (preserving immutable createdAt) on existing docs
        val existingCatIds = categoriesCol(uid).get().await().documents.mapTo(mutableSetOf()) { it.id }
        val existingItemIds = menuItemsCol(uid).get().await().documents.mapTo(mutableSetOf()) { it.id }

        val batch = db.batch()
        ChopalSeedData.categories.forEach { cat ->
            val ref = categoriesCol(uid).document(cat.id)
            if (existingCatIds.contains(cat.id)) {
                batch.update(
                    ref,
                    mapOf(
                        "name" to cat.name,
                        "sortOrder" to cat.sortOrder,
                        "prepStation" to cat.prepStation.name,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            } else {
                batch.set(
                    ref,
                    mapOf(
                        "name" to cat.name,
                        "sortOrder" to cat.sortOrder,
                        "prepStation" to cat.prepStation.name,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }
        }
        ChopalSeedData.menuItems.forEach { item ->
            val ref = menuItemsCol(uid).document(item.id)
            if (existingItemIds.contains(item.id)) {
                batch.update(
                    ref,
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
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            } else {
                batch.set(
                    ref,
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
        }
        batch.commit().await()
    }

    // --- Restaurant Config Updates ---

    suspend fun updateConfigFields(userId: String, updates: Map<String, Any>): Result<Unit> =
        runMutation(OperationType.UPDATE, "restaurants/$userId") {
            val uid = requireUserId()
            check(uid == userId) { "Signed-in user mismatch" }
            val allowedKeys = setOf(
                "restaurantName", "tagline", "address", "phone", "gstin", "fssai",
                "websiteUrl", "invoiceFooter", "currencySymbol", "gstRatePercent",
                "gstInclusive", "serviceChargePercent", "packingCharge", "roundOffEnabled",
                "discountPresets", "acceptCash", "acceptUpi", "acceptCard",
                "kotPrinterName", "kotPrinterAddress", "billPrinterName", "billPrinterAddress",
                "separatePrinters", "paperWidthMm", "printCopies", "autoCut",
                "openCashDrawer", "showGstBreakdown", "showFssai", "showWebsiteUrl",
                "showKotNotes", "accentKey", "gridDensity", "hapticEnabled", "soundEnabled"
            )
            val payload = mutableMapOf<String, Any>()
            updates.forEach { (key, value) ->
                if (key !in allowedKeys) return@forEach
                val normalized: Any = when (key) {
                    "restaurantName" -> (value as? String)?.trim()?.take(80)?.ifEmpty { "Chopal" } ?: "Chopal"
                    "currencySymbol" -> (value as? String)?.trim()?.take(8)?.ifEmpty { "₹" } ?: "₹"
                    "paperWidthMm" -> when (val n = (value as? Number)?.toLong()) {
                        80L -> 80L
                        else -> if (n == 58L) 58L else 58L
                    }
                    "printCopies" -> ((value as? Number)?.toLong() ?: 1L).coerceIn(1L, 5L)
                    "gstRatePercent" -> safeFinite((value as? Number)?.toDouble() ?: 5.0, 0.0, 40.0)
                    "serviceChargePercent" -> safeFinite((value as? Number)?.toDouble() ?: 0.0, 0.0, 30.0)
                    "packingCharge" -> safeFinite((value as? Number)?.toDouble() ?: 0.0, 0.0, 5000.0)
                    else -> value
                }
                payload[key] = normalized
            }
            payload["updatedAt"] = FieldValue.serverTimestamp()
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
        check(uid == userId) { "Signed-in user mismatch" }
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
            check(uid == userId) { "Signed-in user mismatch" }
            val referencing = menuItemsCol(uid).whereEqualTo("categoryId", categoryId).limit(1).get().await()
            check(referencing.isEmpty) { "Move or delete dishes in this category first." }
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
        check(uid == userId) { "Signed-in user mismatch" }
        val trimmedName = name.trim().take(100)
        require(trimmedName.isNotEmpty()) { "Dish name is required" }
        require(categoryId.isNotBlank()) { "Category is required" }
        val safePrice = safeFinite(price, 0.0, 100000.0)
        val safeHalf = safeFinite(halfPrice, 0.0, 100000.0)
        require(safeHalf == 0.0 || safeHalf <= safePrice) { "Half portion price cannot exceed Full price." }
        val cleanMods = modifiers.map { it.trim().take(40) }.filter { it.isNotEmpty() }.take(20)
        if (existingId.isNullOrBlank()) {
            menuItemsCol(uid).document().set(
                mapOf(
                    "name" to trimmedName,
                    "categoryId" to categoryId,
                    "description" to description.trim().take(280),
                    "price" to safePrice,
                    "halfPrice" to safeHalf,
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
                    "price" to safePrice,
                    "halfPrice" to safeHalf,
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
            check(uid == userId) { "Signed-in user mismatch" }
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
            check(uid == userId) { "Signed-in user mismatch" }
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
        check(uid == userId) { "Signed-in user mismatch" }
        val cleanCode = code.trim().uppercase().take(20)
        val cleanName = name.trim().take(60).ifEmpty { "Table $cleanCode" }
        val cleanZone = zone.trim().take(50).ifEmpty { "Main Hall" }
        require(cleanCode.isNotEmpty()) { "Table code is required" }

        val dupSnap = tablesCol(uid).whereEqualTo("code", cleanCode).get().await()
        val hasDuplicate = dupSnap.documents.any { it.id != existingId }
        require(!hasDuplicate) { "Table code $cleanCode already exists." }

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
            check(uid == userId) { "Signed-in user mismatch" }
            val snap = tablesCol(uid).document(tableId).get().await()
            val activeOrderId = snap.getString("activeOrderId").orEmpty()
            val status = snap.getString("status").orEmpty()
            check(activeOrderId.isBlank() && status != TableStatus.OCCUPIED.name && status != TableStatus.BILLED.name) {
                "Settle or transfer the active order on this table before deleting it."
            }
            tablesCol(uid).document(tableId).delete().await()
        }

    suspend fun setTableReserved(userId: String, tableId: String, reserved: Boolean): Result<Unit> =
        runMutation(OperationType.UPDATE, "restaurants/$userId/tables/$tableId") {
            val uid = requireUserId()
            check(uid == userId) { "Signed-in user mismatch" }
            val snap = tablesCol(uid).document(tableId).get().await()
            val activeOrderId = snap.getString("activeOrderId").orEmpty()
            check(activeOrderId.isBlank()) { "Cannot reserve a table with an active order." }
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
        check(uid == userId) { "Signed-in user mismatch" }
        require(sourceTable.id != targetTable.id) { "Choose a different destination table." }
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
        check(uid == userId) { "Signed-in user mismatch" }
        require(sourceTable.id != targetTable.id && sourceOrder.id != targetOrder.id) {
            "Select two different tables to merge."
        }
        val srcStatus = OrderStatus.fromRaw(sourceOrder.status)
        val tgtStatus = OrderStatus.fromRaw(targetOrder.status)
        check(srcStatus != OrderStatus.SETTLED && srcStatus != OrderStatus.CANCELLED) {
            "Source order is already closed."
        }
        check(tgtStatus != OrderStatus.SETTLED && tgtStatus != OrderStatus.CANCELLED) {
            "Target order is already closed."
        }

        val usedIds = mutableSetOf<String>()
        val combinedItems = (targetOrder.parsedItems() + sourceOrder.parsedItems()).map { line ->
            val uniqueId = if (line.lineId.isBlank() || !usedIds.add(line.lineId)) {
                val fresh = UUID.randomUUID().toString()
                usedIds.add(fresh)
                fresh
            } else {
                line.lineId
            }
            line.copy(lineId = uniqueId)
        }.take(100)
        val combinedKots = (targetOrder.parsedKotBatches() + sourceOrder.parsedKotBatches()).take(50)
        val hasUnsentItems = combinedItems.any { it.unsentQty > 0 }
        val nextTargetTableStatus = if (hasUnsentItems && targetTable.status == TableStatus.BILLED.name) {
            TableStatus.OCCUPIED.name
        } else {
            targetTable.status
        }
        val nextTargetOrderStatus = if (hasUnsentItems && tgtStatus == OrderStatus.BILLED) {
            OrderStatus.PREPARING.name
        } else {
            targetOrder.status
        }

        val orderType = OrderType.fromRaw(targetOrder.orderType)
        val discountType = DiscountType.fromRaw(targetOrder.discountType)
        val safeGst = safeFinite(config.gstRatePercent, 0.0, 40.0)
        val calc = OrderCalculator.calculate(combinedItems, orderType, discountType, targetOrder.discountValue, config)

        val batch = db.batch()
        batch.update(
            ordersCol(uid).document(targetOrder.id),
            mapOf(
                "status" to nextTargetOrderStatus,
                "items" to combinedItems.map { it.toMap() },
                "kotBatches" to combinedKots.map { it.toMap() },
                "gstRateApplied" to safeGst,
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
                "tableId" to "",
                "tableCode" to "",
                "notes" to "Merged into ${targetTable.code} (#${targetOrder.orderNumber})".take(300),
                "updatedAt" to FieldValue.serverTimestamp()
            )
        )
        batch.update(
            tablesCol(uid).document(targetTable.id),
            mapOf(
                "status" to nextTargetTableStatus,
                "guests" to (targetTable.guests + sourceTable.guests).coerceIn(1L, 60L),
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
        previousTableId: String = "",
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
        incrementOrderSeq: Boolean,
        incrementKotSeq: Boolean = false
    ): Result<String> = runMutation(OperationType.WRITE, "restaurants/$userId/orders") {
        val uid = requireUserId()
        check(uid == userId) { "Signed-in user mismatch" }
        val safeGst = safeFinite(config.gstRatePercent, 0.0, 40.0)
        val clampedDiscountVal = when (discountType) {
            DiscountType.NONE -> 0.0
            DiscountType.PERCENT -> safeFinite(discountValue, 0.0, 100.0)
            DiscountType.FLAT -> safeFinite(discountValue, 0.0, 1000000.0)
        }
        val cappedItems = items.take(100)
        val cappedKots = kotBatches.take(50)
        val calc = OrderCalculator.calculate(cappedItems, orderType, discountType, clampedDiscountVal, config)
        val batch = db.batch()
        val orderRef = if (existingOrderId.isNullOrBlank()) {
            ordersCol(uid).document()
        } else {
            ordersCol(uid).document(existingOrderId)
        }

        val commonFields = mapOf(
            "orderType" to orderType.name,
            "status" to status.name,
            "tableId" to if (orderType == OrderType.DINE_IN) tableId.take(128) else "",
            "tableCode" to if (orderType == OrderType.DINE_IN) tableCode.take(20) else "",
            "customerName" to customerName.trim().take(100),
            "customerPhone" to customerPhone.trim().take(40),
            "externalRef" to externalRef.trim().take(80),
            "items" to cappedItems.map { it.toMap() },
            "kotBatches" to cappedKots.map { it.toMap() },
            "discountType" to discountType.name,
            "discountValue" to clampedDiscountVal,
            "gstRateApplied" to safeGst,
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

        if (existingOrderId.isNullOrBlank()) {
            val payload = commonFields.toMutableMap().apply {
                put("orderNumber", orderNumber.coerceIn(1L, 9999999L))
                put("billNumber", "")
                put("createdAt", FieldValue.serverTimestamp())
            }
            batch.set(orderRef, payload)
        } else {
            batch.update(orderRef, commonFields)
        }

        val newTableId = if (orderType == OrderType.DINE_IN) tableId else ""
        // Free old table when order switched away from DINE_IN or moved to a different table
        if (previousTableId.isNotBlank() && previousTableId != newTableId) {
            batch.update(
                tablesCol(uid).document(previousTableId),
                mapOf(
                    "status" to TableStatus.AVAILABLE.name,
                    "guests" to 0L,
                    "activeOrderId" to "",
                    "occupiedSinceMillis" to 0L,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
        }

        if (newTableId.isNotBlank()) {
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
            if (tableStatus == TableStatus.AVAILABLE.name) {
                tblUpdates["occupiedSinceMillis"] = 0L
            } else if (existingOrderId.isNullOrBlank() || previousTableId != newTableId) {
                tblUpdates["occupiedSinceMillis"] = System.currentTimeMillis()
            }
            batch.update(tablesCol(uid).document(newTableId), tblUpdates)
        }

        if (incrementOrderSeq || incrementKotSeq) {
            val seqUpdates = mutableMapOf<String, Any>(
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (incrementOrderSeq) seqUpdates["nextOrderSeq"] = FieldValue.increment(1L)
            if (incrementKotSeq) seqUpdates["nextKotSeq"] = FieldValue.increment(1L)
            batch.update(restaurantDoc(uid), seqUpdates)
        }

        batch.commit().await()
        orderRef.id
    }

    suspend fun updateOrderStatus(
        userId: String,
        orderId: String,
        status: OrderStatus,
        tableId: String = ""
    ): Result<Unit> = runMutation(OperationType.UPDATE, "restaurants/$userId/orders/$orderId") {
        val uid = requireUserId()
        check(uid == userId) { "Signed-in user mismatch" }
        val orderSnap = ordersCol(uid).document(orderId).get().await()
        val currentStatus = OrderStatus.fromRaw(orderSnap.getString("status"))
        check(currentStatus != OrderStatus.SETTLED && currentStatus != OrderStatus.CANCELLED) {
            "Closed orders cannot be updated."
        }
        val batch = db.batch()
        batch.update(
            ordersCol(uid).document(orderId),
            mapOf(
                "status" to status.name,
                "updatedAt" to FieldValue.serverTimestamp()
            )
        )
        if (tableId.isNotBlank()) {
            val tblSnap = tablesCol(uid).document(tableId).get().await()
            if (tblSnap.exists() && tblSnap.getString("activeOrderId") == orderId) {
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
        check(uid == userId) { "Signed-in user mismatch" }
        require(order.id.isNotBlank()) { "Order ID is missing." }
        val orderStatus = OrderStatus.fromRaw(order.status)
        check(orderStatus != OrderStatus.SETTLED && orderStatus != OrderStatus.CANCELLED) {
            "This order is already settled or cancelled."
        }

        val parsed = order.parsedItems().take(100)
        val itemCount = parsed.sumOf { it.quantity }.toLong().coerceIn(0L, 1000L)
        val summary = parsed.map {
            BillLineSummary(
                name = it.name + if (it.portion == "Half") " (H)" else "",
                qty = it.quantity,
                price = it.unitPrice,
                amount = it.lineTotal
            ).toMap()
        }
        val safeCash = safeFinite(cashPaid, 0.0, 10000000.0)
        val safeUpi = safeFinite(upiPaid, 0.0, 10000000.0)
        val safeCard = safeFinite(cardPaid, 0.0, 10000000.0)
        val billRef = billsCol(uid).document()
        val batch = db.batch()

        val billPayload = mutableMapOf<String, Any>(
            "billNumber" to billNumber.take(60),
            "orderId" to order.id,
            "orderNumber" to order.orderNumber.coerceIn(1L, 9999999L),
            "orderType" to order.orderType,
            "tableCode" to order.tableCode.take(20),
            "customerName" to order.customerName.trim().take(100),
            "customerPhone" to order.customerPhone.trim().take(40),
            "itemCount" to itemCount,
            "itemsSummary" to summary,
            "subtotal" to safeFinite(order.subtotal, 0.0, 5000000.0),
            "discountAmount" to safeFinite(order.discountAmount, 0.0, 5000000.0),
            "packingCharge" to safeFinite(order.packingChargeApplied, 0.0, 50000.0),
            "serviceCharge" to safeFinite(order.serviceChargeApplied, 0.0, 50000.0),
            "cgstAmount" to safeFinite(order.cgstAmount, 0.0, 2000000.0),
            "sgstAmount" to safeFinite(order.sgstAmount, 0.0, 2000000.0),
            "roundOffAmount" to safeFinite(order.roundOffAmount, -10.0, 10.0),
            "grandTotal" to safeFinite(order.grandTotal, 0.0, 10000000.0),
            "paymentMode" to paymentMode.name,
            "cashPaid" to safeCash,
            "upiPaid" to safeUpi,
            "cardPaid" to safeCard,
            "status" to "PAID",
            "voidReason" to "",
            "createdAt" to FieldValue.serverTimestamp(),
            "updatedAt" to FieldValue.serverTimestamp()
        )
        if (order.gstRateApplied >= 0.0) {
            billPayload["gstRateApplied"] = safeFinite(order.gstRateApplied, 0.0, 40.0)
        }
        batch.set(billRef, billPayload)

        batch.update(
            ordersCol(uid).document(order.id),
            mapOf(
                "status" to OrderStatus.SETTLED.name,
                "billNumber" to billNumber.take(60),
                "updatedAt" to FieldValue.serverTimestamp()
            )
        )

        if (order.tableId.isNotBlank()) {
            val tblSnap = tablesCol(uid).document(order.tableId).get().await()
            if (tblSnap.exists() && tblSnap.getString("activeOrderId") == order.id) {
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
            itemCount = itemCount,
            itemsSummary = summary,
            subtotal = order.subtotal,
            discountAmount = order.discountAmount,
            gstRateApplied = order.gstRateApplied,
            packingCharge = order.packingChargeApplied,
            serviceCharge = order.serviceChargeApplied,
            cgstAmount = order.cgstAmount,
            sgstAmount = order.sgstAmount,
            roundOffAmount = order.roundOffAmount,
            grandTotal = order.grandTotal,
            paymentMode = paymentMode.name,
            cashPaid = safeCash,
            upiPaid = safeUpi,
            cardPaid = safeCard,
            status = "PAID"
        )
    }

    suspend fun voidBill(userId: String, billId: String, reason: String): Result<Unit> =
        runMutation(OperationType.UPDATE, "restaurants/$userId/bills/$billId") {
            val uid = requireUserId()
            check(uid == userId) { "Signed-in user mismatch" }
            require(billId.isNotBlank()) { "Bill ID is required." }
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
