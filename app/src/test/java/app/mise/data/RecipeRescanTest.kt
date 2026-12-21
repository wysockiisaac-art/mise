package app.mise.data

import app.mise.data.RecipeRescan.Filled
import app.mise.importer.ImportedRecipe
import app.mise.importer.IngredientParser
import app.mise.importer.Nutrition
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RecipeRescanTest {

    private fun saved(
        recipe: RecipeEntity,
        ingredients: List<String> = emptyList(),
        steps: List<String> = emptyList(),
        sections: List<String?> = ingredients.map { null },
    ) = RecipeWithDetails(
        recipe = recipe,
        ingredients = ingredients.mapIndexed { i, line ->
            val p = IngredientParser.parse(line)
            IngredientEntity(id = 100L + i, recipeId = 1, position = i, quantity = p.quantity, quantityMax = p.quantityMax, unit = p.unit, name = p.name, raw = p.raw, section = sections[i])
        },
        steps = steps.mapIndexed { i, s -> StepEntity(id = 200L + i, recipeId = 1, position = i, text = s) },
        photos = emptyList(),
    )

    private fun fresh(
        ingredients: List<String> = emptyList(),
        sections: Map<Int, String> = emptyMap(),
        prep: Int? = null, cook: Int? = null, total: Int? = null,
        notes: String? = null, yieldText: String? = null, servings: Int? = null,
        nutrition: Nutrition? = null, image: String? = null,
    ) = ImportedRecipe(
        title = "x", sourceUrl = "https://example.com", imageUrl = image, servings = servings,
        prepMinutes = prep, cookMinutes = cook, totalMinutes = total,
        ingredients = ingredients.map(IngredientParser::parse), steps = emptyList(), tags = emptyList(),
        nutrition = nutrition, ingredientSections = sections, notes = notes, yieldText = yieldText,
    )

    private val link = RecipeEntity(id = 1, title = "Korean Fried Chicken", source = RecipeSource.LINK.name, sourceUrl = "https://example.com")

    @Test fun videoRecipeGetsTimesFromItsSteps() {
        val video = RecipeEntity(id = 1, title = "French Onion Tortellini", source = RecipeSource.VIDEO.name)
        val result = RecipeRescan.merge(saved(video, steps = listOf("Bake at 375 for 20 minutes.", "Cook for another 20 minutes.")), fresh = null)
        assertEquals(40, result.recipe.cookMinutes)
        assertEquals(setOf(Filled.TIMES), result.filled)
        assertTrue(!RecipeRescan.hasPage(video))
    }

    @Test fun fillsBlanksFromThePage() {
        val result = RecipeRescan.merge(
            saved(link.copy(servings = 12), ingredients = listOf("1 lb beef", "12 rolls", "1/2 cup mayo")),
            fresh(
                ingredients = listOf("1 lb beef", "12 rolls", "1/2 cup mayo"),
                sections = mapOf(0 to "Sliders", 2 to "Big Mac Sauce"),
                cook = 20, notes = "Toast the buns.", yieldText = "12 sliders", servings = 10,
                image = "https://example.com/full.jpg",
            ),
        )
        val r = result.recipe
        assertEquals(20, r.cookMinutes)
        assertEquals("Toast the buns.", r.sourceNotes)
        assertEquals("12 sliders", r.yieldText)
        // Servings the cook already has stay.
        assertEquals(12, r.servings)
        assertEquals("https://example.com/full.jpg", r.imageUrl)
        assertEquals(mapOf(100L to "Sliders", 101L to "Sliders", 102L to "Big Mac Sauce"), result.sections)
        assertEquals(setOf(Filled.TIMES, Filled.NOTES, Filled.YIELD, Filled.PHOTO, Filled.GROUPS), result.filled)
    }

    @Test fun neverOverwritesWhatsThere() {
        val mine = link.copy(prepMinutes = 5, cookMinutes = 10, totalMinutes = 15, sourceNotes = "My edit", yieldText = "1 pan", imageUrl = "/photos/mine.jpg")
        val result = RecipeRescan.merge(saved(mine), fresh(prep = 20, cook = 30, total = 50, notes = "Theirs", yieldText = "12 bars", image = "https://example.com/a.jpg"))
        assertEquals(mine, result.recipe)
        assertTrue(result.filled.isEmpty())
    }

    @Test fun groupsSkippedWhenTheListWasEdited() {
        val result = RecipeRescan.merge(
            saved(link, ingredients = listOf("1 lb beef", "10 rolls")),
            fresh(ingredients = listOf("1 lb beef", "12 rolls"), sections = mapOf(1 to "Buns")),
        )
        assertTrue(result.sections.isEmpty())
        val grouped = RecipeRescan.merge(
            saved(link, ingredients = listOf("1 lb beef", "12 rolls"), sections = listOf(null, "Mine")),
            fresh(ingredients = listOf("1 lb beef", "12 rolls"), sections = mapOf(1 to "Buns")),
        )
        assertTrue(grouped.sections.isEmpty())
    }

    @Test fun sourceNutritionReplacesAnEstimateAndFillsExtras() {
        val panel = Nutrition(320, 20.0, 30.0, 12.0, saturatedFatGrams = 4.0, fiberGrams = 3.0, sodiumMg = 640.0)
        val estimated = RecipeRescan.merge(saved(link.copy(calories = 500, nutritionEstimated = true)), fresh(nutrition = panel)).recipe
        assertEquals(320, estimated.calories)
        assertEquals(false, estimated.nutritionEstimated)
        assertEquals(640.0, estimated.sodiumMg!!, 0.0)

        val fromSite = RecipeRescan.merge(saved(link.copy(calories = 300, proteinGrams = 18.0)), fresh(nutrition = panel)).recipe
        assertEquals(300, fromSite.calories)
        assertEquals(18.0, fromSite.proteinGrams!!, 0.0)
        assertEquals(3.0, fromSite.fiberGrams!!, 0.0)
        assertNull(fromSite.sugarGrams)
    }
}
