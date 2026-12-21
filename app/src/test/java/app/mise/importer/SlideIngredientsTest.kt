package app.mise.importer

import org.junit.Assert.assertEquals
import org.junit.Test

class SlideIngredientsTest {

    @Test fun keepsTheLabelsAndDropsThePackaging() {
        // Roughly what on-device OCR reads off an "Ingredients vs Plate" slide: the creator's
        // labels plus the text on the jars and tins in the picture.
        val blocks = listOf(
            "Ingredients vs Plate",
            "Crockpot edition",
            "Black Pepper",
            "Sesame Seeds",
            "BLACK PEPPER",
            "NET WT 3 OZ (85g)",
            "Skirt Steak",
            "McCormick",
            "PAPRIKA",
            "KIKKOMAN",
            "100% PURE",
            "SESAME OIL",
            "bibigo",
            "KOREAN BBQ MARINADE & SAUCE",
            "Yellow onion",
            "Apple",
            "Green Onion",
            "Garlic",
            "Paprika",
            "Sesame Oil",
            "Korean BBQ Marinade",
        )
        assertEquals(
            listOf(
                "Black Pepper", "Sesame Seeds", "Skirt Steak", "Yellow onion", "Apple", "Green Onion", "Garlic",
                "Paprika", "Sesame Oil", "Korean BBQ Marinade",
            ),
            SlideIngredients.pick(blocks),
        )
    }

    @Test fun cleansUpRealOcrOfADecorativeFont() {
        // What ML Kit actually read off that slide on a phone.
        val blocks = (
            "Black Pepper | BLACK | PEPPER. | McCormick | NET WT 3 DZ (85g) | APRIKA | IET WT 212 BZ G | E100%E | " +
                "KIKKOMAN l0096 PURE | ESAME OIL | Paprikak. | Sesame | ngredients vs Plate | Sesame Seecs | bibigo | " +
                "Grockpotedition | ORIGINAL | FOODS | KOREAN BBO MARINADE | KOREAS | TOP | oz(.05 b) 480g | " +
                "Korean BBQ Marinade | Skirt Steak | Yellouw onion | Green. Onion | Apple | Garlic"
            ).split(" | ")
        assertEquals(
            listOf(
                "Black Pepper", "Paprika", "Sesame", "Sesame Seeds", "Korean BBQ Marinade", "Skirt Steak", "Yellow onion",
                "Green Onion", "Apple", "Garlic",
            ),
            SlideIngredients.pick(blocks),
        )
    }

    @Test fun allCapitalLabelsAreKeptWhenThatIsAllThereIs() {
        assertEquals(listOf("Chicken thighs", "Honey", "Soy sauce"), SlideIngredients.pick(listOf("CHICKEN THIGHS", "HONEY", "SOY SAUCE", "LET'S COOK")))
    }
}
