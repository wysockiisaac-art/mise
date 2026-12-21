package app.mise.domain

import app.mise.data.IngredientEntity
import app.mise.data.PantryItemEntity
import app.mise.data.RecipeEntity
import app.mise.data.RecipeWithDetails
import app.mise.importer.IngredientParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class UnitsTest {
    @Test fun convertsBetweenUnits() {
        assertEquals(3.0, Units.convert(1.0, "tbsp", "tsp")!!, 0.01)
        assertEquals(453.6, Units.convert(1.0, "lb", "g")!!, 0.1)
        assertNull(Units.convert(1.0, "cup", "g")) // volume and weight don't mix
    }

    @Test fun picksSensibleUnits() {
        val metric = Units.toSystem(2.0, "cup", metric = true)
        assertEquals("ml", metric.unit)
        assertEquals(473.2, metric.quantity, 0.5)
        assertEquals("l", Units.toSystem(5.0, "cup", metric = true).unit)
        assertEquals("tsp", Units.toSystem(10.0, "ml", metric = false).unit)
        assertEquals("lb", Units.toSystem(680.0, "g", metric = false).unit)
        assertEquals("clove", Units.toSystem(3.0, "clove", metric = true).unit)
        assertEquals("tsp", Units.toSystem(1.0, "tsp", metric = true).unit)
        val flour = Units.toSystem(2.0, "cup", metric = true, gramsPerCup = 125.0)
        assertEquals("g", flour.unit)
        assertEquals(250.0, flour.quantity, 0.5)
    }

    @Test fun dryIngredientsAreWeighedButLiquidsAreNot() {
        assertEquals(125.0, NutritionCalculator.metricGramsPerCup("all-purpose flour")!!, 0.1)
        assertEquals(227.0, NutritionCalculator.metricGramsPerCup("butter, softened")!!, 0.1)
        assertNull(NutritionCalculator.metricGramsPerCup("whole milk"))
        assertNull(NutritionCalculator.metricGramsPerCup("olive oil"))
    }

    @Test fun convertsOvenTemperatures() {
        assertEquals("Bake at 205°C for 12 minutes.", Units.convertTemperatures("Bake at 400°F for 12 minutes.", metric = true))
        assertEquals("Heat to 355°F", Units.convertTemperatures("Heat to 180°C", metric = false))
        assertEquals("Bake at 400°F", Units.convertTemperatures("Bake at 400°F", metric = false))
    }
}

class TimersTest {
    @Test fun findsDurations() {
        val timers = Timers.find("Bake 12–15 minutes, then rest for 1 hour.")
        assertEquals(listOf(720, 3600), timers.map { it.seconds })
    }

    @Test fun formatsClock() {
        assertEquals("12:00", Timers.clock(720))
        assertEquals("1:02:05", Timers.clock(3725))
    }
}

class ShoppingTest {
    @Test fun keysIgnorePreparationAndPlurals() {
        assertEquals("tomato", Shopping.key("2 large tomatoes, diced"))
        assertEquals("garlic", Shopping.key("garlic, minced"))
        assertEquals("olive oil", Shopping.key("extra-virgin olive oil"))
    }

    @Test fun aislesUseWholeWords() {
        assertEquals("Dairy & eggs", Shopping.aisle("egg"))
        assertEquals("Produce", Shopping.aisle("eggplant"))
        assertEquals("Pantry", Shopping.aisle("chicken stock"))
        assertEquals("Meat & fish", Shopping.aisle("chicken thigh"))
        assertEquals("Spices", Shopping.aisle("black pepper"))
        assertEquals("Produce", Shopping.aisle("red bell pepper"))
    }

    @Test fun combinesCompatibleAmounts() {
        assertEquals(3.0 to "cup", Shopping.combine(2.0, "cup", 1.0, "cup"))
        val mixed = Shopping.combine(1.0, "cup", 4.0, "tbsp")!!
        assertEquals(1.25, mixed.first!!, 0.01)
        assertNull(Shopping.combine(2.0, "clove", 1.0, "tbsp"))
        assertEquals(2.0 to "lb", Shopping.combine(null, null, 2.0, "lb"))
    }

