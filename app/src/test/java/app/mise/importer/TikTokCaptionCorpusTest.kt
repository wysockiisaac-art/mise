package app.mise.importer

import app.mise.data.RecipeSource
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Caption layouts seen on real TikTok recipe posts, as the page delivers them (line breaks flattened). */
class TikTokCaptionCorpusTest {

    private fun parse(caption: String) = TextRecipeParser.parse(CaptionText.reflow(caption), RecipeSource.VIDEO)!!

    @Test fun inlineNumberedStepsWithFullStops() {
        val r = parse(
            "BISCUITS (recipe below)⬇️ INGREDIENTS  • 6 cups of flour.(250ml x6) • 400 grams of margarine. • 4 eggs. " +
                "• Vanilla essence.(Go crazy)😜 METHOD  1. Preheat oven to 180 degrees celsius, grease your pan and set aside. " +
                "2. Into a medium bowl, whisk margarine until smooth. 3. Bake for 10-15 minutes. #biscuits#cookies",
        )
        assertEquals(
            listOf("6 cups of flour (250ml x6)", "400 grams of margarine", "4 eggs", "Vanilla essence (Go crazy)"),
            r.ingredients.map { it.raw },
        )
        assertEquals(3, r.steps.size)
        assertEquals("Bake for 10-15 minutes.", r.steps[2])
    }

    @Test fun asteriskBulletsNonBreakingSpacesAndNoTitle() {
        val r = parse(
            "* 1.5 cups flour * ¼ teaspoon salt * 2 eggs - beaten * French vanilla ice cream, or ice cream of your choice " +
                "1.  In a large mixing bowl, combine flour and salt. 2. Add the eggs. Mix together. 3. Top with ice cream, and enjoy!",
        )
        assertEquals("", r.title)
        assertEquals(
            listOf("1.5 cups flour", "¼ teaspoon salt", "2 eggs - beaten", "French vanilla ice cream, or ice cream of your choice"),
            r.ingredients.map { it.raw },
        )
        assertEquals("cup", r.ingredients[0].unit)
        assertEquals(listOf("In a large mixing bowl, combine flour and salt.", "Add the eggs. Mix together.", "Top with ice cream, and enjoy!"), r.steps)
    }

    @Test fun recipeColonHeadingAndMethodGluedToLastIngredient() {
        val r = parse(
            "Recipe: 2 cups of flour 2 tsp of baking powder 1/3 cup of sugar (use 1 cup if you want them sweet) 2 eggs " +
                "1 tsp banilla essence Mix dry ingredients together. Add wet to dry. Bake at 180 degrees for 25 minutes.",
        )
        assertEquals(
            listOf("2 cups of flour", "2 tsp of baking powder", "1/3 cup of sugar (use 1 cup if you want them sweet)", "2 eggs", "1 tsp banilla essence"),
            r.ingredients.map { it.raw },
        )
        assertTrue(r.steps.first().startsWith("Mix dry ingredients together."))
    }

    @Test fun youllNeedHeadingWithoutMethodHeading() {
        val r = parse(
            "Let’s Make Cup Cakes😋😋🔥 Ingredients You’ll Need: 1 cup of sugar 1 cup margarine  4 eggs Half a cup of milk " +
                "2 cups All purpose flour 1tsp baking powder  Mix well pre heat the oven 225 degrees cook for 35 minutes  #cupcakes",
        )
        assertEquals("Let’s Make Cup Cakes", r.title)
        assertEquals(
            listOf("1 cup of sugar", "1 cup margarine", "4 eggs", "Half a cup of milk", "2 cups All purpose flour", "1tsp baking powder"),
            r.ingredients.map { it.raw },
        )
        assertEquals(0.5, r.ingredients[3].quantity!!, 0.0)
        assertEquals(listOf("Mix well pre heat the oven 225 degrees cook for 35 minutes"), r.steps)
    }

    @Test fun methodBeforeIngredients() {
        val r = parse(
            "SOO buttery and has the perfect taste! Directions:  Place in the crockpot on low for 3 hours and stir every 45 mins! " +
                "Ingredients:  2 cups of pretzels  1 1/2 cups of cheese crackers  Wet mixture:  1/2 cup of melted butter  #crockpot",
        )
        assertEquals(listOf("2 cups of pretzels", "1 1/2 cups of cheese crackers", "1/2 cup of melted butter"), r.ingredients.map { it.raw })
        assertEquals(listOf("Place in the crockpot on low for 3 hours and stir every 45 mins!"), r.steps)
    }

    @Test fun squareBulletsLabelledMacrosAndYouNeed() {
        val r = parse(
            "High Protein Office Meal Prep 🤤 Easy, quickly made and super tasty!  YOU NEED: ▪️Cucumber ▪️Tomato ▪️50g light feta  " +
                "▪️pita  Macros for one portion:  Calories: 524 Protein: 38g Fat: 26g Carbs: 39g  Save this for next week 🔥 #mealprep",
        )
        assertEquals("High Protein Office Meal Prep", r.title)
        assertEquals(listOf("Cucumber", "Tomato", "50g light feta", "pita"), r.ingredients.map { it.raw })
        assertEquals(Nutrition(calories = 524, proteinGrams = 38.0, carbsGrams = 39.0, fatGrams = 26.0), r.nutrition)
    }

