package app.mise.domain

/**
 * Finds recipes used inside other recipes: "1 batch pizza dough (see recipe)" in a pizza
 * recipe points to the cook's "Easy Pizza Dough". Matching is on the meaningful words of the
 * title, so filler like "easy", "homemade" or "recipe" doesn't stop a match.
 */
object RecipeLinks {

    data class Title(val id: Long, val title: String)

    /** Words that describe how something is made or sold rather than what it is. */
    private val FILLER = setOf(
        "a", "an", "the", "of", "my", "our", "your", "best", "ever", "easy", "easiest", "simple", "quick", "basic",
        "classic", "homemade", "home", "made", "perfect", "ultimate", "favorite", "favourite", "famous", "recipe",
        "recipes", "batch", "batches", "double", "single", "portion", "see", "above", "below", "page", "prepared",
        "storebought", "store", "bought", "or", "fresh", "freshly", "amazing", "delicious", "foolproof", "tested",
    )

    /** The words that name the thing: lower case, no filler, plurals folded ("tortillas" → "tortilla"). */
    fun coreWords(text: String): List<String> =
        text.lowercase()
            .replace(Regex("""\([^)]*\)"""), " ")
            .substringBefore(',')
            .replace("'s ", " ").replace("’s ", " ")
            .split(Regex("""[^\p{L}]+"""))
            .filter { it.length >= 2 && it !in FILLER }
            .map(::singular)

    private fun singular(word: String): String = when {
        word.length > 4 && word.endsWith("ies") -> word.dropLast(3) + "y"
        word.length > 4 && word.endsWith("oes") -> word.dropLast(2)
        word.length > 3 && word.endsWith("s") && !word.endsWith("ss") -> word.dropLast(1)
        else -> word
    }

    /**
     * The recipe an ingredient line refers to, or null. Either the same words as the title, or
     * the title with one more word in front ("Grandma's Pie Crust" for "pie crust"), where the
     * title's last word — usually what the dish is — is in the ingredient.
     */
    fun forIngredient(ingredientName: String, titles: List<Title>, selfId: Long): Title? {
        val words = coreWords(ingredientName)
        if (words.isEmpty()) return null
        val wordSet = words.toSet()
        return titles.asSequence()
            .filter { it.id != selfId }
            .mapNotNull { t ->
                val title = coreWords(t.title)
                if (title.isEmpty()) return@mapNotNull null
                val titleSet = title.toSet()
                val score = when {
                    titleSet == wordSet -> 0
                    wordSet.size >= 2 && titleSet.containsAll(wordSet) && titleSet.size - wordSet.size == 1 &&
                        title.last() in wordSet -> 1
                    else -> return@mapNotNull null
                }
                // A one-word title has to be a real word, not "dip" matching every dip.
                if (titleSet.size == 1 && title.single().length < 4) return@mapNotNull null
                score to t
            }
            .minByOrNull { it.first }
            ?.second
    }

    /** Recipes a step's text names, e.g. "Roll out the pizza dough" → "Easy Pizza Dough". Titles of two words or more. */
    fun forStep(stepText: String, titles: List<Title>, selfId: Long): List<Title> {
        val text = " " + coreWords(stepText.replace(',', ' ')).joinToString(" ") + " "
        return titles.filter { t ->
            if (t.id == selfId) return@filter false
            val words = coreWords(t.title)
            words.size >= 2 && text.contains(" " + words.joinToString(" ") + " ")
        }
    }
}
