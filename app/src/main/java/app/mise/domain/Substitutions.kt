package app.mise.domain

/** Common kitchen swaps, built in and available offline. */
object Substitutions {

    private val TABLE: List<Pair<String, List<String>>> = listOf(
        "buttermilk" to listOf("1 cup milk + 1 tbsp lemon juice or white vinegar, rested 5 minutes", "Thin plain yogurt with a little milk"),
        "egg" to listOf("1 tbsp ground flaxseed + 3 tbsp water, rested 5 minutes (for baking)", "¼ cup applesauce or mashed banana (for baking)"),
        "butter" to listOf("Same amount of margarine", "¾ the amount of neutral oil (for sautéing or cakes)"),
        "rice vinegar" to listOf("Apple cider vinegar + a pinch of sugar", "White wine vinegar"),
        "white wine vinegar" to listOf("Rice vinegar", "Apple cider vinegar"),
        "white wine" to listOf("Chicken or vegetable stock + a splash of vinegar", "Dry vermouth"),
        "red wine" to listOf("Beef stock + a splash of red wine vinegar", "Grape juice + a splash of vinegar"),
        "heavy cream" to listOf("¾ cup milk + ¼ cup melted butter (not for whipping)", "Full-fat coconut milk"),
        "sour cream" to listOf("Plain Greek yogurt", "Crème fraîche"),
        "greek yogurt" to listOf("Sour cream", "Strained plain yogurt"),
        "brown sugar" to listOf("1 cup white sugar + 1 tbsp molasses", "White sugar (less caramel flavor)"),
        "honey" to listOf("Maple syrup", "Agave syrup"),
        "lemon juice" to listOf("Lime juice", "Half the amount of white wine vinegar"),
        "lime juice" to listOf("Lemon juice"),
        "fresh ginger" to listOf("¼ tsp ground ginger per 1 tbsp fresh"),
        "ginger" to listOf("¼ tsp ground ginger per 1 tbsp fresh"),
        "garlic" to listOf("⅛ tsp garlic powder per clove"),
        "shallot" to listOf("Red onion or the white part of scallions"),
        "fresh herb" to listOf("1 tsp dried herbs per 1 tbsp fresh"),
        "cornstarch" to listOf("2 tbsp flour per 1 tbsp cornstarch (for thickening)", "Arrowroot, same amount"),
        "baking powder" to listOf("¼ tsp baking soda + ½ tsp cream of tartar per 1 tsp"),
        "self-rising flour" to listOf("1 cup flour + 1½ tsp baking powder + ¼ tsp salt"),
        "cake flour" to listOf("1 cup all-purpose flour minus 2 tbsp, plus 2 tbsp cornstarch"),
        "soy sauce" to listOf("Tamari (gluten-free)", "Coconut aminos (less salty)"),
        "miso" to listOf("Soy sauce or tamari, about half the amount", "Tahini + a pinch of salt (milder)"),
        "fish sauce" to listOf("Soy sauce + a squeeze of lime"),
        "parmesan" to listOf("Pecorino Romano", "Grana Padano"),
        "chicken stock" to listOf("Vegetable stock", "Water + bouillon cube"),
        "beef stock" to listOf("Mushroom or vegetable stock", "Water + bouillon cube"),
        "milk" to listOf("Unsweetened oat, soy or almond milk", "Half water, half evaporated milk"),
        "breadcrumb" to listOf("Crushed crackers", "Panko", "Rolled oats, pulsed"),
        "mayonnaise" to listOf("Plain Greek yogurt"),
        "scallion" to listOf("Chives", "A little finely chopped onion"),
        "cilantro" to listOf("Flat-leaf parsley + a squeeze of lime"),
        "tomato paste" to listOf("Ketchup (sweeter), about the same amount", "Reduce tomato sauce until thick"),
        "maple syrup" to listOf("Honey", "Brown sugar dissolved in a little water"),
    )

    private val PATTERNS = TABLE.map { (k, swaps) -> Triple(k, Shopping.wordPattern(k), swaps) }

    /** Swaps for an ingredient name such as "rice vinegar" or "2 large eggs". */
    fun forIngredient(name: String): List<String> {
        val key = Shopping.key(name)
        if (key.isBlank()) return emptyList()
        val lower = name.lowercase().replace(Regex("""[^a-z\s-]"""), " ").replace(Regex("""\s+"""), " ").trim()
        return PATTERNS
            .filter { (_, pattern, _) -> pattern.containsMatchIn(key) || pattern.containsMatchIn(lower) }
            .maxByOrNull { it.first.length } // most specific: "rice vinegar" over "vinegar"
            ?.third
            .orEmpty()
    }
}
