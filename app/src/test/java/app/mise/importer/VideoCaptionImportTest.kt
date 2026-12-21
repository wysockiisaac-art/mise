package app.mise.importer

import app.mise.data.RecipeSource
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class VideoCaptionImportTest {

    // A real TikTok caption, as the page delivers it: line breaks flattened into spaces.
    private val caption =
        "Easy Crockpot Macaroni & Cheese🔥  Recipe  16 oz of elbow macaroni noodles  3 cups of whole milk " +
            "2 cup shredded cheddar cheese 2 cup shredded Colby Jack cheese 1 cup shredded Parmesan cheese  8 oz cream cheese " +
            "1/2 tsp each of salt and pepper 1 tsp each of paprika, garlic powder, and dry mustard 1 cup of sour cream " +
            "Instructions Boil macaroni for about 3 minutes and drain. This won’t fully cook the pasta.  In a crock pot " +
            "combine macaroni, milk, cheddar cheese, Colby Jack cheese, Parmesan cheese, cream cheese, salt, pepper, garlic " +
            "powder, dry mustard and paprika.  Stir everything together and cook on low for at least an hour (I stir a few " +
            "times during this hour).  Stir in 1 cup of sour cream and cook for at least another 30 minutes.  Enjoy!  " +
            "#dinner #dinnerideas #recipe#macaroniandcheese #crockpotrecipe "

    @Test fun readsATikTokCaptionFromThePageData() = runBlocking {
        val data = JSONObject().put(
            "__DEFAULT_SCOPE__",
            JSONObject().put(
                "webapp.reflow.video.detail",
                JSONObject().put(
                    "itemInfo",
                    JSONObject().put(
                        "itemStruct",
                        JSONObject()
                            .put("id", "7313938354305813802")
                            .put("desc", caption)
                            .put("author", JSONObject().put("uniqueId", "someone"))
                            .put("video", JSONObject().put("cover", "https://p16-common-sign.tiktokcdn-us.com/cover.image?x-expires=1"))
                            .put("challenges", org.json.JSONArray().put(JSONObject().put("desc", "Show us your perfect #Recipe."))),
                    ),
                ),
            ),
        )
        val html = """
            <html><head><title>TikTok - Make Your Day</title>
            <script id="__UNIVERSAL_DATA_FOR_REHYDRATION__" type="application/json">$data</script>
            </head><body></body></html>
        """.trimIndent()

        val recipe = RecipeLinkImporter()
            .fromPage(html, "https://www.tiktok.com/@someone/video/7313938354305813802")
            .getOrThrow()

        assertEquals(RecipeSource.VIDEO, recipe.source)
        assertEquals("Easy Crockpot Macaroni & Cheese", recipe.title)
        assertEquals("https://p16-common-sign.tiktokcdn-us.com/cover.image?x-expires=1", recipe.imageUrl)
        assertEquals(
            listOf(
                "16 oz of elbow macaroni noodles",
                "3 cups of whole milk",
                "2 cup shredded cheddar cheese",
                "2 cup shredded Colby Jack cheese",
                "1 cup shredded Parmesan cheese",
                "8 oz cream cheese",
                "1/2 tsp each of salt and pepper",
                "1 tsp each of paprika, garlic powder, and dry mustard",
                "1 cup of sour cream",
            ),
            recipe.ingredients.map { it.raw },
        )
        assertEquals(5, recipe.steps.size)
        assertEquals("Boil macaroni for about 3 minutes and drain. This won’t fully cook the pasta.", recipe.steps[0])
        assertTrue(recipe.steps.none { it.contains('#') })
    }

    @Test fun proseCaptionWithNutritionLine() {
        // A real caption: " . " stands for blank lines, the method is prose, nutrition at the end.
        val prose = "Protein hot pocket recipe👇🏼🍕 . Take a low carb tortilla and spread some " +
            "crushed tomato sauce on there, add your turkey pepperoni, 2% cheese and Italian seasoning (I forgot to show in " +
            "video)  . and then fold it up like I did in the video and put in the toaster. Put on a low setting so that the " +
            "cheese melts. Depending on your toaster you may have to do this twice 🙏🏼 . Enjoy your hot " +
            "pockets! This is not something I’d necessarily eat everyday because a lot of the ingredients are processed but " +
            "it’s a great alternative if you’re watching your calories and still want a small treat here and there " +
            "🤝 . Per hot pocket: 270 calories 28g protein 14g carb 12g f@t #mealprep #protein #workout #gym "

        val recipe = TextRecipeParser.parse(CaptionText.reflow(prose), RecipeSource.VIDEO)!!

        assertEquals("Protein hot pocket recipe", recipe.title)
        assertEquals(emptyList<String>(), recipe.ingredients.map { it.raw })
        assertEquals(2, recipe.steps.size)
        assertTrue(recipe.steps[0].startsWith("Take a low carb tortilla"))
        assertTrue(recipe.steps[0].contains("and then fold it up"))
        assertTrue(recipe.steps[0].endsWith("do this twice 🙏🏼"))
        assertTrue(recipe.steps[1].startsWith("Enjoy your hot pockets!"))
        assertTrue(recipe.steps.none { it.contains("270 calories") || it.contains('#') })
        assertEquals(Nutrition(calories = 270, proteinGrams = 28.0, carbsGrams = 14.0, fatGrams = 12.0), recipe.nutrition)
    }

    @Test fun bulletedCaptionWithHeadingsAndPromo() {
        val caption = "HOT DOG BURNT ENDS • The best bite of BBQ on a budget, and you don’t even need to track the internal " +
            "temp. Big thanks to @Susie Bulloch for the inspiration on this recipe! 🔥 • Full recipe below ⬇️ • " +
            "INGREDIENTS: 16ct hot dogs (I used @Ball Park Brand beef) @Kinder's Seasonings and Sauces AP Seasoning + Gold " +
            "sauce 4T butter 1/4 C dark brown sugar Mustard (to bind seasoning) • INSTRUCTIONS: -Set smoker to 225°F -Score " +
            "hot dogs to maximize smoke coverage -Slather on mustard and season liberally -Place dogs onto a warming rack and " +
            "allow to smoke for 1hr -Cut dogs into thirds and place into a cast iron skillet -Throw in butter, brown sugar, and " +
            "bbq sauce, then back into the smoker for 15-20 mins.  -Mix around once and place back onto the smoker for another " +
            "30-45 mins, or until you’re happy with the tacking (tip: if you want them to tack up quicker, increase the " +
            "temperature to 300-350°F) -Remove and let sit for about 10 minutes. Enjoy! • Save this recipe for your next " +
            "cookout! I guarantee you you’ll get some compliments on the creativity. • Tools used: @HALO Products Group " +
            "PRIME550 pellet grill & foil fork 10” cast iron skillet • #bbq #hotdogs #burntends #bbqlovers #foodie"

        val recipe = TextRecipeParser.parse(CaptionText.reflow(caption), RecipeSource.VIDEO)!!

        assertEquals("Hot Dog Burnt Ends", recipe.title)
        assertEquals(
            listOf(
                "16ct hot dogs (I used Ball Park Brand beef)", "Kinder's Seasonings and Sauces AP Seasoning + Gold sauce",
                "4T butter",
                // Mustard is its own ingredient: a capitalised food after one that's complete.
                "1/4 C dark brown sugar",
                "Mustard (to bind seasoning)",
            ),
            recipe.ingredients.map { it.raw },
        )
        assertEquals(8, recipe.steps.size)
        assertEquals("Set smoker to 225°F", recipe.steps[0])
        assertEquals("Remove and let sit for about 10 minutes. Enjoy!", recipe.steps[7])
    }

    @Test fun captionThatOpensWithHowToMakeAndDashSteps() {
        val caption = "How to make: - Slice skirt steak,yellow & green onion, apple, and garlic - add to crock pot - pour in " +
            "Korean BBQ marinade - add 2 tbsp of sesame oil - add black pepper and paprika to taste. - mix all ingredients " +
            "together in crock pot - cook 6 hours on low or 3 on high - Serve with jasmine rice and brocolli. - sprinkle " +
            "sesame seeds! #koreanbbq #koreanbbqrecipe #bulgogi #crockpot "

        val recipe = TextRecipeParser.parse(CaptionText.reflow(caption), RecipeSource.VIDEO)!!

        assertEquals("", recipe.title)
        assertEquals(9, recipe.steps.size)
        assertEquals("Slice skirt steak,yellow & green onion, apple, and garlic", recipe.steps[0])
        assertEquals("Add to crock pot", recipe.steps[1])
        assertEquals("Sprinkle sesame seeds!", recipe.steps[8])
    }

    @Test fun dashedAmountsAndSubHeadings() {
        // A real caption: "- 1kg …" items, group labels glued to the item before, a flag before the title.
        val caption = "🇹🇭Crispy Pad Kra Pao  One of the easiest meals to whip up! INGREDIENTS: Crispy pork: - 1kg pork " +
            "belly (sliced lengthwise) - onion, garlic, bay leaves, peppercorns, salt Stir fry: - 1 onion, chopped - " +
            "Garlic, minced - 3 thai chillies, sliced  - 1 tbsp fish sauce - snake beans, chopped toppings: - Sunny side " +
            "up egg INSTRUCTIONS: - Boil pork belly for around 20-30mins. - Air fry pork at 175C for 40mins-1hr. " +
            "- Serve over hot rice and enjoy!! #thaifood "
        val recipe = TextRecipeParser.parse(CaptionText.reflow(caption), RecipeSource.VIDEO)!!

        assertEquals("Crispy Pad Kra Pao", recipe.title)
        assertEquals(
            listOf(
                "1kg pork belly (sliced lengthwise)",
                "onion, garlic, bay leaves, peppercorns, salt",
                "1 onion, chopped",
                "Garlic, minced",
                "3 thai chillies, sliced",
                "1 tbsp fish sauce",
                "snake beans, chopped",
                "Sunny side up egg",
            ),
            recipe.ingredients.map { it.raw },
        )
        assertEquals(
            listOf("Boil pork belly for around 20-30mins.", "Air fry pork at 175C for 40mins-1hr.", "Serve over hot rice and enjoy!!"),
            recipe.steps,
        )
    }

    @Test fun dashIngredientsAndRunOnNumberedSteps() {
        // A real caption: dashed ingredients, then "1) … 2) …" steps on one line.
        val caption = "Pumpkin pie dip!  -15oz can of pumpkin puree  -3.4oz box instant vanilla pudding mix  -2tsp cinnamon  " +
            "-1tsp pumpkin pie spice  -8oz cool whip thawed  1) Mix pumpkin, vanilla pudding mix and spices together " +
            "2) Fold in cool whip  3) Top with festive sprinkles  #pumpkinpie #pumpkindip #autumn "
        val recipe = TextRecipeParser.parse(CaptionText.reflow(caption), RecipeSource.VIDEO)!!

        assertEquals("Pumpkin pie dip", recipe.title)
        assertEquals(
            listOf(
                "15oz can of pumpkin puree",
                "3.4oz box instant vanilla pudding mix",
                "2tsp cinnamon",
                "1tsp pumpkin pie spice",
                "8oz cool whip thawed",
            ),
            recipe.ingredients.map { it.raw },
        )
        assertEquals(
            listOf("Mix pumpkin, vanilla pudding mix and spices together", "Fold in cool whip", "Top with festive sprinkles"),
            recipe.steps,
        )
    }

    @Test fun ingredientsNamedOnlyInTheMethod() {
        val method = "Take a low carb tortilla and spread some crushed tomato sauce on there, add your turkey pepperoni, " +
            "2% cheese and Italian seasoning (I forgot to show in video) and then fold it up like I did in the video and " +
            "put in the toaster. Put on a low setting so that the cheese melts."
        assertEquals(
            listOf("low carb tortilla", "crushed tomato sauce", "turkey pepperoni", "2% cheese", "Italian seasoning"),
            ProseIngredients.find(method),
        )
        assertEquals(
            listOf("onions", "butter", "salt", "pepper"),
            ProseIngredients.find("Fry onions in butter until golden. Season with salt and pepper."),
        )
    }

    @Test fun bulletsWithoutSpacesAndNoTitle() {
        // A real caption: "•" glued to each amount, no headings, no title line.
        val caption = "•1 lb frozen tortellini •1 can of french onion soup •1 can of beef consommé " +
            "•1/2 stick butter sliced •1 cup Gruyère cheese shredded  Add the frozen tortellini to a sprayed casserole " +
            "dish. Pour the soups over the tortellini. Add your sliced butter and cover with foil. Bake at 375 for 20 " +
            "minutes. Remove the foil and stir. And enjoy!! #frenchonionsoup #tortellini #dinnerideas "
        val recipe = TextRecipeParser.parse(CaptionText.reflow(caption), RecipeSource.VIDEO)!!

        assertEquals("", recipe.title)
        assertEquals(
            listOf(
                "1 lb frozen tortellini",
                "1 can of french onion soup",
                "1 can of beef consommé",
                "1/2 stick butter sliced",
                "1 cup Gruyère cheese shredded",
            ),
            recipe.ingredients.map { it.raw },
        )
        assertTrue(recipe.steps.first().startsWith("Add the frozen tortellini"))
        assertTrue(recipe.steps.none { it.contains('•') || it.contains('#') })
    }

    @Test fun leavesCaptionsThatKeepTheirLineBreaksAlone() {
        val text = "Pancakes\nIngredients\n2 cups flour 2 eggs\nMethod\nMix."
        assertEquals(text, CaptionText.reflow(text))
    }
}
