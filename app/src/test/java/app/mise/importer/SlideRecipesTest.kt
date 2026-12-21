package app.mise.importer

import app.mise.data.RecipeSource
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Slideshows of several meals, one per picture (the @eatforcheap "$10 Dinners" layout). The text
 * comes as on-device recognition returned it: out of order, with packaging text on every slide.
 */
class SlideRecipesTest {

    private val post = ImportedRecipe(
        title = "Got \$10? Then you've got dinner!", sourceUrl = "https://www.tiktok.com/@someone/photo/1", imageUrl = "cover",
        servings = null, prepMinutes = null, cookMinutes = null, totalMinutes = null, ingredients = emptyList(), steps = emptyList(),
        tags = listOf("budgetmeals"), source = RecipeSource.VIDEO, postImages = listOf("s0", "s1", "s2"),
    )

    /** Each entry is text, top and letter height; every line is its own block, in the order given. */
    private fun slide(url: String, vararg lines: Triple<String, Int, Int>) = SlideRecipes.Slide(
        url,
        blocks = lines.map { it.first },
        lines = lines.map { SlideRecipes.Line(it.first, it.second, 100, it.third) },
    )

    private val dinners = listOf(
        slide(
            "s0",
            Triple("Chicken Parm Nuggets- \$10.21", 330, 90), Triple("Chicken ralsed with no added hormones", 1050, 14),
            Triple("\$10 Dinners", 90, 160), Triple("PERISHABLE", 2100, 12), Triple("\$5.97", 450, 55), Triple("Great", 720, 30),
            Triple("Value", 750, 20), Triple("Fully Cooked", 790, 22), Triple("NET WT 32 0Z (2 LB) 907g", 1160, 18),
            Triple("Çhicken Nuggets", 820, 30), Triple("\$1.83", 1300, 55), Triple("Great Value", 1700, 30), Triple("Parmesan", 1780, 40),
            Triple("Spaghetti", 830, 30), Triple("\$1.67", 1310, 55), Triple("Traditional", 1760, 35), Triple("Pasta Sauce", 1800, 25),
            Triple("\$.74", 640, 55),
        ),
        slide(
            "s1",
            Triple("Great Value", 740, 30), Triple("\$10 Dinners", 90, 160), Triple("Lazy French Dips- \$9.90", 340, 90),
            Triple("\$4.24", 480, 55), Triple("Roast Beef", 840, 35), Triple("@BudgetMeals \$1.72", 1240, 50), Triple("Sliced Provolone", 1690, 30),
            Triple("\$2.96", 480, 55), Triple("Sub 6 ROLLS", 1080, 35), Triple("\$.98", 1360, 55), Triple("Au Jus Gravy Mix", 1520, 40),
        ),
        // The name wraps onto two lines, and recognition splits it.
        slide(
            "s2",
            Triple("Lazy Chicken", 300, 88), Triple("\$10 Dinners", 90, 160), Triple("Great", 700, 30), Triple("\$2.12", 440, 55),
            Triple("Flour Tortillas", 820, 30), Triple("Finely Shredded Monterey Jack", 1650, 18), Triple("Cheddar", 1700, 30),
            Triple("Quesadillas-\$10.97", 395, 88), Triple("TACO BELL", 1500, 30), Triple("HOT SAUCE", 1540, 30),
        ),
        // The name comes run together with the prices under it, and the packaging barely reads.
        slide(
            "s3",
            Triple("\$10 Dinners", 90, 160), Triple("Cheddar Broccoli Sausage- \$9.94 For the rice es \$1.92", 330, 90),
            Triple("Rice & Pasta Blend with Broccoli", 800, 20), Triple("Rnon", 870, 57), Triple("EST 1934 -", 1500, 30),
            // A logo lower down, in larger letters than the dish name.
            Triple("JACKDANIEX", 700, 120),
        ),
        slide("s4", Triple("Like and follow for more", 200, 170), Triple("@eatforcheap", 2100, 90)),
    )

    @Test fun eachSlideUnderASharedHeadingIsARecipe() {
        val recipes = SlideRecipes.split(dinners, post)
        assertEquals(
            listOf("Chicken Parm Nuggets", "Lazy French Dips", "Lazy Chicken Quesadillas", "Cheddar Broccoli Sausage"),
            recipes.map { it.title },
        )
        assertEquals("s1", recipes[1].imageUrl)
        assertEquals(post.sourceUrl, recipes[1].sourceUrl)
        assertEquals(post.tags, recipes[1].tags)
        val first = recipes[0].ingredients.map { it.raw }
        assertTrue(first.toString(), first.containsAll(listOf("Chicken Nuggets", "Spaghetti", "Parmesan")))
        assertTrue(first.toString(), first.none { "Dinners" in it || "Parm Nuggets" in it })
        val second = recipes[1].ingredients.map { it.raw }
        assertTrue(second.toString(), second.containsAll(listOf("Roast Beef", "Sliced Provolone", "Au Jus Gravy Mix")))
    }

    @Test fun headingWithoutPricesStillSplits() {
        val slides = listOf(
            slide(
                "s0", Triple("Lazy Mom Dinners", 100, 160), Triple("KFC Bowls", 300, 80), Triple("Popcorn Chicken", 900, 30),
                Triple("MASHED POTATOES", 890, 20), Triple("Sharp Cheddar", 1700, 35), Triple("Brown Gravy Mix", 1600, 35),
            ),
            slide(
                "s1", Triple("Lazy Mom Dinners", 100, 160), Triple("French Bread Pizza", 380, 80), Triple("Traditional Pasta Sauce", 950, 30),
                Triple("Mozzarella", 1750, 30), Triple("Pepperoni", 1650, 40),
            ),
        )
        assertEquals(listOf("KFC Bowls", "French Bread Pizza"), SlideRecipes.split(slides, post).map { it.title })
    }

    @Test fun oneRecipeToldAcrossSlidesIsNotSplit() {
        // Instructions over photos: no heading shared across slides.
        val steps = listOf(
            slide("s0", Triple("Chop those pickles...", 300, 60)),
            slide("s1", Triple("Mix the batter", 300, 60), Triple("flour", 900, 20), Triple("egg", 950, 20)),
            slide("s2", Triple("Fry until golden", 300, 60)),
        )
        assertTrue(SlideRecipes.split(steps, post).isEmpty())
        // The same title on every slide, then a step in smaller letters, isn't a set of meals either.
        val titled = listOf(
            slide("s0", Triple("Pickle Fritters", 100, 120), Triple("Chop those pickles...", 300, 70), Triple("pickles", 900, 20)),
            slide("s1", Triple("Pickle Fritters", 100, 120), Triple("Mix the batter", 300, 70), Triple("flour", 900, 20), Triple("egg", 950, 20)),
        )
        assertTrue(SlideRecipes.split(titled, post).isEmpty())
        // A shared heading and names, but no products readable on the slides.
        val labelsOnly = listOf(
            slide("s0", Triple("Weekly Plan", 100, 120), Triple("Monday Tacos", 300, 70)),
            slide("s1", Triple("Weekly Plan", 100, 120), Triple("Tuesday Pasta", 300, 70)),
        )
        assertTrue(SlideRecipes.split(labelsOnly, post).isEmpty())
        assertTrue(SlideRecipes.split(titled, post).isEmpty())
        assertTrue(SlideRecipes.split(listOf(slide("s0", Triple("Chop those pickles...", 300, 60))), post).isEmpty())
    }
}
