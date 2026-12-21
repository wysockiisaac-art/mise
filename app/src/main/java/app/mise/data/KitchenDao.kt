package app.mise.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

/** Shopping list, meal plan and pantry. */
@Dao
abstract class KitchenDao {

    // Shopping list

    @Query("SELECT * FROM shopping_items ORDER BY checked, createdAt")
    abstract fun observeShopping(): Flow<List<ShoppingItemEntity>>

    @Query("SELECT * FROM shopping_items")
    abstract suspend fun getShopping(): List<ShoppingItemEntity>

    @Query("SELECT * FROM shopping_items WHERE `key` = :key AND checked = 0")
    abstract suspend fun findUnchecked(key: String): List<ShoppingItemEntity>

    @Insert
    abstract suspend fun insertShopping(item: ShoppingItemEntity): Long

    @Update
    abstract suspend fun updateShopping(item: ShoppingItemEntity)

    @Query("UPDATE shopping_items SET checked = :checked WHERE id = :id")
    abstract suspend fun setChecked(id: Long, checked: Boolean)

    @Query("DELETE FROM shopping_items WHERE id = :id")
    abstract suspend fun deleteShopping(id: Long)

    @Query("DELETE FROM shopping_items WHERE checked = 1")
    abstract suspend fun clearChecked()

    @Query("DELETE FROM shopping_items")
    abstract suspend fun clearShopping()

    @Query("SELECT * FROM shopping_items WHERE checked = 1")
    abstract suspend fun getChecked(): List<ShoppingItemEntity>

    /** Puts removed items back as they were (same ids), for Undo. */
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    abstract suspend fun restoreShopping(items: List<ShoppingItemEntity>)

    /** Removes the checked items and returns them. */
    @Transaction
    open suspend fun takeChecked(): List<ShoppingItemEntity> = getChecked().also { clearChecked() }

    /** Empties the list and returns what was on it. */
    @Transaction
    open suspend fun takeAllShopping(): List<ShoppingItemEntity> = getShopping().also { clearShopping() }

    // Meal plan

    @Transaction
    @Query("SELECT * FROM meal_plan WHERE epochDay BETWEEN :fromDay AND :toDay ORDER BY epochDay, slot")
    abstract fun observePlan(fromDay: Long, toDay: Long): Flow<List<PlanEntryWithRecipe>>

    @Transaction
    @Query("SELECT * FROM meal_plan WHERE epochDay BETWEEN :fromDay AND :toDay ORDER BY epochDay, slot")
    abstract suspend fun getPlan(fromDay: Long, toDay: Long): List<PlanEntryWithRecipe>

    @Query("SELECT * FROM meal_plan")
    abstract suspend fun getAllPlan(): List<MealPlanEntity>

    @Insert
    abstract suspend fun insertPlan(entry: MealPlanEntity): Long

    @Query("DELETE FROM meal_plan WHERE id = :id")
    abstract suspend fun deletePlan(id: Long)

    // Pantry

    @Query("SELECT * FROM pantry_items ORDER BY useSoon DESC, name COLLATE NOCASE")
    abstract fun observePantry(): Flow<List<PantryItemEntity>>

    @Query("SELECT * FROM pantry_items")
    abstract suspend fun getPantry(): List<PantryItemEntity>

    @Insert
    abstract suspend fun insertPantry(item: PantryItemEntity): Long

    @Query("UPDATE pantry_items SET useSoon = :useSoon WHERE id = :id")
    abstract suspend fun setUseSoon(id: Long, useSoon: Boolean)

    @Query("DELETE FROM pantry_items WHERE id = :id")
    abstract suspend fun deletePantry(id: Long)
}
