package app.mise.domain

import app.mise.data.RecipeEntity

/**
 * Where a recipe stands with the cook: still to try, made and loved (a Keeper), made but not
 * a Keeper, or made and not wanted again.
 */
enum class RecipeStatus { TO_TRY, KEEPER, MADE, NOT_FOR_US;

    companion object {
        /** Stars a recipe needs to count as a Keeper unless the cook changes it in Settings. */
        const val DEFAULT_KEEPER_STARS = 4

        /**
         * A recipe counts as tried once it has been made or rated, so recipes rated before 2.0
         * become Keepers without being "made" again.
         */
        fun of(rating: Int?, timesCooked: Int, skipped: Boolean, keeperStars: Int): RecipeStatus = when {
            skipped -> NOT_FOR_US
            rating != null && rating >= keeperStars -> KEEPER
            rating != null || timesCooked > 0 -> MADE
            else -> TO_TRY
        }

        fun of(recipe: RecipeEntity, keeperStars: Int): RecipeStatus =
            of(recipe.rating, recipe.timesCooked, recipe.skipped, keeperStars)
    }
}
