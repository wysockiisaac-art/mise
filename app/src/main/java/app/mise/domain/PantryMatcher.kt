package app.mise.domain

import app.mise.data.PantryItemEntity
import app.mise.data.RecipeWithDetails

/** Works out which saved recipes can be made from what's in the pantry. */
object PantryMatcher {

    /** Assumed to be in every kitchen. */
    private val ALWAYS_HAVE = setOf(
        "salt", "pepper", "black pepper", "salt pepper", "water", "ice", "kosher salt", "sea salt",
        "oil", "olive oil", "vegetable oil", "cooking spray", "neutral oil", "canola oil",
    )

    /**
     * When a recipe's ingredient has one of these extra words, it's a different product from the
     * pantry item: pantry "rice" doesn't cover "rice vinegar", "garlic" doesn't cover "garlic powder".
     */
    private val PRODUCT_WORDS = setOf(
        "vinegar", "sauce", "paste", "powder", "stock", "broth", "flour", "oil", "extract", "syrup",
        "seed", "flake", "noodle", "wine", "cracker", "chip", "bouillon",
    )

    data class Match(
        val recipe: RecipeWithDetails,
        /** Display names of ingredients the pantry doesn't cover. */
        val missing: List<String>,
        /** Pantry items marked "use soon" that this recipe uses. */
        val usesSoon: List<String>,
    )

    fun covers(pantryKey: String, ingredientKey: String): Boolean {
        if (pantryKey.isBlank() || ingredientKey.isBlank()) return false
        if (pantryKey == ingredientKey) return true
        val p = pantryKey.split(' ').toSet()
        val i = ingredientKey.split(' ').toSet()
        return when {
            i.containsAll(p) -> (i - p).none { it in PRODUCT_WORDS }
            p.containsAll(i) -> (p - i).none { it in PRODUCT_WORDS }
            else -> false
        }
    }

    /** Recipes sorted by fewest missing ingredients, then by how many "use soon" items they use. */
    fun match(recipes: List<RecipeWithDetails>, pantry: List<PantryItemEntity>): List<Match> {
        val pantryKeys = pantry.map { Shopping.key(it.name) to it }
        return recipes
            .filter { it.ingredients.isNotEmpty() }
            .map { recipe ->
                val missing = mutableListOf<String>()
                val soon = mutableSetOf<String>()
                for (ingredient in recipe.orderedIngredients) {
                    val key = Shopping.key(ingredient.name)
                    if (key.isBlank() || key in ALWAYS_HAVE) continue
                    val covering = pantryKeys.filter { (pk, _) -> covers(pk, key) }
                    if (covering.isEmpty()) {
                        missing += Shopping.displayName(ingredient.name)
                    } else {
                        covering.filter { it.second.useSoon }.forEach { soon += it.second.name }
                    }
                }
                Match(recipe, missing.distinct(), soon.toList())
            }
            .sortedWith(compareBy<Match> { it.missing.size }.thenByDescending { it.usesSoon.size })
    }
}
