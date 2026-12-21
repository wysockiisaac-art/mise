package app.mise.importer

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Ingredients read from TikTok's speech-to-text when the caption has none (improvements 77–79). */
class TikTokTranscriptTest {

    @Test fun webVttBecomesOneParagraph() {
        val vtt = """
            WEBVTT


            00:00:13.800 --> 00:00:15.160
            I went ahead and top that roast

            00:00:15.160 --> 00:00:17.340
            with one package of <i>Lipton</i> onion soup mix,

            NOTE a comment
            that spans lines

            12
            00:00:24.680 --> 00:00:26.960
            and topped it with about two cups of beef broth
        """.trimIndent()
        assertEquals(
            "I went ahead and top that roast with one package of Lipton onion soup mix, and topped it with about two cups of beef broth",
            CaptionText.webVttText(vtt),
        )
    }

    @Test fun spokenAmountsAreRead() {
        val found = ProseIngredients.find(
            "Add a teaspoon of salt, a teaspoon of dried parsley leaves, half a teaspoon of dried thyme leaves, and a quarter " +
                "teaspoon of pepper. Cook until the chicken is no longer pink, then add three minced garlic cloves and two " +
                "tablespoons of flour. Add one cup of chicken broth and stir until smooth.",
        )
        assertTrue(found.toString(), "1 teaspoon of salt" in found)
        assertTrue(found.toString(), "1/2 teaspoon of dried thyme" in found)
        assertTrue(found.toString(), "1/4 teaspoon of pepper" in found)
        assertTrue(found.toString(), "3 minced garlic cloves" in found)
        assertTrue(found.toString(), "2 tablespoons of flour" in found)
        assertTrue(found.toString(), "1 cup of chicken broth" in found)
        val salt = IngredientParser.parse("1 teaspoon of salt")
        assertEquals(1.0, salt.quantity)
        assertEquals("tsp", salt.unit)
    }

    @Test fun foodsSideBySideAndRepeatsComeOnce() {
        val found = ProseIngredients.find(
            "I cooked my frozen egg noodles. Topped it with two cups of beef broth, then more beef broth. " +
                "Heat two tablespoons of olive oil. Stir until everything is coated in the oil.",
        )
        assertEquals(1, found.count { "beef broth" in it })
        assertEquals(1, found.count { "egg" in it })
        assertTrue(found.toString(), found.any { it.endsWith("egg noodles") })
        assertEquals(1, found.count { it.endsWith("oil") })
    }

    @Test fun hadIsNotPartOfTheFood() {
        assertEquals(listOf("scrambled eggs"), ProseIngredients.find("Have you ever had scrambled eggs like this?"))
    }
}
