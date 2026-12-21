package app.mise.domain

import org.junit.Assert.assertEquals
import org.junit.Test

class RecipeStatusTest {
    @Test fun neverMadeOrRatedIsToTry() {
        assertEquals(RecipeStatus.TO_TRY, RecipeStatus.of(rating = null, timesCooked = 0, skipped = false, keeperStars = 4))
    }

    @Test fun highRatingIsKeeperEvenWithoutCookHistory() {
        // Recipes rated before 2.0 have timesCooked = 0.
        assertEquals(RecipeStatus.KEEPER, RecipeStatus.of(rating = 5, timesCooked = 0, skipped = false, keeperStars = 4))
        assertEquals(RecipeStatus.KEEPER, RecipeStatus.of(rating = 4, timesCooked = 2, skipped = false, keeperStars = 4))
    }

    @Test fun lowRatingOrUnratedMadeIsMade() {
        assertEquals(RecipeStatus.MADE, RecipeStatus.of(rating = 3, timesCooked = 1, skipped = false, keeperStars = 4))
        assertEquals(RecipeStatus.MADE, RecipeStatus.of(rating = null, timesCooked = 1, skipped = false, keeperStars = 4))
    }

    @Test fun thresholdComesFromSettings() {
        assertEquals(RecipeStatus.KEEPER, RecipeStatus.of(rating = 3, timesCooked = 1, skipped = false, keeperStars = 3))
        assertEquals(RecipeStatus.MADE, RecipeStatus.of(rating = 4, timesCooked = 1, skipped = false, keeperStars = 5))
    }

    @Test fun notForUsWins() {
        assertEquals(RecipeStatus.NOT_FOR_US, RecipeStatus.of(rating = 5, timesCooked = 3, skipped = true, keeperStars = 4))
    }
}
