package app.mise.ui

import org.junit.Assert.assertEquals
import org.junit.Test

class FormatTest {

    @Test fun fractions() {
        assertEquals("1 ½", Format.quantity(1.5, "cup"))
        assertEquals("⅓", Format.quantity(1.0 / 3, "cup"))
        assertEquals("¾", Format.quantity(0.75, null))
        assertEquals("2", Format.quantity(1.98, "tbsp"))
        assertEquals("3", Format.quantity(3.0, null))
    }

    @Test fun metricRoundsToDecimals() {
        assertEquals("680", Format.quantity(680.0, "g"))
        assertEquals("340", Format.quantity(341.0, "g"))
        assertEquals("23", Format.quantity(22.5, "ml"))
        assertEquals("1.5", Format.quantity(1.5, "kg"))
    }

    @Test fun amountsScaleAndPluralize() {
        assertEquals("3 cups", Format.amount(1.5, null, "cup", scale = 2.0))
        assertEquals("½ cup", Format.amount(1.0, null, "cup", scale = 0.5))
        assertEquals("2–3 cloves", Format.amount(2.0, 3.0, "clove"))
        assertEquals("2 tbsp", Format.amount(2.0, null, "tbsp"))
        assertEquals("4", Format.amount(2.0, null, null, scale = 2.0))
        assertEquals(null, Format.amount(null, null, null))
    }

    @Test fun minutes() {
        assertEquals("35 min", Format.minutes(35))
        assertEquals("1 hr", Format.minutes(60))
        assertEquals("1 hr 20 min", Format.minutes(80))
    }
}
