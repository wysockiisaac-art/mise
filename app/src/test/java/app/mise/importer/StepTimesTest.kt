package app.mise.importer

import app.mise.data.RecipeSource
import org.jsoup.Jsoup
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** Cooking times from imports that gave none, using steps from real imported recipes. */
class StepTimesTest {

    private fun recipe(steps: List<String>, prep: Int? = null, cook: Int? = null, total: Int? = null) = ImportedRecipe(
        title = "Test", sourceUrl = null, imageUrl = null, servings = null,
        prepMinutes = prep, cookMinutes = cook, totalMinutes = total,
        ingredients = emptyList(), steps = steps, tags = emptyList(), source = RecipeSource.VIDEO,
    )

    @Test fun addsUpBakingTimesInACaption() {
        val filled = StepTimes.fill(
            recipe(
                listOf(
                    "Add the frozen tortellini to a sprayed casserole dish.",
                    "Bake at 375 for 20 minutes.",
                    "Remove the foil and stir.",
                    "Cook for another 20 minutes or until the tortellini is tender.",
                    "Top it with the shredded Gruyere cheese and put it back in the oven for 10 minutes so the cheese melts.",
                ),
            ),
        )
        assertEquals(50, filled.cookMinutes)
        assertEquals(50, filled.totalMinutes)
    }

    @Test fun slowCookerTakesTheFirstSettingAndTheLongerEndOfARange() {
        val filled = StepTimes.fill(
            recipe(
                listOf(
                    "Pour the onion and gravy mixture over chuck roast in the crock pot and let cook on low for 6-8 hours.",
                    "Build sandwiches and pop in the oven for just a few minutes to melt the cheese.",
                ),
            ),
        )
        assertEquals(480, filled.cookMinutes)
    }

    @Test fun skipsTheOtherWayToCookIt() {
        val (active, _) = StepTimes.estimate(
            listOf(
                "Cook on LOW for 6–7 hours or HIGH for 3–4 hours, until the potatoes are tender.",
                "About 30 minutes before serving, puree potatoes with an immersion blender.",
                "Cook another 20–30 minutes on LOW.",
            ),
        )
        assertEquals(7 * 60 + 30, active)
    }

    @Test fun restingCountsTowardTheTotalOnly() {
        val filled = StepTimes.fill(
            recipe(
                listOf(
                    "Place dogs onto a warming rack and allow to smoke for 1hr",
                    "Throw in butter, brown sugar, and bbq sauce, then back into the smoker for 15-20 mins.",
                    "Mix around once and place back onto the smoker for another 30-45 mins, or until you're happy with the tacking",
                    "Remove and let sit for about 10 minutes. Enjoy!",
                ),
                prep = 10,
            ),
        )
        assertEquals(125, filled.cookMinutes)
        assertEquals(10 + 125 + 10, filled.totalMinutes)
    }

    @Test fun secondsRoundUpToAMinute() {
        val (active, _) = StepTimes.estimate(listOf("Add the rest of your ingredients and microwave for 90-120 seconds, stirring halfway through."))
        assertEquals(2, active)
    }

    @Test fun decimalsAndHourMinuteCombos() {
        assertEquals(150 to 0, StepTimes.estimate(listOf("Cover and cook on HIGH for 2.5 hours.")))
        assertEquals(90 to 0, StepTimes.estimate(listOf("Roast for 1 hour and 30 minutes.")))
        assertEquals(60 to 0, StepTimes.estimate(listOf("Simmer for an hour.")))
    }

    @Test fun ignoresTimesThatArentHowLong() {
        assertEquals(
            0 to 0,
            StepTimes.estimate(
                listOf(
                    "Stir every 10 minutes.",
                    "This 10-minute sauce goes with everything.",
                    "A 30 minute meal the whole family loves.",
                ),
            ),
        )
    }

    @Test fun coolingBeforeSlicingIsStillAWait() {
        assertEquals(25 to 10, StepTimes.estimate(listOf("Bake 20–25 minutes, until the center is set.", "Cool 10 minutes before slicing.")))
    }

    @Test fun leavesTimesTheSourceGaveAlone() {
        val given = recipe(listOf("Bake for 20 minutes."), prep = 5, cook = 8)
        assertEquals(given, StepTimes.fill(given))
        val noTimes = recipe(listOf("Mix everything and serve."))
        assertNull(StepTimes.fill(noTimes).cookMinutes)
    }

    @Test fun kitchnPageWithNoTimesGetsThemFromTheMethod() {
        // The Kitchn's data says totalTime "PT0S" and nothing else.
        val doc = Jsoup.parse(
            """
            <html><head><script type="application/ld+json">
            {"@type":"Recipe","name":"Sweet Potato Pancakes","totalTime":"PT0S","recipeIngredient":["1 sweet potato","2 eggs"],
             "recipeInstructions":[{"@type":"HowToStep","text":"Add 1/4 cup of the batter and cook for 3 minutes."},
                                   {"@type":"HowToStep","text":"Flip and cook for an additional 3 minutes on the second side."}]}
            </script></head><body></body></html>
            """.trimIndent(),
            "https://www.thekitchn.com/sweet-potato-pancakes",
        )
        val parsed = StepTimes.fill(JsonLdRecipeParser.parse(doc)!!)
        assertEquals(6, parsed.cookMinutes)
    }
}
