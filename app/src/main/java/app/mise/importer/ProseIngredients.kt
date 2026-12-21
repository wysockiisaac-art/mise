package app.mise.importer

import app.mise.domain.NutritionCalculator

/**
 * Some creators never list ingredients; they name them while describing the method ("Take a low
 * carb tortilla and spread some crushed tomato sauce on there, add your turkey pepperoni…").
 * This picks those out using the food table's names, keeping the words around each one that
 * describe it. Amounts are rarely given, so the review screen flags each line for the cook.
 */
object ProseIngredients {

    /** Words (with "1/3" kept whole) and single punctuation marks. */
    private val TOKEN = Regex("""\d+/\d+|[\p{L}\p{N}%'’-]+|[^\s\p{L}\p{N}]""")

    /** Words that end a description: articles, pronouns, prepositions, conjunctions. */
    private val STOP = setOf(
        "a", "an", "the", "some", "your", "my", "our", "their", "this", "that", "these", "those", "it", "its", "them",
        "of", "and", "or", "with", "without", "on", "in", "into", "onto", "over", "under", "to", "for", "from", "at",
        "by", "until", "then", "so", "if", "is", "are", "be", "plus", "each", "any", "more", "less", "all", "half",
        "few", "little", "bit", "about", "like", "as", "also", "you", "i", "we", "up", "down", "out", "off", "again",
        "just", "really", "very", "too", "not", "but", "while", "when", "after", "before", "back", "together", "well",
        "had", "have", "has", "got", "was", "were", "i'm", "i’m", "we're", "we’re", "you're", "you’re",
    )

    /** Spoken amounts ("two tablespoons of flour", "a teaspoon of salt"), written as figures. */
    private val NUMBER_WORDS = mapOf(
        "a" to "1", "an" to "1", "one" to "1", "two" to "2", "three" to "3", "four" to "4", "five" to "5", "six" to "6",
        "seven" to "7", "eight" to "8", "nine" to "9", "ten" to "10", "eleven" to "11", "twelve" to "12",
        "half" to "1/2", "quarter" to "1/4",
    )
    private val FIGURE = Regex("""\d+(?:[./]\d+)?""")
    private val UNITS = setOf(
        "cup", "tablespoon", "tbsp", "teaspoon", "tsp", "pound", "lb", "ounce", "oz", "gram", "g", "kg", "ml", "liter", "litre",
        "can", "package", "packet", "pack", "bag", "box", "jar", "bottle", "stick", "clove", "pinch", "dash", "handful",
        "slice", "bunch", "head", "piece", "sprig", "scoop", "container", "tub", "block", "envelope", "carton", "quart",
        "pint", "gallon",
    )

    /** Cooking verbs, so "fry onions" gives "onions". Matched with -s/-es/-ed/-ing endings too. */
    private val VERBS = setOf(
        "add", "stir", "mix", "fry", "bake", "cook", "chop", "slice", "dice", "pour", "spread", "top", "sprinkle",
        "take", "put", "place", "combine", "whisk", "melt", "season", "serve", "use", "heat", "boil", "grill", "roast",
        "toast", "fold", "roll", "cut", "mince", "grate", "drain", "rinse", "simmer", "saute", "sauté", "brown",
        "blend", "beat", "cover", "remove", "let", "make", "get", "grab", "throw", "toss", "coat", "dip", "drizzle",
        "layer", "fill", "stuff", "wrap", "press", "air", "microwave", "smash", "mash", "shred", "peel", "marinate",
        "transfer", "set", "leave", "rest", "cool", "chill", "freeze", "enjoy", "love", "need", "want", "forgot", "show",
    )

    private val SENTENCE_END = setOf(".", "!", "?", "•", ":", ";")

    private fun isVerb(word: String): Boolean {
        val w = word.lowercase()
        // "topped", "chopping": a doubled last letter before the ending.
        val doubled = listOf("ed", "ing").any { e ->
            w.length > e.length + 2 && w.endsWith(e) && w[w.length - e.length - 1] == w[w.length - e.length - 2] &&
                w.dropLast(e.length + 1) in VERBS
        }
        return w in VERBS || doubled || listOf("s", "es", "ed", "d", "ing").any { w.endsWith(it) && w.dropLast(it.length) in VERBS } ||
            (w.endsWith("ing") && w.dropLast(3) + "e" in VERBS)
    }

    private fun singular(word: String): String {
        val w = word.lowercase()
        return when {
            w.length > 4 && w.endsWith("oes") -> w.dropLast(2)
            w.length > 4 && w.endsWith("ies") -> w.dropLast(3) + "y"
            w.length > 3 && w.endsWith("s") && !w.endsWith("ss") && !w.endsWith("us") -> w.dropLast(1)
            else -> w
        }
    }

