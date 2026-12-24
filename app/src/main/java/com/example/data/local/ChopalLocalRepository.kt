package com.example.data.local

import androidx.room.withTransaction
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
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.util.Locale
import java.util.UUID

data class SnapshotMeta(
    val fromCache: Boolean,
    val hasPendingWrites: Boolean
)

data class ObservedData<T>(
    val value: T,
    val meta: SnapshotMeta
)

class ChopalLocalRepository(
    private val db: ChopalDatabase
) {
    private val dao: ChopalDao = db.chopalDao()
    private val localMeta = SnapshotMeta(fromCache = true, hasPendingWrites = false)

    // --- Reactive Streams ---

    fun observeLicense(): Flow<LicenseEntity?> = dao.observeLicense()

    fun observeConfig(): Flow<ObservedData<RestaurantConfig?>> =
        dao.observeConfig().map { ObservedData(it?.toModel(), localMeta) }

    fun observeCategories(): Flow<ObservedData<List<MenuCategory>>> =
        dao.observeCategories().map { list ->
            ObservedData(list.map { it.toModel() }.sortedBy { it.sortOrder }, localMeta)
        }

    fun observeMenuItems(): Flow<ObservedData<List<MenuItem>>> =
        dao.observeMenuItems().map { list ->
            ObservedData(list.map { it.toModel() }.sortedBy { it.sortOrder }, localMeta)
        }

    fun observeTables(): Flow<ObservedData<List<DiningTable>>> =
        dao.observeTables().map { list ->
            val sorted = list.map { it.toModel() }.sortedWith(Comparator { a, b ->
                val zoneCmp = a.zone.compareTo(b.zone, ignoreCase = true)
                if (zoneCmp != 0) zoneCmp else naturalCodeComparator(a.code, b.code)
            })
            ObservedData(sorted, localMeta)
        }

    fun observeOrders(): Flow<ObservedData<List<RestaurantOrder>>> =
        dao.observeOrders().map { list ->
            ObservedData(list.map { it.toModel() }.sortedByDescending { it.orderNumber }, localMeta)
        }

    fun observeBills(): Flow<ObservedData<List<SettledBill>>> =
        dao.observeBills().map { list ->
            ObservedData(list.map { it.toModel() }, localMeta)
        }

    // --- License ---

    suspend fun activateLicense(deviceCode: String, utrReference: String): Result<Unit> = runLocal {
        dao.upsertLicense(
            LicenseEntity(
                id = "license",
                activated = true,
                deviceCode = deviceCode.trim(),
                utrReference = utrReference.trim().take(60),
                activatedAtMillis = System.currentTimeMillis()
            )
        )
    }

    suspend fun deactivateLicense(deviceCode: String): Result<Unit> = runLocal {
        dao.upsertLicense(
            LicenseEntity(
                id = "license",
                activated = false,
                deviceCode = deviceCode.trim(),
                utrReference = "",
                activatedAtMillis = 0L
            )
        )
    }

    // --- Local Accounts & Session ---

    fun observeActiveAccount(): Flow<LocalAccountEntity?> = dao.observeActiveAccount()

    fun observeAccountCount(): Flow<Int> = dao.observeAccountCount()

    suspend fun signUpLocalAccount(
        displayName: String,
        emailRaw: String,
        password: String
    ): Result<LocalAccountEntity> = runLocal {
        val email = LocalAuthManager.normalizeEmail(emailRaw)
        val cleanName = displayName.trim().take(60)
            .ifBlank { email.substringBefore("@").replaceFirstChar { it.uppercase() } }
        require(LocalAuthManager.isValidEmail(email)) { "Enter a valid email address." }
        require(password.length >= 4) { "Password must be at least 4 characters." }

        db.withTransaction {
            val existing = dao.getAccountByEmail(email)
            require(existing == null) { "An account with this email already exists. Switch to Sign In." }
            val salt = LocalAuthManager.generateSaltHex()
            val hash = LocalAuthManager.hashPassword(password, salt)
            val entity = LocalAccountEntity(
                email = email,
                displayName = cleanName,
                passwordHash = hash,
                passwordSalt = salt,
                provider = "LOCAL",
                isActiveSession = true,
                createdAtMillis = System.currentTimeMillis()
            )
            dao.clearActiveSessions()
            dao.upsertAccount(entity)
            entity
        }
    }

    suspend fun signInLocalAccount(
        emailRaw: String,
        password: String
    ): Result<LocalAccountEntity> = runLocal {
        val email = LocalAuthManager.normalizeEmail(emailRaw)
        require(LocalAuthManager.isValidEmail(email)) { "Enter a valid email address." }
        require(password.isNotEmpty()) { "Enter your password." }

        val account = dao.getAccountByEmail(email)
            ?: error("No account found for $email. Switch to Sign Up to create one.")
        if (account.provider == "GOOGLE" && account.passwordHash.isBlank()) {
            error("This email was set up with Google Sign-In. Tap Continue with Google above.")
        }
        check(LocalAuthManager.verifyPassword(password, account.passwordSalt, account.passwordHash)) {
            "Incorrect password. Please try again."
        }
        db.withTransaction {
            dao.clearActiveSessions()
            dao.setActiveSession(email)
        }
        account.copy(isActiveSession = true)
    }

    suspend fun signInWithGoogleProfile(profile: GoogleProfile): Result<LocalAccountEntity> = runLocal {
        val email = LocalAuthManager.normalizeEmail(profile.email)
        require(email.isNotBlank()) { "Google account email missing." }
        db.withTransaction {
            val existing = dao.getAccountByEmail(email)
            val entity = if (existing != null) {
                existing.copy(
                    displayName = profile.displayName.ifBlank { existing.displayName },
                    isActiveSession = true
                )
            } else {
                LocalAccountEntity(
                    email = email,
                    displayName = profile.displayName.ifBlank { email.substringBefore("@") },
                    passwordHash = "",
                    passwordSalt = "",
                    provider = "GOOGLE",
                    isActiveSession = true,
                    createdAtMillis = System.currentTimeMillis()
                )
            }
            dao.clearActiveSessions()
            dao.upsertAccount(entity)
            entity
        }
    }

    suspend fun signOutAccount(): Result<Unit> = runLocal {
        dao.clearActiveSessions()
    }

    // --- Initial Seeding & Reset ---

    suspend fun ensureSeeded(): Result<Unit> = runLocal {
        db.withTransaction {
            val now = System.currentTimeMillis()
            if (dao.getConfig() == null) {
                dao.upsertConfig(ConfigEntity(createdAtMillis = now, updatedAtMillis = now))
            }
            if (dao.getAllCategories().isEmpty()) {
                dao.upsertCategories(
                    ChopalSeedData.categories.map { cat ->
                        CategoryEntity(
                            id = cat.id,
                            name = cat.name,
                            sortOrder = cat.sortOrder,
                            prepStation = cat.prepStation.name,
                            createdAtMillis = now,
                            updatedAtMillis = now
                        )
                    }
                )
                dao.upsertMenuItems(
                    ChopalSeedData.menuItems.map { item ->
                        MenuItemEntity(
                            id = item.id,
                            name = item.name,
                            categoryId = item.categoryId,
                            description = item.description,
                            price = item.price,
                            halfPrice = item.halfPrice,
                            veg = item.veg,
                            available = true,
                            prepStation = item.prepStation.name,
                            modifiersJson = encodeStringList(item.modifiers),
                            sortOrder = item.sortOrder,
                            createdAtMillis = now,
                            updatedAtMillis = now
                        )
                    }
                )
            }
            if (dao.getAllTables().isEmpty()) {
                dao.upsertTables(
                    ChopalSeedData.tables.map { t ->
                        TableEntity(
                            id = t.id,
                            code = t.code,
                            name = t.name,
                            zone = t.zone,
                            capacity = t.capacity,
                            status = TableStatus.AVAILABLE.name,
                            guests = 0L,
                            activeOrderId = "",
                            occupiedSinceMillis = 0L,
                            createdAtMillis = now,
                            updatedAtMillis = now
                        )
                    }
                )
            }
        }
    }

    suspend fun reseedDefaultMenu(): Result<Unit> = runLocal {
        db.withTransaction {
            val now = System.currentTimeMillis()
            val existingCats = dao.getAllCategories().associateBy { it.id }
            val existingItems = dao.getAllMenuItems().associateBy { it.id }
            dao.upsertCategories(
                ChopalSeedData.categories.map { cat ->
                    CategoryEntity(
                        id = cat.id,
                        name = cat.name,
                        sortOrder = cat.sortOrder,
                        prepStation = cat.prepStation.name,
                        createdAtMillis = existingCats[cat.id]?.createdAtMillis ?: now,
                        updatedAtMillis = now
                    )
                }
            )
            dao.upsertMenuItems(
                ChopalSeedData.menuItems.map { item ->
                    MenuItemEntity(
                        id = item.id,
                        name = item.name,
                        categoryId = item.categoryId,
                        description = item.description,
                        price = item.price,
                        halfPrice = item.halfPrice,
                        veg = item.veg,
                        available = true,
                        prepStation = item.prepStation.name,
                        modifiersJson = encodeStringList(item.modifiers),
                        sortOrder = item.sortOrder,
                        createdAtMillis = existingItems[item.id]?.createdAtMillis ?: now,
                        updatedAtMillis = now
                    )
                }
            )
        }
    }

    // --- Restaurant Config Updates ---

    suspend fun updateConfigFields(updates: Map<String, Any>): Result<Unit> = runLocal {
        db.withTransaction {
            val current = dao.getConfig() ?: ConfigEntity()
            var next = current
            updates.forEach { (key, value) ->
                next = when (key) {
                    "restaurantName" -> next.copy(
                        restaurantName = (value as? String)?.trim()?.take(80)?.ifEmpty { "Chopal" } ?: "Chopal"
                    )
                    "tagline" -> next.copy(tagline = (value as? String)?.trim()?.take(120) ?: next.tagline)
                    "address" -> next.copy(address = (value as? String)?.trim()?.take(240) ?: next.address)
                    "phone" -> next.copy(phone = (value as? String)?.trim()?.take(40) ?: next.phone)
                    "gstin" -> next.copy(gstin = (value as? String)?.trim()?.take(32) ?: next.gstin)
                    "fssai" -> next.copy(fssai = (value as? String)?.trim()?.take(32) ?: next.fssai)
                    "websiteUrl" -> next.copy(websiteUrl = (value as? String)?.trim()?.take(240) ?: next.websiteUrl)
                    "invoiceFooter" -> next.copy(invoiceFooter = (value as? String)?.trim()?.take(200) ?: next.invoiceFooter)
                    "currencySymbol" -> next.copy(
                        currencySymbol = (value as? String)?.trim()?.take(8)?.ifEmpty { "₹" } ?: "₹"
                    )
                    "gstRatePercent" -> next.copy(
                        gstRatePercent = safeFinite((value as? Number)?.toDouble() ?: 0.0, 0.0, 40.0)
                    )
                    "gstInclusive" -> next.copy(gstInclusive = (value as? Boolean) ?: next.gstInclusive)
                    "serviceChargePercent" -> next.copy(
                        serviceChargePercent = safeFinite((value as? Number)?.toDouble() ?: 0.0, 0.0, 30.0)
                    )
                    "packingCharge" -> next.copy(
                        packingCharge = safeFinite((value as? Number)?.toDouble() ?: 0.0, 0.0, 5000.0)
                    )
                    "roundOffEnabled" -> next.copy(roundOffEnabled = (value as? Boolean) ?: next.roundOffEnabled)
                    "discountPresets" -> {
                        val csv = (value as? List<*>)
                            ?.mapNotNull { (it as? Number)?.toLong() }
                            ?.filter { it in 1..100 }
                            ?.take(10)
                            ?.joinToString(",")
                            ?: next.discountPresetsCsv
                        next.copy(discountPresetsCsv = csv)
                    }
                    "acceptCash" -> next.copy(acceptCash = (value as? Boolean) ?: next.acceptCash)
                    "acceptUpi" -> next.copy(acceptUpi = (value as? Boolean) ?: next.acceptUpi)
                    "acceptCard" -> next.copy(acceptCard = (value as? Boolean) ?: next.acceptCard)
                    "kotPrinterName" -> next.copy(kotPrinterName = (value as? String)?.take(100) ?: next.kotPrinterName)
                    "kotPrinterAddress" -> next.copy(kotPrinterAddress = (value as? String)?.take(64) ?: next.kotPrinterAddress)
                    "billPrinterName" -> next.copy(billPrinterName = (value as? String)?.take(100) ?: next.billPrinterName)
                    "billPrinterAddress" -> next.copy(billPrinterAddress = (value as? String)?.take(64) ?: next.billPrinterAddress)
                    "separatePrinters" -> next.copy(separatePrinters = (value as? Boolean) ?: next.separatePrinters)
                    "paperWidthMm" -> next.copy(
                        paperWidthMm = if ((value as? Number)?.toLong() == 80L) 80L else 58L
                    )
                    "printCopies" -> next.copy(
                        printCopies = ((value as? Number)?.toLong() ?: 1L).coerceIn(1L, 5L)
                    )
                    "autoCut" -> next.copy(autoCut = (value as? Boolean) ?: next.autoCut)
                    "openCashDrawer" -> next.copy(openCashDrawer = (value as? Boolean) ?: next.openCashDrawer)
                    "showGstBreakdown" -> next.copy(showGstBreakdown = (value as? Boolean) ?: next.showGstBreakdown)
                    "showFssai" -> next.copy(showFssai = (value as? Boolean) ?: next.showFssai)
                    "showWebsiteUrl" -> next.copy(showWebsiteUrl = (value as? Boolean) ?: next.showWebsiteUrl)
                    "showKotNotes" -> next.copy(showKotNotes = (value as? Boolean) ?: next.showKotNotes)
                    "accentKey" -> next.copy(accentKey = (value as? String)?.take(24) ?: next.accentKey)
                    "gridDensity" -> next.copy(gridDensity = (value as? String)?.take(24) ?: next.gridDensity)
                    "hapticEnabled" -> next.copy(hapticEnabled = (value as? Boolean) ?: next.hapticEnabled)
                    "soundEnabled" -> next.copy(soundEnabled = (value as? Boolean) ?: next.soundEnabled)
                    else -> next
                }
            }
            dao.upsertConfig(next.copy(updatedAtMillis = System.currentTimeMillis()))
        }
    }

    // --- Categories CRUD ---

    suspend fun saveCategory(
        existingId: String?,
        name: String,
        prepStation: String,
        sortOrder: Long
    ): Result<Unit> = runLocal {
        val trimmed = name.trim().take(60)
        require(trimmed.isNotEmpty()) { "Category name cannot be empty" }
        val now = System.currentTimeMillis()
        val id = existingId?.takeIf { it.isNotBlank() } ?: UUID.randomUUID().toString()
        val existing = dao.getCategory(id)
        dao.upsertCategory(
            CategoryEntity(
                id = id,
                name = trimmed,
                sortOrder = sortOrder.coerceIn(0L, 1000L),
                prepStation = prepStation,
                createdAtMillis = existing?.createdAtMillis ?: now,
                updatedAtMillis = now
            )
        )
    }

    suspend fun deleteCategory(categoryId: String): Result<Unit> = runLocal {
        val count = dao.countMenuItemsInCategory(categoryId)
        check(count == 0) { "Move or delete dishes in this category first." }
        dao.deleteCategory(categoryId)
    }

    // --- Menu Items CRUD ---

    suspend fun saveMenuItem(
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
    ): Result<Unit> = runLocal {
        val trimmedName = name.trim().take(100)
        require(trimmedName.isNotEmpty()) { "Dish name is required" }
        require(categoryId.isNotBlank()) { "Category is required" }
        val safePrice = safeFinite(price, 0.0, 100000.0)
        val safeHalf = safeFinite(halfPrice, 0.0, 100000.0)
        require(safeHalf == 0.0 || safeHalf <= safePrice) { "Half portion price cannot exceed Full price." }
        val cleanMods = modifiers.map { it.trim().take(40) }.filter { it.isNotEmpty() }.take(20)
        val now = System.currentTimeMillis()
        val id = existingId?.takeIf { it.isNotBlank() } ?: UUID.randomUUID().toString()
        val existing = dao.getMenuItem(id)
        dao.upsertMenuItem(
            MenuItemEntity(
                id = id,
                name = trimmedName,
                categoryId = categoryId,
                description = description.trim().take(280),
                price = safePrice,
                halfPrice = safeHalf,
                veg = veg,
                available = available,
                prepStation = prepStation,
                modifiersJson = encodeStringList(cleanMods),
                sortOrder = sortOrder.coerceIn(0L, 10000L),
                createdAtMillis = existing?.createdAtMillis ?: now,
                updatedAtMillis = now
            )
        )
    }

    suspend fun toggleItemAvailability(itemId: String, available: Boolean): Result<Unit> = runLocal {
        dao.updateMenuItemAvailability(itemId, available, System.currentTimeMillis())
    }

    suspend fun deleteMenuItem(itemId: String): Result<Unit> = runLocal {
        dao.deleteMenuItem(itemId)
    }

    // --- Dining Tables CRUD & Actions ---

    suspend fun saveTable(
        existingId: String?,
        code: String,
        name: String,
        zone: String,
        capacity: Long
    ): Result<Unit> = runLocal {
        val cleanCode = code.trim().uppercase(Locale.US).take(20)
        val cleanName = name.trim().take(60).ifEmpty { "Table $cleanCode" }
        val cleanZone = zone.trim().take(50).ifEmpty { "Main Hall" }
        require(cleanCode.isNotEmpty()) { "Table code is required" }

        val duplicates = dao.findTablesByCode(cleanCode).any { it.id != existingId }
        require(!duplicates) { "Table code $cleanCode already exists." }

        val now = System.currentTimeMillis()
        val id = existingId?.takeIf { it.isNotBlank() } ?: UUID.randomUUID().toString()
        val existing = dao.getTable(id)
        dao.upsertTable(
            TableEntity(
                id = id,
                code = cleanCode,
                name = cleanName,
                zone = cleanZone,
                capacity = capacity.coerceIn(1L, 50L),
                status = existing?.status ?: TableStatus.AVAILABLE.name,
                guests = existing?.guests ?: 0L,
                activeOrderId = existing?.activeOrderId ?: "",
                occupiedSinceMillis = existing?.occupiedSinceMillis ?: 0L,
                createdAtMillis = existing?.createdAtMillis ?: now,
                updatedAtMillis = now
            )
        )
    }

    suspend fun deleteTable(tableId: String): Result<Unit> = runLocal {
        val tbl = dao.getTable(tableId) ?: return@runLocal
        check(
            tbl.activeOrderId.isBlank() &&
                tbl.status != TableStatus.OCCUPIED.name &&
                tbl.status != TableStatus.BILLED.name
        ) { "Settle or transfer the active order on this table before deleting it." }
        dao.deleteTable(tableId)
    }

    suspend fun setTableReserved(tableId: String, reserved: Boolean): Result<Unit> = runLocal {
        val tbl = dao.getTable(tableId) ?: return@runLocal
        check(tbl.activeOrderId.isBlank()) { "Cannot reserve a table with an active order." }
        dao.updateTable(
            tbl.copy(
                status = if (reserved) TableStatus.RESERVED.name else TableStatus.AVAILABLE.name,
                updatedAtMillis = System.currentTimeMillis()
            )
        )
    }

    suspend fun transferTableOrder(sourceTable: DiningTable, targetTable: DiningTable): Result<Unit> = runLocal {
        require(sourceTable.id != targetTable.id) { "Choose a different destination table." }
        require(sourceTable.activeOrderId.isNotBlank()) { "Source table has no active order" }
        db.withTransaction {
            val now = System.currentTimeMillis()
            val src = dao.getTable(sourceTable.id) ?: error("Source table not found")
            val tgt = dao.getTable(targetTable.id) ?: error("Target table not found")
            val order = dao.getOrder(src.activeOrderId) ?: error("Active order not found")
            dao.updateTable(
                tgt.copy(
                    status = src.status,
                    guests = src.guests.coerceAtLeast(1L),
                    activeOrderId = src.activeOrderId,
                    occupiedSinceMillis = src.occupiedSinceMillis.takeIf { it > 0L } ?: now,
                    updatedAtMillis = now
                )
            )
            dao.updateTable(
                src.copy(
                    status = TableStatus.AVAILABLE.name,
                    guests = 0L,
                    activeOrderId = "",
                    occupiedSinceMillis = 0L,
                    updatedAtMillis = now
                )
            )
            dao.upsertOrder(
                order.copy(
                    tableId = tgt.id,
                    tableCode = tgt.code,
                    updatedAtMillis = now
                )
            )
        }
    }

    suspend fun mergeTableOrders(
        sourceTable: DiningTable,
        targetTable: DiningTable,
        sourceOrder: RestaurantOrder,
        targetOrder: RestaurantOrder,
        config: RestaurantConfig
    ): Result<Unit> = runLocal {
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

        db.withTransaction {
            val now = System.currentTimeMillis()
            val tgtEntity = dao.getOrder(targetOrder.id) ?: return@withTransaction
            val srcEntity = dao.getOrder(sourceOrder.id) ?: return@withTransaction
            val tgtTbl = dao.getTable(targetTable.id) ?: return@withTransaction
            val srcTbl = dao.getTable(sourceTable.id) ?: return@withTransaction

            dao.upsertOrder(
                tgtEntity.copy(
                    status = nextTargetOrderStatus,
                    itemsJson = encodeOrderLines(combinedItems),
                    kotBatchesJson = encodeKotBatches(combinedKots),
                    gstRateApplied = safeGst,
                    packingChargeApplied = calc.packingCharge,
                    serviceChargeApplied = calc.serviceCharge,
                    subtotal = calc.subtotal,
                    discountAmount = calc.discountAmount,
                    taxableAmount = calc.taxableAmount,
                    cgstAmount = calc.cgstAmount,
                    sgstAmount = calc.sgstAmount,
                    roundOffAmount = calc.roundOffAmount,
                    grandTotal = calc.grandTotal,
                    notes = listOf(targetOrder.notes, "Merged ${sourceTable.code}")
                        .filter { it.isNotBlank() }.joinToString(" | ").take(300),
                    updatedAtMillis = now
                )
            )
            dao.upsertOrder(
                srcEntity.copy(
                    status = OrderStatus.CANCELLED.name,
                    tableId = "",
                    tableCode = "",
                    notes = "Merged into ${targetTable.code} (#${targetOrder.orderNumber})".take(300),
                    updatedAtMillis = now
                )
            )
            dao.updateTable(
                tgtTbl.copy(
                    status = nextTargetTableStatus,
                    guests = (targetTable.guests + sourceTable.guests).coerceIn(1L, 60L),
                    updatedAtMillis = now
                )
            )
            dao.updateTable(
                srcTbl.copy(
                    status = TableStatus.AVAILABLE.name,
                    guests = 0L,
                    activeOrderId = "",
                    occupiedSinceMillis = 0L,
                    updatedAtMillis = now
                )
            )
        }
    }

    // --- Orders & Delta KOT ---

    suspend fun saveOrUpdateOrder(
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
    ): Result<String> = runLocal {
        val safeGst = safeFinite(config.gstRatePercent, 0.0, 40.0)
        val clampedDiscountVal = when (discountType) {
            DiscountType.NONE -> 0.0
            DiscountType.PERCENT -> safeFinite(discountValue, 0.0, 100.0)
            DiscountType.FLAT -> safeFinite(discountValue, 0.0, 1000000.0)
        }
        val cappedItems = items.take(100)
        val cappedKots = kotBatches.take(50)
        val calc = OrderCalculator.calculate(cappedItems, orderType, discountType, clampedDiscountVal, config)
        val id = existingOrderId?.takeIf { it.isNotBlank() } ?: UUID.randomUUID().toString()

        db.withTransaction {
            val now = System.currentTimeMillis()
            val existing = dao.getOrder(id)
            val newTableId = if (orderType == OrderType.DINE_IN) tableId else ""

            dao.upsertOrder(
                OrderEntity(
                    id = id,
                    orderNumber = existing?.orderNumber ?: orderNumber.coerceIn(1L, 9999999L),
                    orderType = orderType.name,
                    status = status.name,
                    tableId = newTableId.take(128),
                    tableCode = if (orderType == OrderType.DINE_IN) tableCode.take(20) else "",
                    customerName = customerName.trim().take(100),
                    customerPhone = customerPhone.trim().take(40),
                    externalRef = externalRef.trim().take(80),
                    itemsJson = encodeOrderLines(cappedItems),
                    kotBatchesJson = encodeKotBatches(cappedKots),
                    discountType = discountType.name,
                    discountValue = clampedDiscountVal,
                    gstRateApplied = safeGst,
                    packingChargeApplied = calc.packingCharge,
                    serviceChargeApplied = calc.serviceCharge,
                    subtotal = calc.subtotal,
                    discountAmount = calc.discountAmount,
                    taxableAmount = calc.taxableAmount,
                    cgstAmount = calc.cgstAmount,
                    sgstAmount = calc.sgstAmount,
                    roundOffAmount = calc.roundOffAmount,
                    grandTotal = calc.grandTotal,
                    notes = notes.trim().take(300),
                    billNumber = existing?.billNumber ?: "",
                    createdAtMillis = existing?.createdAtMillis ?: now,
                    updatedAtMillis = now
                )
            )

            if (previousTableId.isNotBlank() && previousTableId != newTableId) {
                dao.getTable(previousTableId)?.let { prev ->
                    dao.updateTable(
                        prev.copy(
                            status = TableStatus.AVAILABLE.name,
                            guests = 0L,
                            activeOrderId = "",
                            occupiedSinceMillis = 0L,
                            updatedAtMillis = now
                        )
                    )
                }
            }

            if (newTableId.isNotBlank()) {
                dao.getTable(newTableId)?.let { tbl ->
                    val tableStatus = when (status) {
                        OrderStatus.BILLED -> TableStatus.BILLED.name
                        OrderStatus.SETTLED, OrderStatus.CANCELLED -> TableStatus.AVAILABLE.name
                        else -> TableStatus.OCCUPIED.name
                    }
                    dao.updateTable(
                        tbl.copy(
                            status = tableStatus,
                            guests = if (tableStatus == TableStatus.AVAILABLE.name) 0L else guests.coerceIn(1L, 60L),
                            activeOrderId = if (tableStatus == TableStatus.AVAILABLE.name) "" else id,
                            occupiedSinceMillis = when {
                                tableStatus == TableStatus.AVAILABLE.name -> 0L
                                existing == null || previousTableId != newTableId -> now
                                else -> tbl.occupiedSinceMillis
                            },
                            updatedAtMillis = now
                        )
                    )
                }
            }

            if (incrementOrderSeq || incrementKotSeq) {
                val cfg = dao.getConfig() ?: ConfigEntity()
                dao.upsertConfig(
                    cfg.copy(
                        nextOrderSeq = if (incrementOrderSeq) cfg.nextOrderSeq + 1L else cfg.nextOrderSeq,
                        nextKotSeq = if (incrementKotSeq) cfg.nextKotSeq + 1L else cfg.nextKotSeq,
                        updatedAtMillis = now
                    )
                )
            }
        }
        id
    }

    suspend fun updateOrderStatus(orderId: String, status: OrderStatus, tableId: String = ""): Result<Unit> = runLocal {
        db.withTransaction {
            val now = System.currentTimeMillis()
            val order = dao.getOrder(orderId) ?: error("Order not found")
            val currentStatus = OrderStatus.fromRaw(order.status)
            check(currentStatus != OrderStatus.SETTLED && currentStatus != OrderStatus.CANCELLED) {
                "Closed orders cannot be updated."
            }
            dao.upsertOrder(order.copy(status = status.name, updatedAtMillis = now))
            if (tableId.isNotBlank()) {
                dao.getTable(tableId)?.takeIf { it.activeOrderId == orderId }?.let { tbl ->
                    val tblStatus = when (status) {
                        OrderStatus.BILLED -> TableStatus.BILLED.name
                        OrderStatus.CANCELLED, OrderStatus.SETTLED -> TableStatus.AVAILABLE.name
                        else -> TableStatus.OCCUPIED.name
                    }
                    dao.updateTable(
                        tbl.copy(
                            status = tblStatus,
                            guests = if (tblStatus == TableStatus.AVAILABLE.name) 0L else tbl.guests,
                            activeOrderId = if (tblStatus == TableStatus.AVAILABLE.name) "" else tbl.activeOrderId,
                            occupiedSinceMillis = if (tblStatus == TableStatus.AVAILABLE.name) 0L else tbl.occupiedSinceMillis,
                            updatedAtMillis = now
                        )
                    )
                }
            }
        }
    }

    // --- Bill Settlement & Void ---

    suspend fun settleOrder(
        order: RestaurantOrder,
        billNumber: String,
        paymentMode: PaymentMode,
        cashPaid: Double,
        upiPaid: Double,
        cardPaid: Double
    ): Result<SettledBill> = runLocal {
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
            )
        }
        val billId = UUID.randomUUID().toString()
        val safeCash = safeFinite(cashPaid, 0.0, 10000000.0)
        val safeUpi = safeFinite(upiPaid, 0.0, 10000000.0)
        val safeCard = safeFinite(cardPaid, 0.0, 10000000.0)
        val now = System.currentTimeMillis()

        val billEntity = BillEntity(
            id = billId,
            billNumber = billNumber.take(60),
            orderId = order.id,
            orderNumber = order.orderNumber.coerceIn(1L, 9999999L),
            orderType = order.orderType,
            tableCode = order.tableCode.take(20),
            customerName = order.customerName.trim().take(100),
            customerPhone = order.customerPhone.trim().take(40),
            itemCount = itemCount,
            itemsSummaryJson = encodeBillSummary(summary),
            subtotal = safeFinite(order.subtotal, 0.0, 5000000.0),
            discountAmount = safeFinite(order.discountAmount, 0.0, 5000000.0),
            gstRateApplied = if (order.gstRateApplied >= 0.0) safeFinite(order.gstRateApplied, 0.0, 40.0) else -1.0,
            packingCharge = safeFinite(order.packingChargeApplied, 0.0, 50000.0),
            serviceCharge = safeFinite(order.serviceChargeApplied, 0.0, 50000.0),
            cgstAmount = safeFinite(order.cgstAmount, 0.0, 2000000.0),
            sgstAmount = safeFinite(order.sgstAmount, 0.0, 2000000.0),
            roundOffAmount = safeFinite(order.roundOffAmount, -10.0, 10.0),
            grandTotal = safeFinite(order.grandTotal, 0.0, 10000000.0),
            paymentMode = paymentMode.name,
            cashPaid = safeCash,
            upiPaid = safeUpi,
            cardPaid = safeCard,
            status = "PAID",
            voidReason = "",
            createdAtMillis = now,
            updatedAtMillis = now
        )

        db.withTransaction {
            dao.upsertBill(billEntity)
            dao.getOrder(order.id)?.let { existing ->
                dao.upsertOrder(
                    existing.copy(
                        status = OrderStatus.SETTLED.name,
                        billNumber = billNumber.take(60),
                        updatedAtMillis = now
                    )
                )
            }
            if (order.tableId.isNotBlank()) {
                dao.getTable(order.tableId)?.takeIf { it.activeOrderId == order.id }?.let { tbl ->
                    dao.updateTable(
                        tbl.copy(
                            status = TableStatus.AVAILABLE.name,
                            guests = 0L,
                            activeOrderId = "",
                            occupiedSinceMillis = 0L,
                            updatedAtMillis = now
                        )
                    )
                }
            }
            val cfg = dao.getConfig() ?: ConfigEntity()
            dao.upsertConfig(cfg.copy(nextBillSeq = cfg.nextBillSeq + 1L, updatedAtMillis = now))
        }

        billEntity.toModel()
    }

    suspend fun voidBill(billId: String, reason: String): Result<Unit> = runLocal {
        require(billId.isNotBlank()) { "Bill ID is missing." }
        dao.voidBill(billId, reason.trim().take(200), System.currentTimeMillis())
    }

    private suspend fun <T> runLocal(block: suspend () -> T): Result<T> {
        return try {
            Result.success(block())
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }
}
