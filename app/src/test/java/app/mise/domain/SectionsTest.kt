package app.mise.domain

import app.mise.data.RecipeDraft
import app.mise.importer.ImportedRecipe
import app.mise.importer.IngredientParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SectionsTest {

    @Test fun assignsEachLineToTheGroupAboveIt() {
        val lines = listOf("1 onion", Sections.header("For the sauce"), "2 tbsp butter", "", "1 cup cream", Sections.header(""), "Salt")
        val items = Sections.assign(lines) { text, section -> text to section }
        assertEquals(
            listOf("1 onion" to null, "2 tbsp butter" to "For the sauce", "1 cup cream" to "For the sauce", "Salt" to null),
            items,
        )
    }

    @Test fun linesRoundTripThroughAssign() {
        val items = listOf("a" to null, "b" to "Dough", "c" to "Dough", "d" to "Topping", "e" to null)
        val lines = Sections.lines(items, { it.first }, { it.second })
        assertEquals(
            listOf("a", Sections.header("Dough"), "b", "c", Sections.header("Topping"), "d", Sections.header(""), "e"),
            lines,
        )
        assertEquals(items, Sections.assign(lines) { text, section -> text to section })
    }

    @Test fun groupKeepsOverallIndexes() {
        val groups = Sections.group(listOf("a" to "Cake", "b" to "Cake", "c" to "Frosting")) { it.second }
        assertEquals(listOf("Cake", "Frosting"), groups.map { it.name })
        assertEquals(listOf(0, 1), groups[0].items.map { it.index })
        assertEquals(listOf(2), groups[1].items.map { it.index })
    }

    @Test fun recognisesGroupLabels() {
        assertTrue(Sections.looksLikeHeader("For the sauce:"))
        assertTrue(Sections.looksLikeHeader("Frosting:"))
        assertTrue(Sections.looksLikeHeader("For the dressing"))
        assertTrue(Sections.looksLikeHeader("Para la salsa."))
        assertFalse(Sections.looksLikeHeader("2 cups flour"))
        assertFalse(Sections.looksLikeHeader("Salt and pepper"))
        assertFalse(Sections.looksLikeHeader("Olive oil: 1/3 cup"))
    }

    @Test fun importedLabelsBecomeHeadersOnlyWithIngredientsAfterThem() {
        val marked = Sections.markHeaders(listOf("For the cake:", "2 cups flour", "Frosting:", "1 cup sugar", "Garnish:"))
        assertEquals(
            listOf(Sections.header("For the cake"), "2 cups flour", Sections.header("Frosting"), "1 cup sugar", "Garnish:"),
            marked,
        )
    }

    @Test fun draftFromImportKeepsGroups() {
        val imported = ImportedRecipe(
            title = "Cake", sourceUrl = null, imageUrl = null, servings = null, prepMinutes = null, cookMinutes = null,
            totalMinutes = null,
            ingredients = listOf("Cake:", "2 cups flour", "Frosting:", "1 cup butter").map(IngredientParser::parse),
            steps = listOf("Mix.", "Bake.", "Whip."),
            tags = emptyList(),
            stepSections = mapOf(0 to "Cake", 2 to "Frosting"),
        )
        val draft = RecipeDraft.from(imported)
        assertEquals(listOf(Sections.header("Cake"), "2 cups flour", Sections.header("Frosting"), "1 cup butter"), draft.ingredients)
        assertEquals(listOf(Sections.header("Cake"), "Mix.", "Bake.", Sections.header("Frosting"), "Whip."), draft.steps)
    }

    @Test fun editingKeepsTypedSpaces() {
        assertEquals("For the ", Sections.editableName(Sections.header("For the ")))
        assertEquals("For the", Sections.name(Sections.header("For the ")))
    }
}