    @Test fun waterIsNeverListed() {
        assertFalse(Shopping.shouldList(Shopping.key(IngredientParser.parse("1 cup warm water").name)))
    }
}

class PantryMatcherTest {
    private fun recipe(id: Long, vararg lines: String) = RecipeWithDetails(
        recipe = RecipeEntity(id = id, title = "Recipe $id"),
        ingredients = lines.mapIndexed { i, line ->
            val p = IngredientParser.parse(line)
            IngredientEntity(position = i, quantity = p.quantity, quantityMax = p.quantityMax, unit = p.unit, name = p.name, raw = p.raw)
        },
        steps = emptyList(),
        photos = emptyList(),
    )

    @Test fun coversRelatedNamesButNotDifferentProducts() {
        assertTrue(PantryMatcher.covers("chicken", "chicken thigh"))
        assertTrue(PantryMatcher.covers("lemon", "lemon juice"))
        assertFalse(PantryMatcher.covers("rice", "rice vinegar"))
        assertFalse(PantryMatcher.covers("garlic", "garlic powder"))
    }

    @Test fun ranksRecipesByWhatsMissing() {
        val pantry = listOf(
            PantryItemEntity(name = "Chicken thighs"),
            PantryItemEntity(name = "Lemon"),
            PantryItemEntity(name = "Garlic"),
            PantryItemEntity(name = "Spinach", useSoon = true),
            PantryItemEntity(name = "Eggs"),
        )
        val matches = PantryMatcher.match(
            listOf(
                recipe(1, "2 lb chicken thighs", "1 lemon", "4 cloves garlic", "salt and pepper", "2 tbsp olive oil"),
                recipe(2, "6 eggs", "2 cups spinach", "½ cup parmesan"),
            ),
            pantry,
        )
        assertEquals(1L, matches[0].recipe.recipe.id)
        assertTrue(matches[0].missing.isEmpty())
        assertEquals(listOf("Parmesan"), matches[1].missing)
        assertEquals(listOf("Spinach"), matches[1].usesSoon)
    }
}

class SubstitutionsTest {
    @Test fun findsMostSpecificSwap() {
        assertTrue(Substitutions.forIngredient("rice vinegar").first().contains("Apple cider"))
        assertTrue(Substitutions.forIngredient("2 large eggs").isNotEmpty())
        assertTrue(Substitutions.forIngredient("eggplant").isEmpty())
    }
}

class NutritionCalculatorTest {
    private fun ing(line: String, position: Int = 0): IngredientEntity {
        val p = IngredientParser.parse(line)
        return IngredientEntity(position = position, quantity = p.quantity, quantityMax = p.quantityMax, unit = p.unit, name = p.name, raw = p.raw)
    }

    @Test fun matchesMostSpecificFood() {
        assertEquals("cooked rice", NutritionCalculator.match("cooked short-grain rice")!!.names.first())
        assertEquals("rice", NutritionCalculator.match("jasmine rice")!!.names.first())
        assertTrue(NutritionCalculator.match("chicken stock")!!.names.contains("chicken stock"))
    }

    @Test fun convertsAmountsToGrams() {
        val flour = NutritionCalculator.match("flour")!!
        assertEquals(250.0, NutritionCalculator.grams(2.0, "cup", flour)!!, 1.0)
        val egg = NutritionCalculator.match("eggs")!!
        assertEquals(100.0, NutritionCalculator.grams(2.0, null, egg)!!, 0.1)
    }

    @Test fun estimatesPerServingAndListsWhatItSkipped() {
        val estimate = NutritionCalculator.estimate(
            listOf(
                ing("2 cups flour", 0),
                ing("1 cup sugar", 1),
                ing("½ cup butter", 2),
                ing("2 eggs", 3),
                ing("1 tsp vanilla", 4),
                ing("a handful of dragonfruit", 5),
            ),
            servings = 8,
        )
        // ≈ 910 + 774 + 814 + 143 kcal = 2641 kcal for the batch → about 330 per serving.
        assertEquals(330, estimate.perServing.calories)
        assertEquals(listOf("Dragonfruit"), estimate.notCounted)
    }
}
