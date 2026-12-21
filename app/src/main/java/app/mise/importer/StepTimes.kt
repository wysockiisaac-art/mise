package app.mise.importer

/**
 * Times read from the method when the source gave none. TikTok captions, scans and some sites
 * (The Kitchn) state no prep or cook time, but their steps do: "Bake at 375 for 20 minutes",
 * "cook on LOW for 6–8 hours". Heat steps add up to the cook time; resting, chilling and
 * marinating count toward the total only.
 */
object StepTimes {

    /** Fills in cook and total time from the steps when the recipe has neither. */
    fun fill(recipe: ImportedRecipe): ImportedRecipe {
        if (recipe.cookMinutes != null || recipe.totalMinutes != null) return recipe
        val (active, passive) = estimate(recipe.steps)
        if (active == 0 && passive == 0) return recipe
        val cook = active.takeIf { it > 0 }
        val total = (recipe.prepMinutes ?: 0) + active + passive
        return recipe.copy(cookMinutes = cook, totalMinutes = total.takeIf { it > 0 })
    }

    /** Minutes of cooking and of waiting (resting, chilling, marinating) the steps mention. */
    fun estimate(steps: List<String>): Pair<Int, Int> {
        var activeSeconds = 0.0
        var passiveSeconds = 0.0
        for (step in steps) {
            for (sentence in step.split(SENTENCE_END)) {
                for (m in DURATION.findAll(sentence)) {
                    val before = sentence.substring(0, m.range.first)
                    val after = sentence.substring(m.range.last + 1)
                    // "LOW for 6 hours or HIGH for 3 hours": the second is the other way to do it.
                    if (ALTERNATIVE.containsMatchIn(before.takeLast(24))) continue
                    // "About 30 minutes before serving" says when, not how long; "Cool 10 minutes before slicing" is a wait.
                    if (WHEN.containsMatchIn(after) && LEADING.matches(before)) continue
                    // "Stir every 10 minutes", "a 30 minute meal", "this 10-minute sauce".
                    if (NOT_A_WAIT_BEFORE.containsMatchIn(before) || DESCRIBES_DISH.containsMatchIn(after) || HYPHENATED.matches(m.value)) continue
                    val seconds = seconds(m) ?: continue
                    if (PASSIVE.containsMatchIn(sentence) && !HEAT.containsMatchIn(sentence)) {
                        passiveSeconds += seconds
                    } else {
                        activeSeconds += seconds
                    }
                }
            }
        }
        return minutes(activeSeconds) to minutes(passiveSeconds)
    }

    private fun minutes(seconds: Double): Int = if (seconds <= 0) 0 else Math.ceil(seconds / 60).toInt().coerceAtMost(MAX_MINUTES)

    private fun seconds(m: MatchResult): Double? {
        val (whole, frac, upper, upperFrac, unit, extraMinutes) = m.destructured
        val low = number(whole, frac) ?: return null
        // A range ("20–25 minutes", "6 to 8 hours") is planned for its longer end.
        val value = number(upper, upperFrac) ?: low
        val perUnit = when {
            unit.startsWith("h", ignoreCase = true) -> 3600.0
            unit.startsWith("s", ignoreCase = true) -> 1.0
            else -> 60.0
        }
        return value * perUnit + (extraMinutes.toDoubleOrNull() ?: 0.0) * 60
    }

    /** "1", "1.5", "1 1/2", "½", "an" (an hour). */
    private fun number(whole: String, frac: String): Double? {
        if (whole.isEmpty()) return null
        val base = when {
            whole.equals("an", ignoreCase = true) || whole.equals("a", ignoreCase = true) || whole.equals("one", ignoreCase = true) -> 1.0
            whole.equals("half an", ignoreCase = true) || whole.equals("half a", ignoreCase = true) -> 0.5
            whole in VULGAR -> VULGAR.getValue(whole)
            else -> whole.toDoubleOrNull() ?: return null
        }
        val extra = when {
            frac.isEmpty() -> 0.0
            frac in VULGAR -> VULGAR.getValue(frac)
            "/" in frac -> frac.split('/').let { (a, b) -> (a.toDoubleOrNull() ?: 0.0) / (b.toDoubleOrNull()?.takeIf { it > 0 } ?: return null) }
            else -> 0.0
        }
        return base + extra
    }

    private val VULGAR = mapOf("½" to 0.5, "¼" to 0.25, "¾" to 0.75, "⅓" to 1.0 / 3, "⅔" to 2.0 / 3)
    private const val NUM = """(\d+(?:\.\d+)?|half an?|an?|one|[½¼¾⅓⅔])(?:\s*(\d/\d|[½¼¾⅓⅔]))?"""

    /** "20 minutes", "20-25 mins", "6 to 8 hours", "1 hr 30 min", "90-120 seconds", "an hour", "1hr". */
    private val DURATION = Regex(
        """(?i)(?<![\w.])$NUM(?:\s*(?:-|–|—|to)\s*$NUM)?\s*(hours?|hrs?|h|minutes?|mins?|m|seconds?|secs?)\b""" +
            """(?:\s*(?:and\s*)?(\d+)\s*(?:minutes?|mins?|m)\b)?""",
    )
    private val SENTENCE_END = Regex("""(?<=[.!?])\s+|;\s*""")
    private val ALTERNATIVE = Regex("""(?i)\bor\b(?:\s+(?:on\s+)?(?:high|low|medium))?(?:\s+for)?(?:\s+about)?\s*$""")
    private val WHEN = Regex("""(?i)^\s*(?:before|after|ahead|in advance|prior|ago)\b""")
    private val LEADING = Regex("""(?i)^\W*(?:about|around|roughly|approximately|approx\.?)?\s*$""")
    private val DESCRIBES_DISH = Regex("""(?i)^\s*(?:meal|recipe|dinner|lunch|dish|prep|or less)\b""")
    private val HYPHENATED = Regex("""(?i)^\d+-\p{L}+$""")
    private val NOT_A_WAIT_BEFORE = Regex("""(?i)\b(?:every|each|within|up to|last|first|remaining|final)\s*$""")

    /** Waiting, not cooking: the time counts toward the total, not the cook time. */
    private val PASSIVE = Regex(
        """(?i)\b(?:rest|resting|cool|cooling|chill|chilling|refrigerat\w*|fridge|freez\w*|marinat\w*|soak\w*|sit|stand|set up|steep\w*|proof\w*|rise)\b""",
    )
    private val HEAT = Regex(
        """(?i)\b(?:bake|baking|cook|cooking|fry|frying|fried|air\s*fry|roast\w*|grill\w*|boil\w*|simmer\w*|smoke|smoker|saut[eé]\w*|sear\w*|broil\w*|microwave\w*|heat|oven|crock\s*pot|slow\s*cooker|crockpot|instant\s*pot|pressure)\b""",
    )

    /** Two days: anything longer is a mistake in the text, not a cooking time. */
    private const val MAX_MINUTES = 2880
}
