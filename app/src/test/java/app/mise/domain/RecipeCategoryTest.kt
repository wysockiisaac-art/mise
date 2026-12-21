package app.mise.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class RecipeCategoryTest {
    private fun detect(title: String, vararg tags: String) = RecipeCategory.detect(title, tags.toList())

    @Test fun slushiBeatsDrink() {
        assertEquals(RecipeCategory.NINJA_SLUSHI, detect("Frozen Cherry Limeade Slushie", "drinks"))
        assertEquals(RecipeCategory.NINJA_SLUSHI, detect("Blue raspberry", "ninjaslushi", "slushi"))
    }

    @Test fun drinks() {
        assertEquals(RecipeCategory.DRINK, detect("Strawberry Lemonade"))
        assertEquals(RecipeCategory.DRINK, detect("Spicy Margarita", "Cocktails"))
        assertEquals(RecipeCategory.DRINK, detect("Green Smoothie"))
    }

    @Test fun desserts() {
        assertEquals(RecipeCategory.DESSERT, detect("Chewy Chocolate Chip Cookies"))
        assertEquals(RecipeCategory.DESSERT, detect("Apple Pie"))
        assertEquals(RecipeCategory.DESSERT, detect("No-churn vanilla ice cream"))
        assertEquals(RecipeCategory.DESSERT, detect("Fudgy Brownies"))
    }

    @Test fun appetizers() {
        assertEquals(RecipeCategory.APPETIZER, detect("Buffalo Chicken Dip"))
        assertEquals(RecipeCategory.APPETIZER, detect("Stuffed mushrooms", "Appetizers"))
    }

    @Test fun meals() {
        assertEquals(RecipeCategory.MEAL, detect("Lemon Garlic Salmon", "Dinner", "Fish"))
        assertEquals(RecipeCategory.MEAL, detect("Sheet pan chicken", "Main Course"))
    }

    @Test fun tagsWinOverTitle() {
        // Crab cakes are filed under the site's "Appetizer" tag, not as a cake.
        assertEquals(RecipeCategory.APPETIZER, detect("Maryland Crab Cakes", "Appetizer", "Seafood"))
    }

    @Test fun wholeWordsOnly() {
        assertEquals(RecipeCategory.MEAL, detect("Fluffy Pancakes", "Breakfast"))
        assertNull(detect("Fluffy Pancakes"))
        assertNull(detect("Pierogi with dipping sauce"))
    }

    @Test fun nothingMatches() {
        assertNull(detect("Roast Chicken", "airfryer"))
        assertNull(detect(""))
    }

    @Test fun storedNames() {
        assertEquals(RecipeCategory.NINJA_SLUSHI, RecipeCategory.fromStored("NINJA_SLUSHI"))
        assertNull(RecipeCategory.fromStored(null))
        assertNull(RecipeCategory.fromStored("nope"))
    }
}
