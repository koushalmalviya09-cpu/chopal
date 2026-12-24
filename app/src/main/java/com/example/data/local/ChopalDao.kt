package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface ChopalDao {

    // --- Config ---
    @Query("SELECT * FROM restaurant_config WHERE id = 'default' LIMIT 1")
    fun observeConfig(): Flow<ConfigEntity?>

    @Query("SELECT * FROM restaurant_config WHERE id = 'default' LIMIT 1")
    suspend fun getConfig(): ConfigEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertConfig(config: ConfigEntity)

    // --- License ---
    @Query("SELECT * FROM license_state WHERE id = 'license' LIMIT 1")
    fun observeLicense(): Flow<LicenseEntity?>

    @Query("SELECT * FROM license_state WHERE id = 'license' LIMIT 1")
    suspend fun getLicense(): LicenseEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertLicense(license: LicenseEntity)

    // --- Local Accounts & Session ---
    @Query("SELECT * FROM local_accounts WHERE isActiveSession = 1 LIMIT 1")
    fun observeActiveAccount(): Flow<LocalAccountEntity?>

    @Query("SELECT COUNT(*) FROM local_accounts")
    fun observeAccountCount(): Flow<Int>

    @Query("SELECT * FROM local_accounts WHERE email = :email LIMIT 1")
    suspend fun getAccountByEmail(email: String): LocalAccountEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAccount(account: LocalAccountEntity)

    @Query("UPDATE local_accounts SET isActiveSession = 0")
    suspend fun clearActiveSessions()

    @Query("UPDATE local_accounts SET isActiveSession = 1 WHERE email = :email")
    suspend fun setActiveSession(email: String)

    // --- Categories ---
    @Query("SELECT * FROM categories ORDER BY sortOrder ASC")
    fun observeCategories(): Flow<List<CategoryEntity>>

    @Query("SELECT * FROM categories")
    suspend fun getAllCategories(): List<CategoryEntity>

    @Query("SELECT * FROM categories WHERE id = :id LIMIT 1")
    suspend fun getCategory(id: String): CategoryEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertCategories(categories: List<CategoryEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertCategory(category: CategoryEntity)

    @Query("DELETE FROM categories WHERE id = :id")
    suspend fun deleteCategory(id: String)

    // --- Menu Items ---
    @Query("SELECT * FROM menu_items ORDER BY sortOrder ASC")
    fun observeMenuItems(): Flow<List<MenuItemEntity>>

    @Query("SELECT * FROM menu_items")
    suspend fun getAllMenuItems(): List<MenuItemEntity>

    @Query("SELECT * FROM menu_items WHERE id = :id LIMIT 1")
    suspend fun getMenuItem(id: String): MenuItemEntity?

    @Query("SELECT COUNT(*) FROM menu_items WHERE categoryId = :categoryId")
    suspend fun countMenuItemsInCategory(categoryId: String): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertMenuItems(items: List<MenuItemEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertMenuItem(item: MenuItemEntity)

    @Query("UPDATE menu_items SET available = :available, updatedAtMillis = :updatedAt WHERE id = :id")
    suspend fun updateMenuItemAvailability(id: String, available: Boolean, updatedAt: Long)

    @Query("DELETE FROM menu_items WHERE id = :id")
    suspend fun deleteMenuItem(id: String)

    // --- Tables ---
    @Query("SELECT * FROM tables")
    fun observeTables(): Flow<List<TableEntity>>

    @Query("SELECT * FROM tables")
    suspend fun getAllTables(): List<TableEntity>

    @Query("SELECT * FROM tables WHERE id = :id LIMIT 1")
    suspend fun getTable(id: String): TableEntity?

    @Query("SELECT * FROM tables WHERE UPPER(code) = UPPER(:code)")
    suspend fun findTablesByCode(code: String): List<TableEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertTables(tables: List<TableEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertTable(table: TableEntity)

    @Update
    suspend fun updateTable(table: TableEntity)

    @Query("DELETE FROM tables WHERE id = :id")
    suspend fun deleteTable(id: String)

    // --- Orders ---
    @Query("SELECT * FROM orders ORDER BY orderNumber DESC")
    fun observeOrders(): Flow<List<OrderEntity>>

    @Query("SELECT * FROM orders WHERE id = :id LIMIT 1")
    suspend fun getOrder(id: String): OrderEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertOrder(order: OrderEntity)

    // --- Bills ---
    @Query("SELECT * FROM bills ORDER BY createdAtMillis DESC")
    fun observeBills(): Flow<List<BillEntity>>

    @Query("SELECT * FROM bills WHERE id = :id LIMIT 1")
    suspend fun getBill(id: String): BillEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertBill(bill: BillEntity)

    @Query("UPDATE bills SET status = 'VOID', voidReason = :reason, updatedAtMillis = :updatedAt WHERE id = :id")
    suspend fun voidBill(id: String, reason: String, updatedAt: Long)
}
