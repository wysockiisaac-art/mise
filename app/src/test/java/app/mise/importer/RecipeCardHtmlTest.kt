package app.mise.importer

import app.mise.data.RecipeDraft
import app.mise.domain.Sections
import org.jsoup.Jsoup
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** Group names, notes, yields and nutrition that sites show but the recipe data used to lose. */
class RecipeCardHtmlTest {

    private fun page(jsonLd: String, body: String) = Jsoup.parse(
        """<html><head><script type="application/ld+json">$jsonLd</script></head><body>$body</body></html>""",
        "https://example.com/recipe",
    )

    private val korean = """{"@type":"Recipe","name":"Korean Fried Chicken","recipeIngredient":
        ["2 pounds chicken","1 egg","1/2 cup cornstarch","oil","3 tbsp butter","2 tbsp gochujang","sesame seeds"]}"""

    @Test fun wprmGroupNamesBecomeIngredientSections() {
        val doc = page(
            korean,
            """
            <div class="wprm-recipe-container">
              <div class="wprm-recipe-ingredient-group"><ul>
                <li class="wprm-recipe-ingredient">2 pounds chicken</li><li class="wprm-recipe-ingredient">1 egg</li>
                <li class="wprm-recipe-ingredient">1/2 cup cornstarch</li><li class="wprm-recipe-ingredient">oil</li></ul></div>
              <div class="wprm-recipe-ingredient-group"><h4 class="wprm-recipe-group-name">Korean Sauce</h4><ul>
                <li class="wprm-recipe-ingredient">3 tbsp butter</li><li class="wprm-recipe-ingredient">2 tbsp gochujang</li></ul></div>
              <div class="wprm-recipe-ingredient-group"><h4 class="wprm-recipe-group-name">Garnish:</h4><ul>
                <li class="wprm-recipe-ingredient">sesame seeds</li></ul></div>
              <div class="wprm-recipe-notes-container"><h3 class="wprm-recipe-header">Notes</h3>
                <div class="wprm-recipe-notes"><ul><li>Thighs work too.</li><li>Double fry for crunch.</li></ul></div></div>
            </div>
            """,
        )
        val recipe = JsonLdRecipeParser.parse(doc)!!
        assertEquals(mapOf(4 to "Korean Sauce", 6 to "Garnish"), recipe.ingredientSections)
        assertEquals("• Thighs work too.\n• Double fry for crunch.", recipe.notes)

        val draft = RecipeDraft.from(recipe)
        assertEquals(Sections.header("Korean Sauce"), draft.ingredients[4])
        assertEquals("3 tbsp butter", draft.ingredients[5])
        assertEquals("• Thighs work too.\n• Double fry for crunch.", draft.sourceNotes)
    }

    @Test fun groupsThatDontLineUpAreLeftOut() {
        val doc = page(
            korean,
            """<div class="wprm-recipe-ingredient-group"><h4 class="wprm-recipe-group-name">Sauce</h4><ul>
               <li class="wprm-recipe-ingredient">3 tbsp butter</li></ul></div>""",
        )
        assertEquals(emptyMap<Int, String>(), JsonLdRecipeParser.parse(doc)!!.ingredientSections)
    }

    @Test fun allrecipesListHeadings() {
        val doc = page(
            """{"@type":"Recipe","name":"Big Mac Sliders","recipeIngredient":["1 lb beef","12 rolls","1/2 cup mayo"]}""",
            """
            <div class="mm-recipes-structured-ingredients">
              <p class="mm-recipes-structured-ingredients__list-heading">Sliders</p>
              <ul class="mm-recipes-structured-ingredients__list"><li>1 lb beef</li><li>12 rolls</li></ul>
              <p class="mm-recipes-structured-ingredients__list-heading">Big Mac Sauce</p>
              <ul class="mm-recipes-structured-ingredients__list"><li>1/2 cup mayo</li></ul>
            </div>
            """,
        )
        assertEquals(mapOf(0 to "Sliders", 2 to "Big Mac Sauce"), JsonLdRecipeParser.parse(doc)!!.ingredientSections)
    }

    @Test fun tastyAndMediavineNotes() {
        val tasty = page(
            """{"@type":"Recipe","name":"Onion Boil"}""",
            """<div class="tasty-recipes-notes"><h3>Notes</h3><div class="tasty-recipes-notes-body"><p>Store leftovers in the fridge.</p></div></div>""",
        )
        assertEquals("Store leftovers in the fridge.", JsonLdRecipeParser.parse(tasty)!!.notes)
        val mv = page(
            """{"@type":"Recipe","name":"Eggnog Milkshake"}""",
            """<div class="mv-create-notes"><h3 class="mv-create-notes-title">Notes</h3><div class="mv-create-notes-content">
               <p></p><ul><li>Colder ingredients freeze faster.</li></ul></div></div>""",
        )
        assertEquals("• Colder ingredients freeze faster.", JsonLdRecipeParser.parse(mv)!!.notes)
        assertNull(JsonLdRecipeParser.parse(page("""{"@type":"Recipe","name":"Plain"}""", ""))!!.notes)
        // Heartbeet Kitchen's notes were only a video prompt and leftover editor markup.
        val junk = page(
            """{"@type":"Recipe","name":"Smash Burger Tacos"}""",
            """<div class="wprm-recipe-notes"><p>WATCH HOW TO MAKE:</p><p>&lt;span data-mce-type="bookmark"&gt;&#xFEFF;&lt;/span&gt;</p></div>""",
        )
        assertNull(JsonLdRecipeParser.parse(junk)!!.notes)
    }

    @Test fun keepsWhatTheRecipeMakes() {
        fun parse(yield: String) = JsonLdRecipeParser.parse(page("""{"@type":"Recipe","name":"X","recipeYield":$yield}""", ""))!!
        parse("""["12", "12 sliders"]""").let { assertEquals(12, it.servings); assertEquals("12 sliders", it.yieldText) }
        parse("""["15", "2 (8x4-inch) loaves"]""").let { assertEquals(15, it.servings); assertEquals("2 (8x4-inch) loaves", it.yieldText) }
        parse("\"12 pieces, 12 serving(s)\"").let { assertEquals(12, it.servings); assertEquals("12 pieces", it.yieldText) }
        // An amount of drink isn't a number of servings.
        parse("\"1 quart\"").let { assertNull(it.servings); assertEquals("1 quart", it.yieldText) }
        parse("""["4", "4 servings"]""").let { assertEquals(4, it.servings); assertNull(it.yieldText) }
        parse("\"Serves 6\"").let { assertEquals(6, it.servings); assertNull(it.yieldText) }
        parse("\"4 serving(s)\"").let { assertNull(it.yieldText) }
    }

    @Test fun readsTheFullNutritionPanel() {
        val n = JsonLdRecipeParser.parse(
            page(
                """{"@type":"Recipe","name":"X","nutrition":{"calories":"320 kcal","proteinContent":"20 g","carbohydrateContent":"30 g",
                "fatContent":"12 g","saturatedFatContent":"4.5 g","fiberContent":"3 g","sugarContent":"8 g",
                "sodiumContent":"640 mg","cholesterolContent":"0.075 g"}}""",
                "",
            ),
        )!!.nutrition!!
        assertEquals(4.5, n.saturatedFatGrams!!, 0.001)
        assertEquals(3.0, n.fiberGrams!!, 0.001)
        assertEquals(8.0, n.sugarGrams!!, 0.001)
        assertEquals(640.0, n.sodiumMg!!, 0.001)
        assertEquals(75.0, n.cholesterolMg!!, 0.001)
    }
}
