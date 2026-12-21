package app.mise.data

import app.mise.domain.PantryMatcher
import app.mise.domain.Shopping
import app.mise.importer.IngredientParser
import app.mise.ui.Format
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import java.time.LocalDate

/** Shopping list, meal plan and pantry. */
class KitchenRepository(
    private val kitchen: KitchenDao,
    private val recipes: RecipeDao,
) {
    // Shopping list

    fun observeShopping(): Flow<List<ShoppingItemEntity>> = kitchen.observeShopping()

    /** Adds a typed line such as "2 lemons"; merges with a matching item already on the list. */
    suspend fun addTyped(text: String) {
        if (text.isBlank()) return
        val p = IngredientParser.parse(text)
        add(p.quantity, p.unit, p.name, from = null)
    }

    /** Adds every ingredient of a recipe, scaled; returns how many lines were added or merged. */
    suspend fun addRecipe(recipeId: Long, scale: Double = 1.0): Int {
        val details = recipes.getRecipe(recipeId) ?: return 0
        return details.orderedIngredients.count {
            add(it.quantity?.times(scale), it.unit, it.name, details.recipe.title)
        }
    }

    /** Adds items by name only (e.g. the ingredients a recipe is missing from the pantry). */
    suspend fun addNames(names: List<String>, from: String?): Int = names.count { add(null, null, it, from) }

    private suspend fun add(quantity: Double?, unit: String?, name: String, from: String?): Boolean {
        val key = Shopping.key(name)
        if (!Shopping.shouldList(key)) return false
        for (item in kitchen.findUnchecked(key)) {
            val combined = Shopping.combine(item.quantity, item.unit, quantity, unit) ?: continue
            kitchen.updateShopping(
                item.copy(
                    quantity = combined.first,
                    unit = combined.second,
                    fromRecipes = joinSources(item.fromRecipes, from),
                ),
            )
            return true
        }
        kitchen.insertShopping(
            ShoppingItemEntity(
                name = Shopping.displayName(name),
                key = key,
                quantity = quantity,
                unit = unit,
                aisle = Shopping.aisle(key),
                fromRecipes = from.orEmpty(),
            ),
        )
        return true
    }

    private fun joinSources(existing: String, from: String?): String {
        if (from.isNullOrBlank()) return existing
        val parts = existing.split(" · ").filter { it.isNotBlank() }
        return if (from in parts) existing else (parts + from).joinToString(" · ")
    }

    suspend fun setChecked(id: Long, checked: Boolean) = kitchen.setChecked(id, checked)

    suspend fun deleteItem(id: Long) = kitchen.deleteShopping(id)

    /** Removes the checked items and returns them, so they can be put back. */
    suspend fun clearChecked(): List<ShoppingItemEntity> = kitchen.takeChecked()

    /** Empties the list and returns what was on it, so it can be put back. */
    suspend fun clearList(): List<ShoppingItemEntity> = kitchen.takeAllShopping()

    /** Undo for [deleteItem], [clearChecked] and [clearList]. */
    suspend fun restoreItems(items: List<ShoppingItemEntity>) = kitchen.restoreShopping(items)

    /** Plain-text list grouped by aisle, for sharing by message or email. */
    suspend fun shoppingText(): String {
        val items = kitchen.getShopping().filter { !it.checked }
        if (items.isEmpty()) return "Shopping list is empty."
        return Shopping.AISLES.mapNotNull { aisle ->
            val inAisle = items.filter { it.aisle == aisle }
            if (inAisle.isEmpty()) {
                null
            } else {
                aisle + "\n" + inAisle.joinToString("\n") { item ->
                    val amount = Format.amount(item.quantity, null, item.unit)
                    "• ${item.name}" + (amount?.let { " — $it" } ?: "")
                }
            }
        }.joinToString("\n\n")
    }

    // Meal plan

    fun observeWeek(start: LocalDate): Flow<List<PlanEntryWithRecipe>> =
        kitchen.observePlan(start.toEpochDay(), start.plusDays(6).toEpochDay())

    fun observeDay(day: LocalDate): Flow<List<PlanEntryWithRecipe>> =
        kitchen.observePlan(day.toEpochDay(), day.toEpochDay())

    suspend fun plan(day: LocalDate, slot: String, recipeId: Long?, note: String? = null) {
        kitchen.insertPlan(MealPlanEntity(epochDay = day.toEpochDay(), slot = slot, recipeId = recipeId, note = note))
    }

    suspend fun removePlan(id: Long) = kitchen.deletePlan(id)

    /** Adds the ingredients of every planned recipe in the week; returns the number of recipes. */
    suspend fun addWeekToList(start: LocalDate): Int {
        val ids = kitchen.getPlan(start.toEpochDay(), start.plusDays(6).toEpochDay()).mapNotNull { it.entry.recipeId }
        ids.forEach { addRecipe(it) }
        return ids.size
    }

    // Pantry

    fun observePantry(): Flow<List<PantryItemEntity>> = kitchen.observePantry()

    /** Accepts "eggs, spinach, rice" as three items. */
    suspend fun addPantry(text: String) {
        text.split(',', '\n').map { it.trim() }.filter { it.isNotEmpty() }.forEach {
            kitchen.insertPantry(PantryItemEntity(name = Shopping.displayName(it)))
        }
    }

    suspend fun setUseSoon(id: Long, useSoon: Boolean) = kitchen.setUseSoon(id, useSoon)

    suspend fun removePantry(id: Long) = kitchen.deletePantry(id)

    fun observeMatches(): Flow<List<PantryMatcher.Match>> =
        combine(recipes.observeAllWithDetails(), kitchen.observePantry()) { all, pantry ->
            if (pantry.isEmpty()) emptyList() else PantryMatcher.match(all, pantry)
        }
}
