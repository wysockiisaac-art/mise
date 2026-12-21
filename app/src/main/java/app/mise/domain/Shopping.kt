package app.mise.domain

/** Naming, grouping and merging rules for shopping list items. */
object Shopping {

    val AISLES = listOf("Produce", "Meat & fish", "Dairy & eggs", "Bakery", "Pantry", "Spices", "Frozen", "Other")

    /** Words that describe preparation or size, not what to buy. */
    private val DROP_WORDS = setOf(
        "fresh", "large", "small", "medium", "chopped", "minced", "diced", "sliced", "grated", "shredded",
        "ripe", "finely", "thinly", "roughly", "coarsely", "peeled", "boneless", "skinless", "whole", "extra",
        "virgin", "extra-virgin", "toasted", "softened", "melted", "cold", "warm", "room", "temperature",
        "packed", "heaping", "level", "beaten", "divided", "optional", "about", "plus", "more", "freshly",
        "ground", "crushed", "halved", "quartered", "cubed", "trimmed", "rinsed", "drained", "cooked", "raw",
        "hot", "boiling", "lukewarm", "chilled", "iced",
    )

    /** Foods whose name starts with "hot": "hot dog", "hot sauce". */
    private val HOT_FOODS = setOf("dog", "sauce", "chocolate", "pot", "cross")

    /** Things nobody needs on a list. */
    private val NEVER_LIST = setOf("water", "ice", "hot water", "cold water", "warm water", "boiling water", "ice water")

    /** Normalized name for matching: "2 Large Tomatoes, diced" → "tomato". */
    fun key(name: String): String {
        val base = name.lowercase()
            .substringBefore(',')
            .replace(Regex("""\([^)]*\)"""), " ")
            .replace(Regex("""[^a-z\s-]"""), " ")
        val all = base.split(Regex("""\s+""")).filter { it.isNotBlank() }
        val words = all.filterIndexed { i, word ->
            // "hot" is how a hot dog or hot sauce is named, not how warm it is.
            val partOfName = word == "hot" && all.getOrNull(i + 1)?.let { singular(it) } in HOT_FOODS
            partOfName || (word !in DROP_WORDS && word != "of" && word != "and")
        }
        if (words.isEmpty()) return ""
        return (words.dropLast(1) + singular(words.last())).joinToString(" ")
    }

    /** What the list shows: "garlic, minced" → "Garlic". */
    fun displayName(name: String): String =
        name.substringBefore(',')
            .replace(Regex("""\([^)]*\)"""), "")
            .replace(Regex("""\s+"""), " ")
            .trim()
            .replaceFirstChar { it.uppercase() }
            .ifBlank { name.trim() }

    fun shouldList(key: String): Boolean = key.isNotBlank() && key !in NEVER_LIST

    private fun singular(word: String): String = when {
        word.length > 4 && word.endsWith("oes") -> word.dropLast(2) // tomatoes, potatoes
        word.length > 4 && word.endsWith("ies") -> word.dropLast(3) + "y" // berries
        word.length > 3 && word.endsWith("s") && !word.endsWith("ss") && !word.endsWith("us") -> word.dropLast(1)
        else -> word
    }