    @Test fun macrosSeparatedByBarsAndServingsInHeading() {
        val r = parse(
            "Creamy Tuscan Chicken Meal Prep! Macros per serving (4 total) 502 Calories | 49g Protein | 45g Carbs | 13g Fat " +
                "Ingredients (for 4 servings) - 700g Cubed Chicken Breast - 2 tsp Dried Basil - 1 cup Spinach",
        )
        assertEquals(Nutrition(calories = 502, proteinGrams = 49.0, carbsGrams = 45.0, fatGrams = 13.0), r.nutrition)
        assertEquals(4, r.servings)
        assertEquals(listOf("700g Cubed Chicken Breast", "2 tsp Dried Basil", "1 cup Spinach"), r.ingredients.map { it.raw })
    }

    @Test fun runOnListWithBareCountsAndExtraUnits() {
        val r = parse(
            "You’d never know this sauce was made in the oven!🍝 Recipe- 1 whole garlic bulb 32oz cherry tomatoes 1 shallot " +
                "1 tsp oregano 3 tbsp olive oil 1 pound spaghetti 1 bag rigatoni 1 packet of onion soup mix #pasta",
        )
        assertEquals(
            listOf(
                "1 whole garlic bulb", "32oz cherry tomatoes", "1 shallot", "1 tsp oregano", "3 tbsp olive oil", "1 pound spaghetti",
                "1 bag rigatoni", "1 packet of onion soup mix",
            ),
            r.ingredients.map { it.raw },
        )
    }

    @Test fun chattyFirstLineGivesWayToDishNameAndShortItemsStay() {
        val r = parse(
            "This soup was super easy to make and it has already been requested that I remake it.  Creamy chicken and rice soup:  " +
                "198g diced celery 1 tbsp minced garlic  Salt and pepper 1 lb ground chicken  Spray oil  In a pot on medium heat, " +
                "sautee the celery for 4 to 5 minutes.  Makes 4 servings  #soup",
        )
        assertEquals("Creamy chicken and rice soup", r.title)
        assertEquals(
            listOf("198g diced celery", "1 tbsp minced garlic", "Salt and pepper", "1 lb ground chicken", "Spray oil"),
            r.ingredients.map { it.raw },
        )
        assertEquals(listOf("In a pot on medium heat, sautee the celery for 4 to 5 minutes."), r.steps)
        assertEquals(4, r.servings)
    }

    @Test fun capsGroupHeadingsAndLongItemLines() {
        val r = parse(
            "Forgot to mention garlic. Lots and lots of garlic!!! Filipino Chicken Adobo   CHICKEN AND MARINADE 750g / 1.5 lb " +
                "chicken thigh fillets , boneless and skinless (5 - 6 pieces) (do not sub breast) 1/3 cup + 2 tbsp white vinegar " +
                "4 bay leaves, fresh, or 3 dried FOR COOKING: 2 tbsp oil , separated (vegetable, canola or peanut) " +
                "1. Mix Chicken and Marinade, set aside 20 min. 2. Heat 1 tbsp oil in a skillet. #adobo",
        )
        assertEquals("Forgot to mention garlic", r.title)
        assertEquals(
            listOf(
                "750g / 1.5 lb chicken thigh fillets , boneless and skinless (5 - 6 pieces) (do not sub breast)",
                "1/3 cup + 2 tbsp white vinegar",
                "4 bay leaves, fresh, or 3 dried",
                "2 tbsp oil , separated (vegetable, canola or peanut)",
            ),
            r.ingredients.map { it.raw },
        )
        assertEquals(listOf("Mix Chicken and Marinade, set aside 20 min.", "Heat 1 tbsp oil in a skillet."), r.steps)
    }

    @Test fun multipackAmounts() {
        val cans = IngredientParser.parse("4 x 400g cans chopped tomatoes")
        assertEquals(4.0, cans.quantity!!, 0.0)
        assertEquals("can", cans.unit)
        assertEquals("chopped tomatoes (400g)", cans.name)
        assertEquals("1/2 a cup of ketchup".let(IngredientParser::parse).quantity!!, 0.5, 0.0)
        assertEquals("cup", IngredientParser.parse("1/2 a cup of ketchup").unit)
    }

    @Test fun titlesLoseEmojiChatAndExtraSentences() {
        assertEquals("Crock Pot Honey Garlic Chicken", TextRecipeParser.cleanTitle("Crock Pot Honey Garlic Chicken 🍯🧄🍗this recipe is in my cookbook"))
        assertEquals("Chewy oatmeal cookies", TextRecipeParser.cleanTitle("chewy oatmeal cookies!"))
        assertEquals("High Protein Meal Prep", TextRecipeParser.cleanTitle("High Protein Meal Prep! Only 502 Calories"))
        assertEquals("Three Ingredient Pasta Sauce", TextRecipeParser.cleanTitle("🍝 Three Ingredient Pasta Sauce 🍝 Recipe below ⬇️"))
    }

