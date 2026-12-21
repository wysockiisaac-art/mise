package app.mise.importer

import app.mise.domain.NutritionCalculator
import app.mise.domain.Shopping

/**
 * Picks ingredient names out of the text read from a recipe post's pictures, such as an
 * "ingredients" slide with each item labelled. The pictures also show packaging ("McCormick",
 * "NET WT 3 OZ"), and decorative fonts come back with small misreadings ("Sesame Seecs"),
 * so only short, food-like labels are kept, with near-miss words corrected.
 */
object SlideIngredients {

    private val LABEL = Regex("""^[A-Za-z][A-Za-z&'’ -]*$""")

    /** Food words the shopping and nutrition tables don't know. */
    private val EXTRA_FOOD_WORDS = listOf(
        "marinade", "dressing", "glaze", "rub", "salsa", "pesto", "aioli", "gochujang",
        // Store-bought staples on "meal plan" slides.
        "gravy", "provolone", "mozzarella", "pepperoni", "nuggets", "taquitos", "tortillas", "rolls", "pasta sauce",
    )

    /** Words that come before a food name on labels ("Yellow onion", "Skirt steak"). */
    private val DESCRIBING_WORDS = listOf(
        "yellow", "white", "red", "green", "black", "brown", "dark", "light", "sweet", "skirt", "flank", "ground",
        "fresh", "dried", "smoked", "shredded", "grated", "korean", "italian", "mexican", "greek", "chinese", "japanese",
    )

    /** Known words, singular and plural, for correcting OCR near-misses. */
    private val BASE_WORDS: Set<String> by lazy {
        Shopping.FOOD_WORDS + NutritionCalculator.FOOD_WORDS + EXTRA_FOOD_WORDS + DESCRIBING_WORDS
    }
    private val VOCABULARY: Set<String> by lazy {
        BASE_WORDS + BASE_WORDS.map { it + "s" } + BASE_WORDS.filter { it.endsWith("y") }.map { it.dropLast(1) + "ies" }
    }

    /** [blocks] are text blocks in reading order, each block's lines joined with spaces. */
    fun pick(blocks: List<String>): List<String> {
        val candidates = blocks
            // Recognition adds stray accents to packaging fonts ("Çhicken Nuggets").
            .map { java.text.Normalizer.normalize(it, java.text.Normalizer.Form.NFD).replace(Regex("""\p{M}+"""), "") }
            .map { it.replace(Regex("""[.,:;!?*•]"""), " ").replace(Regex("""\s+"""), " ").trim() }
            .filter { it.length in 3..40 && LABEL.matches(it) && it.split(' ').size <= 5 }
            .map(::correct)
            .filter(::looksLikeFood)
        // Labels a creator adds are usually in normal case, while packaging shouts in capitals.
        // With enough normal-case labels, the all-capitals text is the packaging.
        val normalCase = candidates.filter { label -> label.any { it.isLowerCase() } }
        return (if (normalCase.size >= 3) normalCase else candidates)
            .map { label -> if (label.none { it.isLowerCase() }) label.lowercase().replaceFirstChar { it.uppercase() } else label }
            .distinctBy { Shopping.key(it) }
    }

    /** Replaces words one letter away from a known food word: "Seecs" -> "Seeds", "Yellouw" -> "Yellow". */
    private fun correct(label: String): String = label.split(' ').joinToString(" ") { word ->
        val lower = word.lowercase()
        if (lower.length < 5 || lower in VOCABULARY) return@joinToString word
        val matches = VOCABULARY.filter { kotlin.math.abs(it.length - lower.length) <= 1 && distance(it, lower) == 1 }
        // "Paprikak" is one letter from both "paprika" and "paprikas"; the plain word wins.
        val match = matches.singleOrNull() ?: matches.filter { it in BASE_WORDS }.singleOrNull() ?: return@joinToString word
        when {
            word.none { it.isLowerCase() } -> match.uppercase()
            word.first().isUpperCase() -> match.replaceFirstChar { it.uppercase() }
            else -> match
        }
    }

    /** Levenshtein distance. */
    private fun distance(a: String, b: String): Int {
        var previous = IntArray(b.length + 1) { it }
        for (i in 1..a.length) {
            val current = IntArray(b.length + 1)
            current[0] = i
            for (j in 1..b.length) {
                val cost = if (a[i - 1] == b[j - 1]) 0 else 1
                current[j] = minOf(previous[j] + 1, current[j - 1] + 1, previous[j - 1] + cost)
            }
            previous = current
        }
        return previous[b.length]
    }

    private fun looksLikeFood(text: String): Boolean {
        val key = Shopping.key(text)
        if (key.isBlank()) return false
        return Shopping.aisle(key) != "Other" ||
            NutritionCalculator.match(text) != null ||
            EXTRA_FOOD_WORDS.any { Shopping.wordPattern(it).containsMatchIn(key) }
    }
}
