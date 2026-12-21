package app.mise.importer

import app.mise.data.RecipeSource
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Second round of real TikTok caption layouts (improvements 34–61 in tiktok-import-log.md). */
class TikTokCaptionRound2Test {

    private fun parse(caption: String) = TextRecipeParser.parse(CaptionText.reflow(caption), RecipeSource.VIDEO)!!

    @Test fun prepAndCookTimes() {
        val labelled = parse(
            "Garlic Butter Prawns 🦐 (shrimp)  Serves: 4 Prep time: 5 mins Cook time: 20 mins Ingredients 1kg raw prawns 120g butter " +
                "Method Cook the prawns in the butter for 3 minutes.",
        )
        assertEquals(5, labelled.prepMinutes)
        assertEquals(20, labelled.cookMinutes)
        assertEquals(25, labelled.totalMinutes)
        assertEquals(4, labelled.servings)
        val inline = parse(
            "Turos Csusza:▪️12 oz. Egg Noodles▪️1 lb. Bacon▪️ . 1️⃣ Boil the noodles 2️⃣ Cook the bacon . " +
                "⏲5 minute prep time + 15 minute cook time . Recipe serves 4 people .",
        )
        assertEquals(5, inline.prepMinutes)
        assertEquals(15, inline.cookMinutes)
        assertEquals(4, inline.servings)
        assertEquals(listOf("Boil the noodles", "Cook the bacon"), inline.steps)
    }

    @Test fun hashtagsBecomeTagsWithoutTikTokOnes() {
        assertEquals(
            listOf("airfryer", "steak", "dinnerideas"),
            CaptionText.tags("Steak bites #airfryer #steak #fyp #foodtok #viral #DinnerIdeas #recipe #creatorsearchinsights"),
        )
    }

    @Test fun keycapStepNumbersAndLabelledDishName() {
        val r = parse(
            "The look on his face when he sees the surprise 😆❤️ . Turos Csusza:▪️12 oz. Extra Wide Egg Noodles▪️1 lb. Bacon" +
                "▪️Sour Cream, for serving▪️ . 1️⃣ Bring a pot of water to a boil 2️⃣ Cut the bacon into pieces 3️⃣ Boil the noodles",
        )
        assertEquals("Turos Csusza", r.title)
        assertEquals(listOf("12 oz. Extra Wide Egg Noodles", "1 lb. Bacon", "Sour Cream, for serving"), r.ingredients.map { it.raw })
        assertEquals(listOf("Bring a pot of water to a boil", "Cut the bacon into pieces", "Boil the noodles"), r.steps)
    }

    @Test fun dishNameRepeatedFromTheFirstLineAndServesSplitOff() {
        val r = parse(
            "creamy vegetable soup thats perfect for the fall! 🫶  Creamy Vegetable Soup Serves 4  Ingredients 6 roma tomatoes, halved " +
                "2 tbsp olive oil Salt & pepper 1 cup milk  #soup",
        )
        assertEquals("Creamy Vegetable Soup", r.title)
        assertEquals(4, r.servings)
        assertTrue(r.steps.none { it.contains("Serves") })
        assertEquals(listOf("6 roma tomatoes, halved", "2 tbsp olive oil", "Salt & pepper", "1 cup milk"), r.ingredients.map { it.raw })
    }

    @Test fun capitalisedGroupHeadingsBeforeAmounts() {
        val r = parse(
            "The Best Lamb Recipe 👇 Recipe: Servings: 4 People Prep: 15 minutes Cook: 10 minutes Lamb: 8-10 Lamb Chops " +
                "2 tbsp Cowboy Butter Canola Oil, as needed Mint Chimichurri: ½ cup Fresh Mint, chopped ¼ cup Red Wine Vinegar " +
                "Instructions: Preheat your oven to 400F.",
        )
        assertEquals(15, r.prepMinutes)
        assertEquals(10, r.cookMinutes)
        assertEquals(
            listOf("8-10 Lamb Chops", "2 tbsp Cowboy Butter Canola Oil, as needed", "½ cup Fresh Mint, chopped", "¼ cup Red Wine Vinegar"),
            r.ingredients.map { it.raw },
        )
    }

    @Test fun nameColonAmountAndHeresWhatYouNeed() {
        val r = parse(
            "My Easy Summer Salad Dressing Recipe 🥗🦋 Brighten up your salads!  Here’s what you need: \t•\tOlive Oil: 1/3 cup " +
                "\t•\tApple Cider Vinegar: 1/4 cup \t•\tLemon Juice: 2 tbsp",
        )
        assertEquals("My Easy Summer Salad Dressing Recipe", r.title)
        assertEquals(listOf("1/3 cup Olive Oil", "1/4 cup Apple Cider Vinegar", "2 tbsp Lemon Juice"), r.ingredients.map { it.raw })
        assertEquals("cup", r.ingredients[0].unit)
    }

