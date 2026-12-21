package app.mise.data

import app.mise.domain.RecipeCategory
import app.mise.domain.Sections
import app.mise.importer.Nutrition
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class RecipeJsonTest {
    private val draft = RecipeDraft(
        existingId = 7,
        title = "Pancakes",
        servings = "4",
        prepMinutes = "10",
        tags = "breakfast, easy",
        ingredients = listOf("2 cups flour", "1 egg", Sections.header("Topping"), "maple syrup"),
        steps = listOf("Mix.", "Cook."),
        sourceUrl = "https://example.com/pancakes",
        imageUrl = "photo.jpg",
        notes = "Kids love these",
        category = RecipeCategory.MEAL,
        nutrition = Nutrition(calories = 300, proteinGrams = 8.0, carbsGrams = null, fatGrams = null),
    )

    private fun ok(text: String, base: RecipeDraft = draft) =
        RecipeJson.decode(text, base) as? RecipeJson.Result.Ok ?: error("Expected valid: ${RecipeJson.decode(text, base)}")

    private fun errors(text: String, base: RecipeDraft = draft) =
        (RecipeJson.decode(text, base) as? RecipeJson.Result.Invalid)?.errors ?: error("Expected invalid")

    @Test fun roundTripChangesNothing() {
        val back = ok(RecipeJson.encode(draft))
        assertEquals(draft, back.draft)
        assertEquals(emptyList<String>(), RecipeJson.changes(draft, back.draft))
        assertEquals(emptyList<String>(), back.warnings)
    }

    @Test fun keepsWhatIsNotInTheJson() {
        val back = ok("""{"format":"simmer-recipe/1","title":"Fluffy pancakes"}""").draft
        assertEquals("Fluffy pancakes", back.title)
        assertEquals(draft.ingredients, back.ingredients)
        assertEquals(7L, back.existingId)
        assertEquals("photo.jpg", back.imageUrl)
        assertEquals("https://example.com/pancakes", back.sourceUrl)
        assertEquals("Kids love these", back.notes)
    }

    @Test fun readsAnAiReplyWithFencesAndChat() {
        val reply = """
            Sure! Here's the improved recipe:
            ```json
            {
              "format": "simmer-recipe/1",
              "title": "Pancakes",
              "servings": 6,
              "cookMinutes": "15",
              "category": "Dessert",
              "ingredients": [
                {"section": null, "items": ["2 cups flour", "- 2 eggs"]},
                {"section": "For the topping:", "items": ["maple syrup"]}
              ],
              "steps": ["1. Whisk everything.", "Step 2: Cook on a hot griddle."],
              "nutrition": {"calories": 310.4, "proteinGrams": 9}
            }
            ```
            Enjoy!
        """.trimIndent()
        val d = ok(reply).draft
        assertEquals("6", d.servings)
        assertEquals("15", d.cookMinutes)
        assertEquals(RecipeCategory.DESSERT, d.category)
        assertEquals(listOf("2 cups flour", "2 eggs", Sections.header("For the topping"), "maple syrup"), d.ingredients)
        assertEquals(listOf("Whisk everything.", "Cook on a hot griddle."), d.steps)
        assertEquals(310, d.nutrition?.calories)
    }

    @Test fun nullClears() {
        val d = ok("""{"servings": null, "nutrition": null, "category": null, "tags": []}""").draft
        assertEquals("", d.servings)
        assertEquals(null, d.nutrition)
        assertEquals(null, d.category)
        assertEquals("", d.tags)
    }

    @Test fun syntaxErrorsSayWhere() {
        val e = errors("{\n  \"title\": \"Pancakes\"\n  \"servings\": 4\n}").single()
        assertTrue(e, e.contains("line 3"))
    }

    @Test fun truncatedJsonIsCaught() {
        val e = errors("""{"title": "Pancakes", "steps": ["Mix."""").single()
        assertTrue(e, e.isNotBlank())
    }

    @Test fun wrongTypesAreErrors() {
        val e = errors(
            """{"title": "", "servings": "four", "prepMinutes": -5, "category": "brunch", "ingredients": [{"items": "flour"}], "nutrition": {"calories": "300 kcal"}}""",
        )
        assertTrue(e.toString(), e.any { "title" in it })
        assertTrue(e.toString(), e.any { "servings" in it })
        assertTrue(e.toString(), e.any { "prepMinutes" in it })
        assertTrue(e.toString(), e.any { "category" in it })
        assertTrue(e.toString(), e.any { "ingredients" in it })
        assertTrue(e.toString(), e.any { "calories" in it })
    }

    @Test fun noJsonOrNoFields() {
        assertTrue(errors("just some words").single().contains("no JSON"))
        assertTrue(errors("""{"hello": 1}""").single().contains("None of the recipe's fields"))
        errors("""[1, 2]""")
    }

    @Test fun newRecipeNeedsATitle() {
        val e = errors("""{"ingredients": ["1 egg"]}""", RecipeDraft())
        assertTrue(e.toString(), e.any { "title" in it })
    }

    @Test fun unknownFieldsAreWarningsNotErrors() {
        val r = ok("""{"title": "Pancakes", "difficulty": "easy"}""")
        assertTrue(r.warnings.toString(), r.warnings.any { "difficulty" in it })
    }

    @Test fun changesAreListed() {
        val after = ok("""{"title": "Best pancakes", "servings": 6, "steps": [{"section": null, "items": ["Mix.", "Rest 5 minutes.", "Cook."]}]}""").draft
        val c = RecipeJson.changes(draft, after)
        assertTrue(c.toString(), c.any { it.startsWith("Title") })
        assertTrue(c.toString(), c.any { it.startsWith("Serves") })
        assertTrue(c.toString(), c.any { it.startsWith("Steps") && "2 → 3" in it })
    }

    @Test fun promptHasInstructionsAndJson() {
        val p = RecipeJson.aiPrompt(draft)
        assertTrue(p.contains("ONLY the JSON"))
        assertTrue(RecipeJson.looksLikeRecipeJson(p))
        // The prompt itself, pasted back, reads as the same recipe.
        assertEquals(draft, ok(p).draft)
    }
}