    private val NAMES: List<List<String>> by lazy {
        NutritionCalculator.INGREDIENT_NAMES
            .map { name -> name.split(' ', '-').filter { it.isNotBlank() }.map(::singular) }
            .sortedByDescending { it.size }
    }

    fun find(text: String): List<String> {
        val tokens = TOKEN.findAll(text).map { it.value }.toList()
        fun isWord(i: Int) = i in tokens.indices && tokens[i].any { it.isLetterOrDigit() }
        val keys = tokens.map(::singular)

        // Food names in the text, longest first; overlapping ones ("crushed tomato" + "tomato sauce") join up.
        val spans = mutableListOf<IntRange>()
        for (i in tokens.indices) {
            for (name in NAMES) {
                val end = i + name.size - 1
                if (end >= tokens.size || (0 until name.size).any { keys[i + it] != name[it] }) continue
                // Overlapping or side by side ("beef" + "broth", "egg" + "noodles"): one food.
                val overlapping = spans.indexOfFirst { it.first <= end + 1 && i <= it.last + 1 }
                if (overlapping >= 0) {
                    val s = spans[overlapping]
                    spans[overlapping] = minOf(s.first, i)..maxOf(s.last, end)
                } else {
                    spans += i..end
                }
                break
            }
        }

        // A run of three or more Capitalised Words is a list of dish names ("Crispy Chicken Caesar
        // Sandwiches Black Pepper Beef Noodles…"), not ingredients in a sentence.
        fun capitalised(i: Int) = isWord(i) && tokens[i].first().isUpperCase()
        fun inTitleRun(i: Int): Boolean {
            if (!capitalised(i)) return false
            var start = i
            var end = i
            while (capitalised(start - 1)) start--
            while (capitalised(end + 1)) end++
            return end - start + 1 >= 3
        }

        val found = mutableListOf<String>()
        val seen = mutableSetOf<String>()
        for (span in spans.sortedBy { it.first }) {
            if (span.any(::inTitleRun)) continue
            var start = span.first
            var end = span.last
            // Describing words before it ("low carb", "2%", "2 cups"), but never a sentence's first
            // word, which in a method is usually a verb.
            var added = 0
            // "Shredded", "minced" describe the food here, though they come from verbs.
            while (added < 3 && isWord(start - 1) && tokens[start - 1].lowercase() !in STOP &&
                (!isVerb(tokens[start - 1]) || tokens[start - 1].lowercase().endsWith("ed")) &&
                start - 2 >= 0 && tokens[start - 2] !in SENTENCE_END
            ) {
                start--
                added++
            }
            // One word after it when the list carries on ("turkey pepperoni, 2% cheese").
            if (isWord(end + 1) && tokens[end + 1].lowercase() !in STOP && !isVerb(tokens[end + 1]) &&
                (end + 2 >= tokens.size || !isWord(end + 2) || tokens[end + 2].lowercase() in setOf("and", "or"))
            ) {
                end++
            }
            // A spoken amount just before it: "two cups of", "a teaspoon of", "half a teaspoon of", "1 pound of".
            var amount = ""
            run {
                var j = start
                if (j - 1 >= 0 && tokens[j - 1].lowercase() == "of") j--
                if (j - 1 < 0 || singular(tokens[j - 1]) !in UNITS) return@run
                val unit = tokens[j - 1]
                j--
                val qty = when {
                    j - 2 >= 0 && tokens[j - 2].lowercase() == "half" && tokens[j - 1].lowercase() in setOf("a", "an") -> "1/2"
                    j - 1 >= 0 && FIGURE.matches(tokens[j - 1]) -> tokens[j - 1]
                    j - 1 >= 0 -> NUMBER_WORDS[tokens[j - 1].lowercase()]
                    else -> null
                } ?: return@run
                amount = "$qty $unit of "
            }
            val core = (span.first..span.last).joinToString(" ") { keys[it] }
            // Each food once, and not again inside a longer name already found ("oil" after "olive oil").
            if (seen.any { " $it ".contains(" $core ") }) continue
            seen += core
            val words = (start..end).map { tokens[it] }.toMutableList()
            // "three minced garlic cloves" -> "3 minced garlic cloves".
            if (amount.isEmpty() && words.size > 1 && words[0].lowercase() !in setOf("a", "an", "half", "quarter")) {
                NUMBER_WORDS[words[0].lowercase()]?.let { words[0] = it }
            }
            found += amount + words.joinToString(" ")
        }
        return found
    }
}