    @Test fun replyPrefixDividersAndOrdinals() {
        val text = CaptionText.reflow("Reply to @someone  tsuyu is a Japanese soup base. I keep a bottle on hand for everything I make at home.")
        assertTrue(text.startsWith("tsuyu"))
        val r = parse(
            "Looking for an easy dessert? Look no further. Recipe ⬇️⬇️ 1st layer: crushed Oreos mixed with 1 stick melted butter. " +
                "Stick in freezer to chill. 2nd layer: mix together 1 cup of cream cheese. ————— Enjoy!",
        )
        assertTrue(r.ingredients.none { it.raw.startsWith("1st") || it.raw.startsWith("st ") })
        assertTrue(r.steps.any { it.startsWith("1st layer: crushed Oreos mixed with 1 stick melted butter.") })
    }

    @Test fun oneParagraphMethodBecomesSentenceSteps() {
        val steps = CaptionText.splitParagraphSteps(
            listOf("Add the tortellini to a dish. Pour the soups over. Add 1 tbsp. butter and cover. Bake at 375 for 20 minutes. Enjoy!!"),
        )
        assertEquals(
            listOf("Add the tortellini to a dish.", "Pour the soups over.", "Add 1 tbsp. butter and cover.", "Bake at 375 for 20 minutes.", "Enjoy!!"),
            steps,
        )
        // Short methods stay as written.
        assertEquals(listOf("Mix. Bake."), CaptionText.splitParagraphSteps(listOf("Mix. Bake.")))
    }

    @Test fun videoWithNoRecipeInCaptionStillOpensForReview() = kotlinx.coroutines.runBlocking {
        val item = org.json.JSONObject()
            .put("id", "1")
            .put("desc", "Crockpot Chicken Pot Pie!! Super easy dump & go dinner!! 😋🔥 #easyrecipe #crockpotrecipes")
            .put("author", org.json.JSONObject().put("uniqueId", "someone"))
            .put("video", org.json.JSONObject().put("cover", "https://p16.tiktokcdn.com/cover.image"))
        val data = org.json.JSONObject().put(
            "__DEFAULT_SCOPE__",
            org.json.JSONObject().put("webapp.reflow.video.detail", org.json.JSONObject().put("itemInfo", org.json.JSONObject().put("itemStruct", item))),
        )
        val html = """<html><head><script id="__UNIVERSAL_DATA_FOR_REHYDRATION__" type="application/json">$data</script></head></html>"""

        val r = RecipeLinkImporter().fromPage(html, "https://www.tiktok.com/@someone/video/1").getOrThrow()

        assertEquals("Crockpot Chicken Pot Pie", r.title)
        assertEquals("https://p16.tiktokcdn.com/cover.image", r.imageUrl)
        assertEquals("https://www.tiktok.com/@someone/video/1", r.sourceUrl)
        assertTrue(r.ingredients.isEmpty() && r.steps.isEmpty())
    }

    @Test fun capitalisedFoodGluedToALowercaseItem() {
        val r = parse(
            "Crock Pot Honey Garlic Chicken Ingredients: 1/3 cup of honey 1/2 teaspoon of oregano Sesame seeds (as much as you like)" +
                "  700g Cubed Chicken Breast  #crockpot",
        )
        assertEquals(
            listOf("1/3 cup of honey", "1/2 teaspoon of oregano", "Sesame seeds (as much as you like)", "700g Cubed Chicken Breast"),
            r.ingredients.map { it.raw },
        )
    }

    @Test fun andAHalfAmounts() {
        val packs = IngredientParser.parse("1 and half packs of Marie biscuits")
        assertEquals(1.5, packs.quantity!!, 0.0)
        assertEquals("package", packs.unit)
        assertEquals(2.5, IngredientParser.parse("2 and a half cups milk").quantity!!, 0.0)
        val r = parse("Layered dessert  2-3 cups custard 1 and half packs of Marie biscuits  Layer the biscuits, then add custard mixture.")
        assertEquals(listOf("2-3 cups custard", "1 and half packs of Marie biscuits"), r.ingredients.map { it.raw })
    }

    @Test fun lowercaseMethodGluedToLastIngredient() {
        val r = parse(
            "chewy oatmeal cookies! 1/2 cup (113g) unsalted butter 1 egg 1 cup (170g) chocolate chips cream together the butter " +
                "and sugars. then mix in the egg and vanilla. #cookies",
        )
        assertEquals(listOf("1/2 cup (113g) unsalted butter", "1 egg", "1 cup (170g) chocolate chips"), r.ingredients.map { it.raw })
        assertTrue(r.steps.first().startsWith("Cream together the butter and sugars."))
    }

    @Test fun dishNameListsAreNotProseIngredients() {
        assertEquals(
            emptyList<String>(),
            ProseIngredients.find("Crispy Chicken Caesar Sandwiches Black Pepper Beef Noodles Korean Chicken Bao are on the menu."),
        )
        assertEquals(listOf("1/3 cup soy sauce"), ProseIngredients.find("Stir in 1/3 cup soy sauce."))
    }
}
