package app.mise.importer

import app.mise.data.RecipeSource
import org.jsoup.Jsoup
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class TextRecipeParserTest {

    @Test fun readsRecipeTextCopiedFromAWebPage() {
        // As copied from a recipe blog's card: blank lines, checkbox bullets, unnumbered steps.
        val text = """
            Easy Chicken Stir Fry

            Prep Time: 10 minutes
            Cook Time: 15 minutes
            Servings: 4

            Ingredients
            ▢ 1 lb chicken breast, sliced
            ▢ 2 tablespoons soy sauce
            ▢ 1 red bell pepper, sliced
            ▢ Salt, to taste

            Instructions
            Heat the oil in a large skillet over medium-high heat.
            Add the chicken and cook until browned, about 5 minutes.
            Stir in the soy sauce and pepper and cook 2 minutes more.
        """.trimIndent()
        val recipe = TextRecipeParser.parse(text, RecipeSource.PASTED)!!
        assertEquals("Easy Chicken Stir Fry", recipe.title)
        assertEquals(4, recipe.servings)
        assertEquals(10, recipe.prepMinutes)
        assertEquals(15, recipe.cookMinutes)
        assertEquals(
            listOf("1 lb chicken breast, sliced", "2 tablespoons soy sauce", "1 red bell pepper, sliced", "Salt, to taste"),
            recipe.ingredients.map { it.raw },
        )
        assertEquals(3, recipe.steps.size)
    }

    @Test fun readsHeadingsAndJoinsWrappedSteps() {
        val text = """
            Grandma's Banana Bread
            Serves 8
            Ingredients
            3 ripe bananas
            1/2 cup butter, melted
            1 cup sugar
            Directions
            1. Mash the bananas in a large
            bowl with the butter.
            2. Stir in the sugar.
        """.trimIndent()
        val recipe = TextRecipeParser.parse(text, RecipeSource.SCAN)!!
        assertEquals("Grandma's Banana Bread", recipe.title)
        assertEquals(8, recipe.servings)
        assertEquals(3, recipe.ingredients.size)
        assertEquals(listOf("Mash the bananas in a large bowl with the butter.", "Stir in the sugar."), recipe.steps)
    }

    @Test fun withoutHeadingsUsesLinesThatStartWithAmounts() {
        val text = """
            Quick Pancakes
            1 cup flour
            1 egg
            1 cup milk
            Whisk everything together.
            Cook on a hot pan until golden.
        """.trimIndent()
        val recipe = TextRecipeParser.parse(text, RecipeSource.SCAN)!!
        assertEquals(3, recipe.ingredients.size)
        assertEquals(2, recipe.steps.size)
    }

    @Test fun emptyTextHasNoRecipe() {
        assertNull(TextRecipeParser.parse("   ", RecipeSource.SCAN))
    }
}

class HtmlRecipeParserTest {

    @Test fun readsMicrodata() {
        val doc = Jsoup.parse(
            """
            <div itemscope itemtype="https://schema.org/Recipe">
              <h1 itemprop="name">Tomato Soup</h1>
              <meta itemprop="totalTime" content="PT40M">
              <span itemprop="recipeYield">Serves 4</span>
              <li itemprop="recipeIngredient">2 lb tomatoes</li>
              <li itemprop="recipeIngredient">1 onion</li>
              <div itemprop="recipeInstructions"><ol><li>Roast the tomatoes.</li><li>Blend.</li></ol></div>
            </div>
            """.trimIndent(),
            "https://example.com/soup",
        )
        val recipe = HtmlRecipeParser.parse(doc)!!
        assertEquals("Tomato Soup", recipe.title)
        assertEquals(40, recipe.totalMinutes)
        assertEquals(4, recipe.servings)
        assertEquals(2, recipe.ingredients.size)
        assertEquals(listOf("Roast the tomatoes.", "Blend."), recipe.steps)
    }

    @Test fun readsRecipePluginMarkup() {
        val doc = Jsoup.parse(
            """
            <h2 class="wprm-recipe-name">Lemon Chicken</h2>
            <ul><li class="wprm-recipe-ingredient">2 lb chicken thighs</li><li class="wprm-recipe-ingredient">1 lemon</li></ul>
            <div class="wprm-recipe-instruction-text">Season the chicken.</div>
            <div class="wprm-recipe-instruction-text">Roast 40 minutes.</div>
            """.trimIndent(),
        )
        val recipe = HtmlRecipeParser.parse(doc)!!
        assertEquals("Lemon Chicken", recipe.title)
        assertEquals(2, recipe.ingredients.size)
        assertEquals(2, recipe.steps.size)
    }

    @Test fun readsListsUnderHeadings() {
        val doc = Jsoup.parse(
            """
            <title>Best Salad | My Blog</title>
            <h2>Ingredients</h2><ul><li>1 head lettuce</li><li>2 tbsp olive oil</li></ul>
            <h2>Instructions</h2><ol><li>Wash the lettuce.</li><li>Dress and serve.</li></ol>
            """.trimIndent(),
        )
        val recipe = HtmlRecipeParser.parse(doc)
        assertNotNull(recipe)
        assertEquals(2, recipe!!.ingredients.size)
        assertEquals(2, recipe.steps.size)
    }
}