    @Test fun nameDashAmountListsAndHashtagInsideASentence() {
        val r = parse(
            "Easy 3 ingredients dessert recipe in the air fryer.  This quick and easy #nutella tarts takes just 5 minutes. . " +
                "Ingredients: Nutella - 1 Tbsp Cream Cheese - 1 Tbsp Egg - 1 Chopped Nuts for garnish Mini Tarts - 5/6 . " +
                "1️⃣ Mix together Nutella and cream cheese. 2️⃣ Pour into the tart shells.",
        )
        assertEquals(
            listOf("1 Tbsp Nutella", "1 Tbsp Cream Cheese", "1 Egg", "Chopped Nuts for garnish", "5/6 Mini Tarts"),
            r.ingredients.map { it.raw },
        )
        assertTrue(CaptionText.reflow("This quick and easy #nutella tarts takes just 5 minutes to bake in the oven and it is very tasty.").contains("easy nutella tarts"))
    }

    @Test fun heresHowOpensTheList() {
        val r = parse(
            "Lasagna Soup ❤️‍🔥 She’s finally here and she’s just as delicious as I remember. Here’s how to make it: 1 yellow onion, diced  " +
                "2-3 T tomato paste Salt and pepper to taste 1 t dried basil 1. In a pot, heat olive oil. 2. Add the garlic.",
        )
        assertEquals("Lasagna Soup", r.title)
        assertEquals(
            listOf("1 yellow onion, diced", "2-3 T tomato paste", "Salt and pepper to taste", "1 t dried basil"),
            r.ingredients.map { it.raw },
        )
        assertEquals(listOf("In a pot, heat olive oil.", "Add the garlic."), r.steps)
    }

    @Test fun replyingToParenthesisedHeadingsAndCookingDirections() {
        val r = parse(
            "Replying to @Amie   Easy Slow Cooker Chicken Lettuce Wraps 😋  FULL RECIPE ⬇️  INGREDIENTS: 2 lbs ground chicken  " +
                "Sauce (Blend Together):  1 tbsp garlic powder  For Serving:  1 head boston lettuce Cooking Directions: " +
                "Step 1: Add chicken to the slow cooker.  Step 2: Cook on low 4-6 hours.",
        )
        assertEquals("Easy Slow Cooker Chicken Lettuce Wraps", r.title)
        assertEquals(listOf("2 lbs ground chicken", "1 tbsp garlic powder", "1 head boston lettuce"), r.ingredients.map { it.raw })
        assertEquals(listOf("Add chicken to the slow cooker.", "Cook on low 4-6 hours."), r.steps)
    }

    @Test fun itemsEndAfterToServe() {
        val r = parse(
            "Garlic Butter Prawns  Ingredients 120g butter ½ bunch flat leaf parsley Juice of 1 lemon, plus wedges to serve " +
                "Jasmine rice, to serve Method Cook the prawns.",
        )
        assertEquals(
            listOf("120g butter", "½ bunch flat leaf parsley", "Juice of 1 lemon, plus wedges to serve", "Jasmine rice, to serve"),
            r.ingredients.map { it.raw },
        )
    }

    @Test fun shortCaptionKeepsItsMethod() {
        val r = parse("Well done air fried steak. 400 degrees F for 10 minutes, flip, 10 min 400 degrees. #steak #airfrysteak #airfry")
        assertEquals("Well done air fried steak", r.title)
        assertEquals(listOf("400 degrees F for 10 minutes, flip, 10 min 400 degrees."), r.steps)
    }

    @Test fun itemsWithNoNumber() {
        val r = parse(
            "Your new go-to salad dressing 🤤  For the dressing: 6 tbsp Greek yogurt 3 tbsp olive oil  Juice of half a lemon " +
                "1 minced garlic clove Pinch of salt Handful of parsley, coriander and basil. -Put everything into a food processor and blitz. " +
                "-I used baby gem lettuce in my salad.",
        )
        assertEquals("Your new go-to salad dressing", r.title)
        assertEquals(
            listOf(
                "6 tbsp Greek yogurt", "3 tbsp olive oil", "Juice of half a lemon", "1 minced garlic clove", "Pinch of salt",
                "Handful of parsley, coriander and basil",
            ),
            r.ingredients.map { it.raw },
        )
        assertEquals("Put everything into a food processor and blitz.", r.steps.first())
    }

    @Test fun ingredientsBelowAndRecipeLinksAreNotHeadings() {
        val r = parse(
            "This easy tomato soup is shockingly simple!🍅Ingredients below!  Recipe is linked in our bio  4 tablespoons unsalted butter " +
                "1/2 large onion, cut into large wedges 1 (28-ounce) can tomatoes  #soup  Recipe-  https://www.example.com/tomato-soup/",
        )
        assertEquals(
            listOf("4 tablespoons unsalted butter", "1/2 large onion, cut into large wedges", "1 (28-ounce) can tomatoes"),
            r.ingredients.map { it.raw },
        )
        assertTrue(r.steps.isEmpty())
    }

    @Test fun repeatedStepNumbersStillSplit() {
        val text = CaptionText.reflow(
            "Lasagna Soup Ingredients 1 onion 1. Heat the oil. 2. Add the onion. 3. Add the broth. 4. Simmer. " +
                "5. Stir in cream. 6. Serve. 7. Top with ricotta. 6. Once the noodles are done, add the basil. 7. Enjoy!",
        )
        assertTrue(text.lines().contains("6. Once the noodles are done, add the basil."))
    }

