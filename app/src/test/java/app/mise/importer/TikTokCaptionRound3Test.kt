package app.mise.importer

import app.mise.data.RecipeSource
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Third round of real TikTok captions (improvements 62–75 in tiktok-import-log.md). */
class TikTokCaptionRound3Test {

    private fun parse(caption: String) = TextRecipeParser.parse(CaptionText.reflow(caption), RecipeSource.VIDEO)!!

    @Test fun bareRecipeHeadingSaltAndPepperAndGluedItems() {
        val r = parse(
            "Crockpot French Dip Sandwiches are one of my favorite dinner recipes!  Recipe  3-4 lb Chuck Roast Salt, pepper, and garlic powder  " +
                "2 TBSP butter  1 onion sliced  12 oz of beer  Sub rolls Provolone cheese  Steps Season the chuck roast on all sides.  " +
                "Put the seared chuck roast in a crock pot.  Enjoy!  #frenchdips #crockpot",
        )
        assertEquals("Crockpot French Dip Sandwiches", r.title)
        assertEquals(
            listOf("3-4 lb Chuck Roast", "Salt, pepper, and garlic powder", "2 TBSP butter", "1 onion sliced", "12 oz of beer", "Sub rolls", "Provolone cheese"),
            r.ingredients.map { it.raw },
        )
        assertEquals("Season the chuck roast on all sides.", r.steps.first())
    }

    @Test fun titleStartingWithANumberIsNotAnIngredient() {
        val r = parse(
            "21 Layer Air Fryer Nachos Layers below (makes a lot of nachos) 2 bags of Doritos (you chose the flavor) 2 cups salsa verde " +
                "1 pound tacos seasoned ground beef 1 cup black beans",
        )
        assertEquals("21 Layer Air Fryer Nachos", r.title)
        assertEquals("2 bags of Doritos (you chose the flavor)", r.ingredients.first().raw)
        assertEquals(4, r.ingredients.size)
    }

    @Test fun macroListAndBracketedServingsAreNotSteps() {
        val r = parse(
            "Honey Buffalo Chicken Mac And Cheese 🧀  (Makes 4 Servings)  Macros: - 560 Calories - 64g Protein - 54g Carbs  - 7g Fat " +
                "Ingredients: - 1 1/2 Cups Cottage Cheese (0% Fat)  - 24oz Chicken Breast  - Garlic Salt - Onion Powder  #cooking #fitness",
        )
        assertEquals(4, r.servings)
        assertTrue(r.steps.isEmpty())
        assertEquals(560, r.nutrition?.calories)
        assertEquals(64.0, r.nutrition?.proteinGrams!!, 1e-9)
        assertEquals(7.0, r.nutrition?.fatGrams!!, 1e-9)
        assertEquals(listOf("1 1/2 Cups Cottage Cheese (0% Fat)", "24oz Chicken Breast", "Garlic Salt", "Onion Powder"), r.ingredients.map { it.raw })
    }

    @Test fun dashedListWithNoAmountsIsTheIngredients() {
        val r = parse(
            "One of my most favorite quick and easy lunches!! Cheeseburger bowl 🍔🍟 - lettuce - ground meat topped with cheese - " +
                "caramelized onions - tomatoes - fries - pickles - homemade \"Mac\" sauce (Greek yogurt, mayo, ketchup, mustard, relish, " +
                "caramelized onions, water, salt, pepper, smoked paprika, garlic powder) #cheeseburgers #lunchideas",
        )
        assertEquals("Cheeseburger bowl", r.title)
        assertEquals(7, r.ingredients.size)
        assertEquals("ground meat topped with cheese", r.ingredients[1].raw)
        assertTrue(r.ingredients.last().raw.startsWith("homemade \"Mac\" sauce"))
        assertTrue(r.steps.isEmpty())
    }

    @Test fun dishNameAfterThisAndBlurbAfterTheMethod() {
        val r = parse(
            "Say “YUM” if you would eat this Creamy Protein Queso 🧀 🔥  What you need: 1 cup cottage cheese 1/2 packet taco seasoning " +
                "How to make it: 1. Blend the cottage cheese and taco seasoning.  2. Serve with your favorite crunchy snack and enjoy!  " +
                "This quick and easy high protein, low carb queso dip recipe is so delicious 😋🙌",
        )
        assertEquals("Creamy Protein Queso", r.title)
        assertEquals(listOf("Blend the cottage cheese and taco seasoning.", "Serve with your favorite crunchy snack and enjoy!"), r.steps)
    }

    @Test fun dishNameBeforeIsOrAre() {
        assertEquals("Pumpkin Cobbler", TextRecipeParser.cleanTitle("Pumpkin Cobbler is SO good! 😲"))
        assertEquals("This Pasta is amazing", TextRecipeParser.cleanTitle("This Pasta is amazing"))
    }

