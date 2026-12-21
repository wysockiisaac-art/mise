package app.mise.domain

/** What kind of dish a recipe is. Stored by name; null means not yet sorted. */
enum class RecipeCategory(val label: String) {
    MEAL("Meal"),
    DESSERT("Dessert"),
    DRINK("Drink"),
    NINJA_SLUSHI("Ninja Slushi"),
    APPETIZER("Appetizer"),
    OTHER("Other");

    companion object {
        fun fromStored(name: String?): RecipeCategory? = entries.firstOrNull { it.name == name }

        /** Checked in order, so a slushi is never filed as a plain drink. */
        private val keywords: List<Pair<RecipeCategory, Regex>> = listOf(
            NINJA_SLUSHI to words("slushi", "slushie", "slushy", "slushies", "ninjaslushi", "ninja slushi"),
            DRINK to words(
                "drink", "cocktail", "mocktail", "smoothie", "lemonade", "beverage", "shake", "milkshake",
                "latte", "coffee", "tea", "punch", "sangria", "margarita", "spritz", "juice",
            ),
            DESSERT to words(
                "dessert", "cake", "cupcake", "cheesecake", "cookie", "pie", "brownie", "ice cream", "pudding",
                "tart", "fudge", "cobbler", "crumble", "candy", "blondie", "sundae",
            ),
            APPETIZER to words("appetizer", "appetiser", "starter", "dip", "snack", "finger food", "hors d'oeuvre", "tapas"),
            MEAL to words(
                "dinner", "lunch", "breakfast", "brunch", "supper", "main", "main course", "main dish", "entree", "entrée",
            ),
        )

        /** Whole words (with an optional plural "s"), so "pancake" isn't a cake and "dipping" isn't a dip. */
        private fun words(vararg w: String): Regex =
            // Letter edges rather than \b, which doesn't count "é" as a letter ("entrée").
            Regex("(?<![\\p{L}\\p{N}])(" + w.joinToString("|") { Regex.escape(it) } + ")s?(?![\\p{L}\\p{N}])", RegexOption.IGNORE_CASE)

        /**
         * A best guess from the recipe's tags, then its title. Tags win because sites and creators
         * set them on purpose ("Dinner", "#dessert"); the title is a fallback. Null when nothing matches.
         */
        fun detect(title: String, tags: List<String>): RecipeCategory? {
            val tagText = tags.joinToString(" ").replace('-', ' ')
            // A slushi is often tagged just "drinks", so the word anywhere settles it.
            val slushi = keywords.first().second
            if (slushi.containsMatchIn(tagText) || slushi.containsMatchIn(title)) return NINJA_SLUSHI
            return match(tagText) ?: match(title)
        }

        private fun match(text: String): RecipeCategory? =
            if (text.isBlank()) null else keywords.firstOrNull { (_, re) -> re.containsMatchIn(text) }?.first
    }
}