    @Test fun singularHeadingCreditsAndAmountsBeforeBrackets() {
        val r = parse(
            "This soup is so good, it’s guaranteed to spark compliments (and maybe even a proposal). 😉 Ingredient: " +
                "1 tablespoon oil from the jar 1 ½ cups chopped yellow onion 2 (32-ounce) packages chicken broth " +
                "1 ½ ounces Parmesan cheese, finely shredded 👩‍🍳: @guacmylife #soup",
        )
        assertEquals(
            listOf(
                "1 tablespoon oil from the jar", "1 ½ cups chopped yellow onion", "2 (32-ounce) packages chicken broth",
                "1 ½ ounces Parmesan cheese, finely shredded",
            ),
            r.ingredients.map { it.raw },
        )
        assertEquals("This soup is so good, it’s guaranteed to spark compliments", r.title)
    }

    @Test fun spanishHeadingsUnitsAndSentenceItems() {
        val r = parse(
            "Mi Papa Nunca Me Compro Ingredientes: 1 Taza de Maiz Pisingallo 1 Chorrito de Aceite 1 Cucharada de Manteca " +
                "Pizca de Sal 1 Cucharadita de Bicarbonato #receta",
        )
        assertEquals(
            listOf("1 Taza de Maiz Pisingallo", "1 Chorrito de Aceite", "1 Cucharada de Manteca", "Pizca de Sal", "1 Cucharadita de Bicarbonato"),
            r.ingredients.map { it.raw },
        )
        assertEquals(listOf("cup", "splash", "tbsp", null, "tsp"), r.ingredients.map { it.unit })
        assertEquals("Maiz Pisingallo", r.ingredients[0].name)

        val sentences = parse(
            "Vas a querer una detras de otra 😋 son un vicio 👌. 2 Buenas cebolla. 4 dientes de ajo. 80g Harina de garbanzos. " +
                "Sal. Para la salsa. 200g Mayonesa. 3 ramas de cilantro.",
        )
        assertEquals(
            listOf("2 Buenas cebolla", "4 dientes de ajo", "80g Harina de garbanzos", "Sal", "200g Mayonesa", "3 ramas de cilantro"),
            sentences.ingredients.map { it.raw },
        )
    }

    @Test fun wordFractionsAndMakesSeveralServings() {
        assertEquals(0.25, IngredientParser.parse("quarter teaspoon oregano").quantity!!, 1e-9)
        assertEquals(0.125, IngredientParser.parse("Eighth of a teaspoon black pepper").quantity!!, 1e-9)
        assertEquals("tsp", IngredientParser.parse("Eighth of a teaspoon black pepper").unit)
        val r = parse(
            "Salad Dressing Recipe 👇🏻  1 cup mayo 3 tablespoons lemon juice  Half a teaspoon salt  quarter teaspoon oregano " +
                "Eighth of a teaspoon black pepper 2 1/2 tbsp nutritional yeast Makes several servings.  #healthyrecipes",
        )
        assertEquals(
            listOf(
                "1 cup mayo", "3 tablespoons lemon juice", "Half a teaspoon salt", "quarter teaspoon oregano",
                "Eighth of a teaspoon black pepper", "2 1/2 tbsp nutritional yeast",
            ),
            r.ingredients.map { it.raw },
        )
    }

    @Test fun partsAndAmountsAfterEmoji() {
        val r = parse(
            "Here is a simple yet so delicious salad dressing recipe for you to try😋 1 part EVOO 1 part fresh lemon juice " +
                "1 tsp dijon mustard  A pinch of salt & black pepper Add all ingredients to a jar and shake it up. #saladdressing",
        )
        assertEquals(
            listOf("1 part EVOO", "1 part fresh lemon juice", "1 tsp dijon mustard", "A pinch of salt & black pepper"),
            r.ingredients.map { it.raw },
        )
        assertEquals("part", r.ingredients[0].unit)
        assertEquals(listOf("Add all ingredients to a jar and shake it up."), r.steps)
    }

    @Test fun seoTrailerRemoved() {
        val r = parse(
            "Steal my balsamic dressing recipe:  Ingredients: - 1/4 cup balsamic vinegar - 1 teaspoon honey Instructions: " +
                "1. Whisk together the vinegar and honey. 2. Serve over salad. #saladrecipe  How to make homemade salad dressing  Recipes on TikTok",
        )
        assertEquals(listOf("Whisk together the vinegar and honey.", "Serve over salad."), r.steps)
    }

    @Test fun capitalisedHeadingAfterIngredientNameStaysWhole() {
        val text = CaptionText.reflow(
            "Filipino Pork Adobo  1 kg pork shoulder 5 bay leaves, preferably fresh  OPTIONAL PINEAPPLE: 6 pineapple rings " +
                "SERVING: 1 green onion, finely sliced",
        )
        assertTrue(text.lines().contains("OPTIONAL PINEAPPLE:"))
    }
}
