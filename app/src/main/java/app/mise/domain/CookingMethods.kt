package app.mise.domain

/** What a recipe is cooked in or on, for the library's filter chips. */
enum class CookingMethod(val label: String) {
    AIR_FRYER("Air fryer"),
    SLOW_COOKER("Slow cooker"),
    PRESSURE_COOKER("Instant Pot"),
    OVEN("Oven"),
    STOVETOP("Stovetop"),
    GRILL("Grill"),
}

/**
 * Works out a recipe's cooking methods from its title, tags and steps. Ingredients are left out
 * so "baking powder" or "barbecue sauce" don't count. A recipe can have several (a cake that
 * melts butter in a saucepan is Oven and Stovetop). A tag naming a method (e.g. "Air fryer")
 * always counts, so the cook can add one the steps don't make clear.
 */
object CookingMethods {
    private fun words(vararg patterns: String) = Regex(patterns.joinToString("|", "(?:", ")") { """\b(?:$it)""" })

    private val AIR_FRYER = words("""air[\s-]?fr(?:y|ie|yer)""")
    private val SLOW_COOKER = words("""slow[\s-]?cook""", """crock[\s-]?pot""")
    private val PRESSURE_COOKER = words("""insta[\s-]?pot""", """instant[\s-]?pot""", """pressure[\s-]?cook""", """high pressure""", """natural(?:ly)? release""")
    private val GRILL = words("""grill(?!ed cheese| pan)""", """barbecue(?! sauce)""", """bbq(?! sauce)""", """smoker""")

    // "Oven" itself, but not a Dutch oven, which is as often on the stove.
    private val OVEN_STRONG = Regex("""(?<!dutch )\boven\b""")
    private val OVEN_WEAK = words("""bak(?:e|es|ed|ing)(?! soda| powder)""", """roast(?!ed (?:red )?peppers?)""","""broil""")

    private val STOVE_STRONG = words(
        """skillet""", """saucepan""", """sauce pan""", """frying pan""", """fry pan""", """stove""", """wok""",
        """griddle""", """grill pan""", """over (?:low|medium|high|medium[\s-]high|medium[\s-]low|med|moderate) heat""",
        """pan[\s-]fr""", """stir[\s-]fr""", """deep[\s-]fr""",
    )
    private val STOVE_WEAK = words("""simmer""", """boil(?!ing water)""", """saut[eé]""", """sear""", """fry""", """fried""", """dutch oven""")

    /** Whether a tag names a method, e.g. "Crockpot" or "Air fryer". */
    private fun fromTag(tag: String): CookingMethod? {
        val t = tag.trim().lowercase()
        return when {
            t.isEmpty() -> null
            AIR_FRYER.containsMatchIn(t) -> CookingMethod.AIR_FRYER
            SLOW_COOKER.containsMatchIn(t) -> CookingMethod.SLOW_COOKER
            PRESSURE_COOKER.containsMatchIn(t) -> CookingMethod.PRESSURE_COOKER
            t == "oven" || t == "baked" || t == "baking" || t == "sheet pan" -> CookingMethod.OVEN
            t == "stovetop" || t == "stove top" || t == "stove" || t == "one pan" || t == "one pot" -> CookingMethod.STOVETOP
            t == "grill" || t == "grilling" || t == "grilled" || t == "bbq" || t == "barbecue" -> CookingMethod.GRILL
            else -> null
        }
    }

    fun detect(title: String, tags: String, steps: List<String>): Set<CookingMethod> {
        val found = linkedSetOf<CookingMethod>()
        tags.split(',').mapNotNullTo(found, ::fromTag)

        val text = (listOf(title) + steps).joinToString("\n").lowercase()
        if (AIR_FRYER.containsMatchIn(text)) found += CookingMethod.AIR_FRYER
        if (SLOW_COOKER.containsMatchIn(text)) found += CookingMethod.SLOW_COOKER
        if (PRESSURE_COOKER.containsMatchIn(text)) found += CookingMethod.PRESSURE_COOKER
        if (GRILL.containsMatchIn(text)) found += CookingMethod.GRILL

        // In an air fryer, slow cooker or Instant Pot recipe, "bake", "simmer" or "sauté" usually
        // describe what the appliance does, so only clear signs (the word "oven", a skillet) count.
        val appliance = CookingMethod.AIR_FRYER in found || CookingMethod.SLOW_COOKER in found ||
            CookingMethod.PRESSURE_COOKER in found
        if (OVEN_STRONG.containsMatchIn(text) || (!appliance && OVEN_WEAK.containsMatchIn(text))) {
            found += CookingMethod.OVEN
        }
        if (STOVE_STRONG.containsMatchIn(text) || (!appliance && STOVE_WEAK.containsMatchIn(text))) {
            found += CookingMethod.STOVETOP
        }
        return found
    }
}
