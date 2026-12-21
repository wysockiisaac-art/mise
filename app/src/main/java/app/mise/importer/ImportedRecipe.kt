package app.mise.importer

import app.mise.data.RecipeSource

/** A recipe read from a link, scan, PDF or file, before the user reviews and saves it. */
data class ImportedRecipe(
    val title: String,
    val sourceUrl: String?,
    val imageUrl: String?,
    val servings: Int?,
    val prepMinutes: Int?,
    val cookMinutes: Int?,
    val totalMinutes: Int?,
    val ingredients: List<ParsedIngredient>,
    val steps: List<String>,
    val tags: List<String>,
    val nutrition: Nutrition? = null,
    val source: RecipeSource = RecipeSource.LINK,
    /** Local paths of scanned pages or cards, kept with the recipe. */
    val originalPhotos: List<String> = emptyList(),
    /** Pictures of a social post (a TikTok slideshow) that may show the ingredients. Not saved. */
    val postImages: List<String> = emptyList(),
    /** Every picture on the recipe's web page, offered as covers during review. Not saved. */
    val imageOptions: List<String> = emptyList(),
    /** Groups of steps ("Cake", "Frosting"): the index of each group's first step, and its name. */
    val stepSections: Map<Int, String> = emptyMap(),
    /** Groups of ingredients ("Korean Sauce", "Garnish"): the index of each group's first line, and its name. */
    val ingredientSections: Map<Int, String> = emptyMap(),
    /** The recipe author's notes and tips from the page ("Use heavy cream…"). */
    val notes: String? = null,
    /** What the recipe makes when it isn't just servings: "12 sliders", "2 loaves", "1 quart". */
    val yieldText: String? = null,
) {
    /** Ingredient lines the review screen should point out. */
    val ingredientsNeedingReview: List<ParsedIngredient> get() = ingredients.filter { it.needsReview }
}

/** Per-serving nutrition. */
data class Nutrition(
    val calories: Int?,
    val proteinGrams: Double?,
    val carbsGrams: Double?,
    val fatGrams: Double?,
    val saturatedFatGrams: Double? = null,
    val fiberGrams: Double? = null,
    val sugarGrams: Double? = null,
    val sodiumMg: Double? = null,
    val cholesterolMg: Double? = null,
) {
    val isEmpty: Boolean
        get() = calories == null && proteinGrams == null && carbsGrams == null && fatGrams == null &&
            saturatedFatGrams == null && fiberGrams == null && sugarGrams == null && sodiumMg == null && cholesterolMg == null
}

data class ParsedIngredient(
    val quantity: Double?,
    val quantityMax: Double?,
    val unit: String?,
    val name: String,
    val raw: String,
) {
    /** True when no amount was found and the line isn't something like "salt, to taste". */
    val needsReview: Boolean
        get() = quantity == null &&
            !NO_AMOUNT_EXPECTED.any { raw.contains(it, ignoreCase = true) } &&
            name.lowercase().trim().trimEnd('.') !in SEASON_FREELY

    private companion object {
        val NO_AMOUNT_EXPECTED = listOf("to taste", "as needed", "for serving", "for garnish", "optional", "to serve")

        /** Lines that never come with an amount, like "Salt and pepper". */
        val SEASON_FREELY = setOf(
            "salt", "pepper", "salt and pepper", "salt & pepper", "kosher salt", "sea salt",
            "black pepper", "freshly ground black pepper", "salt and freshly ground black pepper",
        )
    }
}
