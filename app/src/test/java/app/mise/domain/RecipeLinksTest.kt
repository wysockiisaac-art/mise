package app.mise.domain

import app.mise.domain.RecipeLinks.Title
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class RecipeLinksTest {
    private val titles = listOf(
        Title(1, "Easy Homemade Pizza Dough"),
        Title(2, "Grandma's Pie Crust"),
        Title(3, "Chicken Broth Soup"),
        Title(4, "Basil Pesto"),
        Title(5, "Margherita Pizza"),
        Title(6, "Chocolate Chip Cookies"),
    )

    @Test fun ingredientNamingARecipeLinksToIt() {
        assertEquals(1L, RecipeLinks.forIngredient("batch pizza dough (see recipe)", titles, selfId = 5)?.id)
        assertEquals(1L, RecipeLinks.forIngredient("store-bought or homemade pizza dough", titles, selfId = 5)?.id)
        assertEquals(6L, RecipeLinks.forIngredient("chocolate chip cookies, crumbled", titles, selfId = 5)?.id)
    }

    @Test fun titleWithOneMoreWordInFrontStillMatches() {
        assertEquals(2L, RecipeLinks.forIngredient("pie crust", titles, selfId = 99)?.id)
    }

    @Test fun differentDishIsNotALink() {
        // "Chicken Broth Soup" is a soup, not broth.
        assertNull(RecipeLinks.forIngredient("chicken broth", titles, selfId = 99))
        // One word isn't enough to point at "Basil Pesto" (it would also send "butter" to "Peanut Butter").
        assertNull(RecipeLinks.forIngredient("pesto", titles, selfId = 99))
        assertNull(RecipeLinks.forIngredient("flour", titles, selfId = 99))
    }

    @Test fun neverLinksToItself() {
        assertNull(RecipeLinks.forIngredient("pizza dough", titles, selfId = 1))
    }

    @Test fun stepsNamingARecipeLinkToIt() {
        assertEquals(listOf(1L), RecipeLinks.forStep("Roll out the pizza dough on a floured board.", titles, selfId = 5).map { it.id })
        assertEquals(emptyList<Long>(), RecipeLinks.forStep("Bake until golden.", titles, selfId = 5).map { it.id })
    }
}
