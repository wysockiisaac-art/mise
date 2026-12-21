package app.mise.domain

import app.mise.ui.tools.parseAmount
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ConversionsTest {

    @Test fun cupInOtherVolumeUnits() {
        val shown = Conversions.equivalents(1.0, "cup").associate { it.unit to Conversions.amount(it.quantity, it.unit!!) }
        assertEquals("16 tbsp", shown["tbsp"])
        assertEquals("48 tsp", shown["tsp"])
        assertEquals("8 fl oz", shown["fl oz"])
        assertEquals("237 ml", shown["ml"])
        assertEquals("½ pint", shown["pint"])
        assertEquals(null, shown["g"])
    }

    @Test fun weights() {
        val shown = Conversions.equivalents(1.0, "lb").associate { it.unit to Conversions.amount(it.quantity, it.unit!!) }
        assertEquals("16 oz", shown["oz"])
        assertEquals("454 g", shown["g"])
        assertEquals("0.454 kg", shown["kg"])
    }

    @Test fun ovenTemperatures() {
        assertEquals("177", Conversions.number(Conversions.fahrenheitToCelsius(350.0)))
        assertEquals("4", Conversions.gasMark(Conversions.fahrenheitToCelsius(350.0)))
        assertEquals("392", Conversions.number(Conversions.celsiusToFahrenheit(200.0)))
        assertNull(Conversions.gasMark(60.0))
    }

    @Test fun cupsAndGrams() {
        // Flour is 125 g a cup in the food table.
        assertEquals(62.5, Conversions.volumeToGrams(0.5, "cup", 125.0)!!, 0.01)
        assertEquals(1.0, Conversions.gramsToCups(125.0, 125.0), 0.001)
        assertEquals(7.8, Conversions.volumeToGrams(1.0, "tbsp", 125.0)!!, 0.05)
    }

    @Test fun fractionsOnlyWhenClose() {
        assertEquals("⅓", Conversions.fraction(0.333))
        assertEquals("1 ½", Conversions.fraction(1.5))
        assertNull(Conversions.fraction(0.42))
        assertNull(Conversions.fraction(2.0))
    }

    @Test fun readsTypedAmounts() {
        assertEquals(1.5, parseAmount("1.5")!!, 1e-9)
        assertEquals(1.5, parseAmount("1,5")!!, 1e-9)
        assertEquals(1.5, parseAmount("1 1/2")!!, 1e-9)
        assertEquals(0.75, parseAmount("3/4")!!, 1e-9)
        assertEquals(2.5, parseAmount("2½")!!, 1e-9)
        assertNull(parseAmount("abc"))
        assertNull(parseAmount("1/0"))
    }
}