    /** Checked in order; the first group with a whole-word match wins, so the specific overrides come first. */
    private val AISLE_WORDS: List<Pair<String, List<String>>> = listOf(
        "Pantry" to listOf(
            "stock", "broth", "bouillon", "peanut butter", "almond butter", "coconut milk", "fish sauce",
            "oyster sauce", "tomato paste", "tomato sauce", "canned", "can", "chicken stock",
        ),
        "Spices" to listOf(
            "black pepper", "white pepper", "peppercorn", "cayenne", "paprika", "cumin", "cinnamon", "nutmeg",
            "chili powder", "chilli powder", "turmeric", "curry powder", "garam masala", "spice", "seasoning",
            "vanilla", "bay leaf", "bay leave", "clove", "cardamom", "coriander seed", "red pepper flake",
            "dried oregano", "dried thyme", "dried basil", "italian seasoning", "allspice", "salt",
        ),
        "Frozen" to listOf("frozen", "ice cream"),
        "Meat & fish" to listOf(
            "chicken", "beef", "pork", "lamb", "turkey", "bacon", "sausage", "salmon", "fish", "shrimp", "prawn",
            "tuna", "cod", "steak", "ham", "mince", "chorizo", "anchovy", "duck", "scallop", "mussel", "crab",
            "thigh", "breast", "drumstick", "fillet",
        ),
        "Dairy & eggs" to listOf(
            "milk", "butter", "cheese", "cream", "yogurt", "yoghurt", "egg", "parmesan", "mozzarella", "cheddar",
            "feta", "ricotta", "buttermilk", "creme fraiche", "ghee", "half-and-half",
        ),
        "Bakery" to listOf("bread", "bun", "tortilla", "pita", "baguette", "roll", "naan", "brioche", "bagel"),
        "Produce" to listOf(
            "onion", "garlic", "lemon", "lime", "tomato", "potato", "carrot", "celery", "cucumber", "avocado",
            "lettuce", "spinach", "kale", "cabbage", "pepper", "basil", "cilantro", "parsley", "mint", "dill",
            "thyme", "rosemary", "sage", "chive", "apple", "banana", "berry", "berries", "orange", "ginger",
            "scallion", "shallot", "mushroom", "zucchini", "broccoli", "cauliflower", "corn", "pea", "jalapeno",
            "chile", "chili", "leek", "squash", "pumpkin", "fruit", "pear", "peach", "grape", "mango", "herb",
            "arugula", "eggplant", "radish", "beet", "asparagus", "green bean", "sweet potato", "lettuce",
        ),
        "Pantry" to listOf(
            "flour", "sugar", "rice", "pasta", "spaghetti", "noodle", "oil", "vinegar", "sauce", "stock", "broth",
            "can", "bean", "lentil", "chickpea", "honey", "miso", "soy", "oat", "baking", "yeast", "cornstarch",
            "syrup", "mustard", "ketchup", "mayonnaise", "mayo", "nut", "almond", "peanut", "sesame", "seed",
            "chocolate", "cocoa", "coconut", "jam", "tahini", "breadcrumb", "panko", "cracker", "cereal", "tea",
            "coffee", "wine", "paste", "raisin", "quinoa", "couscous", "walnut", "pecan", "cashew", "pistachio",
        ),
    )

    /** Every word the aisle rules know ("onion", "paprika", "sesame", …). */
    val FOOD_WORDS: Set<String> by lazy {
        AISLE_WORDS.flatMap { (_, words) -> words.flatMap { it.split(' ', '-') } }.filter { it.length > 2 }.toSet()
    }

    private val AISLE_PATTERNS: List<Pair<String, List<Regex>>> =
        AISLE_WORDS.map { (aisle, words) -> aisle to words.map(::wordPattern) }

    fun aisle(key: String): String {
        if (key.isBlank()) return "Other"
        for ((aisle, patterns) in AISLE_PATTERNS) {
            if (patterns.any { it.containsMatchIn(key) }) return aisle
        }
        return "Other"
    }

    /** Matches [phrase] as whole words, so "egg" doesn't match "eggplant". */
    fun wordPattern(phrase: String): Regex = Regex("""(^|\s)${Regex.escape(phrase)}($|\s)""")

    /**
     * Adds [quantity] [unit] to an existing amount, if the units can be combined.
     * Returns null when they can't (e.g. "2 cloves" and "1 tbsp"), so the caller keeps a separate line.
     */
    fun combine(existingQuantity: Double?, existingUnit: String?, quantity: Double?, unit: String?): Pair<Double?, String?>? {
        if (existingQuantity == null && quantity == null) return null to existingUnit
        if (existingQuantity == null || quantity == null) {
            // One side has no amount ("salt"): keep whichever amount we know.
            return if (existingUnit == unit || existingUnit == null || unit == null) {
                (existingQuantity ?: quantity) to (existingUnit ?: unit)
            } else {
                null
            }
        }
        if (existingUnit == unit) return existingQuantity + quantity to unit
        if (existingUnit != null && unit != null) {
            Units.convert(quantity, unit, existingUnit)?.let { return existingQuantity + it to existingUnit }
        }
        return null
    }
}
