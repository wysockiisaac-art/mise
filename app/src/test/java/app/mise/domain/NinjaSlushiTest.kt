package app.mise.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class NinjaSlushiTest {

    @Test fun alcoholPicksTheSpikedProgramEvenInACoffeeDrink() {
        assertEquals(
            NinjaSlushi.Setting.SPIKED_SLUSH,
            NinjaSlushi.detectSetting("Espresso martini slushi", emptyList(), listOf("2 oz vodka", "1 cup cold brew")),
        )
    }

    @Test fun guessesFrappeMilkshakeJuiceAndPlainSlush() {
        assertEquals(NinjaSlushi.Setting.FRAPPE, NinjaSlushi.detectSetting("Caramel frappé", emptyList(), emptyList()))
        assertEquals(NinjaSlushi.Setting.MILKSHAKE, NinjaSlushi.detectSetting("Oreo slushi", listOf("milkshake"), emptyList()))
        assertEquals(NinjaSlushi.Setting.FROZEN_JUICE, NinjaSlushi.detectSetting("Frozen apple juice", emptyList(), emptyList()))
        // Juice as an ingredient doesn't make it a juice program.
        assertEquals(NinjaSlushi.Setting.SLUSH, NinjaSlushi.detectSetting("Blue raspberry", emptyList(), listOf("1 cup lemon juice")))
    }

    @Test fun addsUpOnlyVolumeIngredientsAtTheScale() {
        val ml = NinjaSlushi.liquidMl(listOf(2.0 to "cup", 8.0 to "fl oz", 100.0 to "g", null to null), scale = 2.0)!!
        assertEquals(2 * (2 * 236.588 + 8 * 29.5735), ml, 0.01)
        assertNull(NinjaSlushi.liquidMl(listOf(100.0 to "g"), 1.0))
    }

    @Test fun flagsSugarFreeIngredients() {
        assertEquals(
            listOf("1 can diet cola", "Sugar-free syrup"),
            NinjaSlushi.sugarFreeIngredients(listOf("1 can diet cola", "2 cups lemonade", "Sugar-free syrup")),
        )
    }
}