    @Test fun brandMentionAfterANoteAndCountUnit() {
        val r = parse(
            "HOT DOG BURNT ENDS • INGREDIENTS: 16ct hot dogs (I used @Ball Park Brand beef) @Kinder's Seasonings and Sauces AP Seasoning + Gold sauce " +
                "4T butter • INSTRUCTIONS: -Set smoker to 225°F -Score hot dogs",
        )
        assertEquals(
            listOf("16ct hot dogs (I used Ball Park Brand beef)", "Kinder's Seasonings and Sauces AP Seasoning + Gold sauce", "4T butter"),
            r.ingredients.map { it.raw },
        )
        assertEquals("count", r.ingredients[0].unit)
        assertEquals(16.0, r.ingredients[0].quantity!!, 1e-9)
    }

    @Test fun searchWordsAfterHashtagsDropped() {
        val text = CaptionText.reflow(
            "As always, prices will vary based on location and family size. These prices were taken from the Walmart website  " +
                "#creatorsearchinsights #budgetmeals #dinnerideas #recipes #viral  FYP Meal Plan Weeknight Dinners",
        )
        assertFalse(text.contains("FYP Meal Plan"))
    }

    @Test fun chatIsNotAMethod() {
        assertFalse(TextRecipeParser.readsLikeMethod("If you’re like me and don’t like over-powering onion flavor… try stuffing it with a shrimp."))
        assertFalse(TextRecipeParser.readsLikeMethod("These prices were taken directly from the Walmart website for my area (30 minutes outside seattle)"))
        assertFalse(TextRecipeParser.readsLikeMethod("That simple"))
        assertTrue(TextRecipeParser.readsLikeMethod("400 degrees F for 10 minutes, flip, 10 min 400 degrees."))
        assertTrue(TextRecipeParser.readsLikeMethod("Add the frozen tortellini to a sprayed casserole dish."))
    }

    private fun tiktokPage(desc: String, suggested: List<String>, extra: String = "") = """
        <html><head></head><body>
        <script id="__UNIVERSAL_DATA_FOR_REHYDRATION__" type="application/json">
        {"__DEFAULT_SCOPE__":{"webapp.video-detail":{"itemInfo":{"itemStruct":{"desc":${org.json.JSONObject.quote(desc)},
        "video":{"cover":"https://example.com/cover.jpg"},"suggestedWords":${org.json.JSONArray(suggested)}$extra}}}}}
        </script></body></html>
    """.trimIndent()

    @Test fun untitledCaptionTakesTheBestSearchSuggestion() = runBlocking {
        val html = tiktokPage(
            "•1 lb frozen tortellini •1 can of french onion soup •1 can of beef consommé •1/2 stick butter sliced  " +
                "Add the frozen tortellini to a sprayed casserole dish. Bake at 375 for 20 minutes. #frenchonionsoup #tortellini #dinnerideas",
            listOf("French Onion Soup", "french onion tortellini", "Tortellini Recipes", "tortellini soup", "recipe ideas", "meat tortellini"),
        )
        val r = RecipeLinkImporter().fromPage(html, "https://www.tiktok.com/@someone/video/1").getOrThrow()
        assertEquals("French Onion Tortellini", r.title)
        val pickles = RecipeLinkImporter().fromPage(
            tiktokPage(
                "#pickle #fritters #food #yummy #friedpickles #picklefritter #recipe #picklefritters",
                listOf("fried pickles", "Pickles Recipes", "pickles", "making pickles", "pickle making lady"),
            ),
            "https://www.tiktok.com/@someone/photo/2",
        ).getOrThrow()
        assertEquals("Fried Pickles", pickles.title)
    }

    @Test fun withheldTikTokPostSaysSo() = runBlocking {
        val html = """<html><body><script id="__UNIVERSAL_DATA_FOR_REHYDRATION__" type="application/json">
            {"__DEFAULT_SCOPE__":{"webapp.video-detail":{"statusCode":10249,"statusMessage":"content classification unavailable"}}}
            </script></body></html>"""
        val result = RecipeLinkImporter().fromPage(html, "https://www.tiktok.com/@someone/video/3")
        assertTrue(result.exceptionOrNull()?.message.orEmpty().startsWith("TikTok didn't share this post's details"))
    }

    @Test fun linkedRecipeTotalFromPrepAndCook() {
        val doc = org.jsoup.Jsoup.parse(
            """<script type="application/ld+json">{"@type":"Recipe","name":"Lazy Enchiladas","prepTime":"PT15M","cookTime":"PT1H15M",
               "recipeIngredient":["1 lb ground beef"],"recipeInstructions":["Brown the beef."]}</script>""",
        )
        assertEquals(90, JsonLdRecipeParser.parse(doc)?.totalMinutes)
    }
}
