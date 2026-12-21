package app.mise.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class DuplicateRecipesTest {

    private val saved = listOf(
        DuplicateRecipes.Saved(1, "Miso Salmon Bowls", "https://www.example.com/recipes/miso-salmon/?utm_source=x"),
        DuplicateRecipes.Saved(2, "Blue Razz Slushi", "https://www.tiktok.com/@cook/video/7301234567890123456?is_from_webapp=1"),
        DuplicateRecipes.Saved(3, "Pasta", "https://www.youtube.com/watch?v=abc123&t=30"),
    )

    @Test fun matchesTheSamePageWithDifferentTrackingAndSlashes() {
        assertEquals(1L, DuplicateRecipes.find("Something else", "https://example.com/recipes/miso-salmon", saved)?.id)
    }

    @Test fun matchesTikTokAndYouTubeByPostId() {
        assertEquals(2L, DuplicateRecipes.find("", "https://m.tiktok.com/v/x/video/7301234567890123456", saved)?.id)
        assertEquals(3L, DuplicateRecipes.find("", "https://youtu.be/abc123", saved)?.id)
    }

    @Test fun fallsBackToTheTitleIgnoringCaseAndPunctuation() {
        assertEquals(1L, DuplicateRecipes.find("miso salmon bowls!", null, saved)?.id)
    }

    @Test fun aNewRecipeOrAShortTitleIsNotADuplicate() {
        assertNull(DuplicateRecipes.find("Lemon bars", "https://example.com/recipes/lemon-bars", saved))
        assertNull(DuplicateRecipes.find("Pie", null, listOf(DuplicateRecipes.Saved(9, "Pie", null))))
    }
}
