package app.mise.importer

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class IngredientParserTest {

    private fun check(line: String, quantity: Double?, unit: String?, name: String, max: Double? = null) {
        val p = IngredientParser.parse(line)
        if (quantity == null) assertNull("quantity of '$line'", p.quantity)
        else assertEquals("quantity of '$line'", quantity, p.quantity!!, 0.001)
        if (max == null) assertNull("max of '$line'", p.quantityMax)
        else assertEquals("max of '$line'", max, p.quantityMax!!, 0.001)
        assertEquals("unit of '$line'", unit, p.unit)
        assertEquals("name of '$line'", name, p.name)
        assertEquals(line.trim(), p.raw)
    }

    @Test fun wholeNumberAndUnit() = check("2 cups flour", 2.0, "cup", "flour")
    @Test fun mixedFraction() = check("1 1/2 tbsp honey", 1.5, "tbsp", "honey")
    @Test fun unicodeFraction() = check("½ tsp salt", 0.5, "tsp", "salt")
    @Test fun unicodeFractionStuckToNumber() = check("1½ cups milk", 1.5, "cup", "milk")
    @Test fun decimal() = check("0.5 lb ground beef", 0.5, "lb", "ground beef")
    @Test fun range() = check("2-3 cloves garlic, minced", 2.0, "clove", "garlic, minced", max = 3.0)
    @Test fun rangeWithTo() = check("1 to 2 tablespoons olive oil", 1.0, "tbsp", "olive oil", max = 2.0)
    @Test fun noUnit() = check("2 large eggs", 2.0, null, "large eggs")
    @Test fun ofIsDropped() = check("3 cups of chicken stock", 3.0, "cup", "chicken stock")
    @Test fun abbreviationWithPeriod() = check("1 Tbsp. butter", 1.0, "tbsp", "butter")
    @Test fun capitalTIsTablespoon() = check("1 T sugar", 1.0, "tbsp", "sugar")
    @Test fun lowercaseTIsTeaspoon() = check("1 t vanilla", 1.0, "tsp", "vanilla")
    @Test fun metric() = check("250 g spaghetti", 250.0, "g", "spaghetti")
    @Test fun fluidOunces() = check("8 fl oz cream", 8.0, "fl oz", "cream")
    @Test fun canSizeMovesToEnd() = check("1 (14 oz) can diced tomatoes", 1.0, "can", "diced tomatoes (14 oz)")
    @Test fun metricNoteMovesToEnd() = check("1/2 cup (120 ml) whole milk", 0.5, "cup", "whole milk (120 ml)")
    @Test fun articleWithUnit() = check("a pinch of salt", 1.0, "pinch", "salt")
    @Test fun noAmount() = check("Salt and pepper", null, null, "Salt and pepper")
    @Test fun bulletIsStripped() = check("• 2 carrots", 2.0, null, "carrots")
    @Test fun wordThatStartsLikeAUnit() = check("2 carrots, peeled", 2.0, null, "carrots, peeled")

    @Test fun missingAmountNeedsReview() {
        assertTrue(IngredientParser.parse("a knob of fresh ginger").needsReview)
    }

    @Test fun saltAndPepperDoNotNeedReview() {
        assertFalse(IngredientParser.parse("Salt and pepper").needsReview)
        assertFalse(IngredientParser.parse("Kosher salt").needsReview)
        assertTrue(IngredientParser.parse("Fresh basil").needsReview)
    }

    @Test fun toTasteDoesNotNeedReview() {
        assertFalse(IngredientParser.parse("Salt, to taste").needsReview)
    }
}
