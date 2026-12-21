package app.mise.domain

/**
 * What a Ninja Slushi recipe needs beyond an ordinary drink: the program to run, whether the
 * batch fits the vessel, and whether it has the sugar the machine needs to freeze into slush.
 */
object NinjaSlushi {

    /** The machine's programs. Stored by name on the recipe; null when not set. */
    enum class Setting(val label: String) {
        SLUSH("Slush"),
        SPIKED_SLUSH("Spiked slush"),
        FRAPPE("Frappé"),
        MILKSHAKE("Milkshake"),
        FROZEN_JUICE("Frozen juice");

        companion object {
            fun fromStored(name: String?): Setting? = entries.firstOrNull { it.name == name }
        }
    }

    /**
     * The vessel's MIN and MAX fill lines on the standard Slushi, in fl oz. The cook can set
     * their own machine's lines in Settings.
     */
    const val DEFAULT_MIN_OZ = 16
    const val DEFAULT_MAX_OZ = 64

    fun ozToMl(oz: Int): Double = oz * 29.5735

    private fun words(vararg w: String): Regex =
        // Letter edges rather than \b, which doesn't count "é" as a letter ("frappé", "rosé").
        Regex("(?<![\\p{L}\\p{N}])(" + w.joinToString("|") { Regex.escape(it) } + ")s?(?![\\p{L}\\p{N}])", RegexOption.IGNORE_CASE)

    private val SPIKED = words(
        "vodka", "rum", "tequila", "gin", "whiskey", "whisky", "bourbon", "wine", "rosé", "prosecco", "champagne",
        "beer", "liqueur", "schnapps", "triple sec", "aperol", "spiked", "boozy", "margarita", "daiquiri", "frosé",
    )
    private val FRAPPE = words("frappe", "frappé", "frappuccino", "coffee", "espresso", "cold brew", "latte", "mocha")
    private val MILKSHAKE = words("milkshake", "shake", "ice cream", "malt")
    private val JUICE = words("juice")

    /** A first guess at the program from the title, tags and ingredients. Alcohol wins: it needs its own program. */
    fun detectSetting(title: String, tags: List<String>, ingredients: List<String>): Setting {
        val text = (listOf(title) + tags + ingredients).joinToString(" ")
        return when {
            SPIKED.containsMatchIn(text) -> Setting.SPIKED_SLUSH
            FRAPPE.containsMatchIn(text) -> Setting.FRAPPE
            MILKSHAKE.containsMatchIn(text) -> Setting.MILKSHAKE
            JUICE.containsMatchIn("$title ${tags.joinToString(" ")}") -> Setting.FROZEN_JUICE
            else -> Setting.SLUSH
        }
    }

    /** Ingredients measured by volume, added up in ml at [scale]. Null when none are (so the fill can't be told). */
    fun liquidMl(ingredients: List<Pair<Double?, String?>>, scale: Double): Double? {
        val volumes = ingredients.mapNotNull { (quantity, unit) ->
            if (quantity == null || unit == null || Units.dimension(unit) != Dimension.VOLUME) null
            else Units.convert(quantity * scale, unit, "ml")
        }
        return volumes.takeIf { it.isNotEmpty() }?.sum()
    }

    private val SUGAR_FREE = words(
        "sugar-free", "sugar free", "zero sugar", "no sugar", "diet", "unsweetened", "stevia", "monk fruit",
        "erythritol", "sucralose", "splenda", "aspartame", "allulose", "keto",
    )

    /** Ingredient lines that look sugar-free, which may stop the batch from freezing into slush. */
    fun sugarFreeIngredients(ingredients: List<String>): List<String> = ingredients.filter { SUGAR_FREE.containsMatchIn(it) }
}
