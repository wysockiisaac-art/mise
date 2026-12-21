package app.mise.domain

import app.mise.domain.CookingMethod.AIR_FRYER
import app.mise.domain.CookingMethod.GRILL
import app.mise.domain.CookingMethod.OVEN
import app.mise.domain.CookingMethod.PRESSURE_COOKER
import app.mise.domain.CookingMethod.SLOW_COOKER
import app.mise.domain.CookingMethod.STOVETOP
import org.junit.Assert.assertEquals
import org.junit.Test

class CookingMethodsTest {
    private fun detect(title: String, vararg steps: String, tags: String = "") =
        CookingMethods.detect(title, tags, steps.toList())

    @Test fun airFryerRecipeIsNotAlsoOvenOrStove() {
        assertEquals(
            setOf(AIR_FRYER),
            detect(
                "Crispy wings",
                "Preheat the air fryer to 400°F.",
                "Toss the wings with baking powder and salt.",
                "Air fry for 20 minutes, flipping halfway, until they bake up crisp.",
            ),
        )
        assertEquals(setOf(AIR_FRYER), detect("Airfryer salmon bites", "Cook 8 minutes at 390."))
    }

    @Test fun crockpotAndSlowCooker() {
        assertEquals(setOf(SLOW_COOKER), detect("Crockpot chili", "Add everything and cook on low 8 hours. Simmer uncovered to thicken."))
        assertEquals(setOf(SLOW_COOKER), detect("Pulled pork", "Put the pork in the slow-cooker with the sauce."))
        assertEquals(setOf(SLOW_COOKER), detect("Crock-Pot queso", "Stir every 30 minutes."))
    }

    @Test fun slowCookerRecipeThatBrownsMeatInASkilletIsAlsoStovetop() {
        assertEquals(
            setOf(SLOW_COOKER, STOVETOP),
            detect("Beef stew", "Brown the beef in a skillet over medium-high heat.", "Move to the slow cooker; cook on high 4 hours."),
        )
    }

    @Test fun instantPot() {
        assertEquals(
            setOf(PRESSURE_COOKER),
            detect("Butter chicken", "Press Sauté and cook the onions.", "Cook on high pressure for 8 minutes, then natural release."),
        )
        assertEquals(setOf(PRESSURE_COOKER), detect("Instapot rice", "Add rice and water."))
    }

    @Test fun ovenFromBakeRoastOrTheWordOven() {
        assertEquals(setOf(OVEN), detect("Banana bread", "Preheat oven to 350°F.", "Mix in the baking soda.", "Bake 55 minutes."))
        assertEquals(setOf(OVEN), detect("Sheet pan vegetables", "Roast at 425°F for 25 minutes."))
        assertEquals(setOf(OVEN), detect("Nachos", "Broil until the cheese melts."))
    }

    @Test fun stovetop() {
        assertEquals(setOf(STOVETOP), detect("Pad thai", "Heat oil in a wok.", "Stir-fry the noodles."))
        assertEquals(setOf(STOVETOP), detect("Tomato sauce", "Bring to a boil, then simmer 20 minutes."))
        assertEquals(setOf(STOVETOP), detect("Pancakes", "Cook on a griddle over medium heat."))
    }

    @Test fun ovenAndStovetopTogether() {
        assertEquals(
            setOf(OVEN, STOVETOP),
            detect("Brownies", "Melt the butter in a saucepan.", "Pour into the pan and bake 25 minutes."),
        )
    }

    @Test fun dutchOvenIsStovetopUnlessItGoesInTheOven() {
        assertEquals(setOf(STOVETOP), detect("Chicken soup", "Heat oil in a Dutch oven."))
        assertEquals(setOf(OVEN, STOVETOP), detect("Braised short ribs", "Sear in a Dutch oven, cover and move to the oven."))
    }

    @Test fun grillButNotGrilledCheeseOrBbqSauce() {
        assertEquals(setOf(GRILL), detect("Burgers", "Grill 4 minutes a side."))
        assertEquals(setOf(STOVETOP), detect("Grilled cheese", "Cook in a skillet until golden."))
        assertEquals(setOf(OVEN), detect("Chicken", "Brush with BBQ sauce and bake 30 minutes."))
        assertEquals(setOf(STOVETOP), detect("Steak", "Heat a grill pan until smoking."))
    }

    @Test fun roastedRedPeppersFromAJarAreNotOven() {
        assertEquals(emptySet<CookingMethod>(), detect("Pasta salad", "Toss the pasta with the roasted red peppers."))
    }

    @Test fun tagsCount() {
        assertEquals(setOf(AIR_FRYER), detect("Tofu", "Cook until crisp.", tags = "Dinner, Air Fryer"))
        assertEquals(setOf(SLOW_COOKER), detect("Soup", "Add everything.", tags = "Crockpot"))
        assertEquals(setOf(GRILL), detect("Kebabs", "Thread onto skewers.", tags = "Grilling"))
    }

    @Test fun nothingToGoOn() {
        assertEquals(emptySet<CookingMethod>(), detect("Overnight oats", "Stir everything together and chill overnight."))
    }
}
