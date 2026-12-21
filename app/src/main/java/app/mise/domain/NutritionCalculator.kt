package app.mise.domain

import app.mise.data.IngredientEntity
import app.mise.importer.Nutrition

/**
 * Estimates nutrition offline: each ingredient is matched to a built-in food table
 * (approximate per-100 g values from the USDA FoodData Central database, public domain),
 * its amount converted to grams, and the totals divided by the servings.
 * Ingredients it can't match or measure are listed so the cook knows what's missing.
 */
object NutritionCalculator {

    data class Food(
        val names: List<String>,
        val kcal: Double,
        val protein: Double,
        val carbs: Double,
        val fat: Double,
        /** Grams in one US cup, for volume measures. */
        val gramsPerCup: Double? = null,
        /** Grams in one whole item ("2 eggs", "1 clove"). */
        val gramsEach: Double? = null,
        /** Grams in one can, drained where that's how it's used. */
        val gramsPerCan: Double? = null,
    )

    data class Estimate(
        val perServing: Nutrition,
        val servingsUsed: Int,
        /** Ingredients left out of the total (unknown food or no amount). */
        val notCounted: List<String>,
    )

    private fun food(names: String, kcal: Double, protein: Double, carbs: Double, fat: Double, cup: Double? = null, each: Double? = null, can: Double? = null) =
        Food(names.split('|'), kcal, protein, carbs, fat, cup, each, can)

    /** Per 100 g: kcal, protein, carbs, fat. */
    private val FOODS = listOf(
        food("flour|all-purpose flour|plain flour|bread flour", 364.0, 10.3, 76.3, 1.0, cup = 125.0),
        food("whole wheat flour", 340.0, 13.2, 72.0, 2.5, cup = 120.0),
        food("sugar|white sugar|granulated sugar|caster sugar", 387.0, 0.0, 100.0, 0.0, cup = 200.0),
        food("brown sugar", 380.0, 0.1, 98.0, 0.0, cup = 220.0),
        food("powdered sugar|icing sugar|confectioners sugar", 389.0, 0.0, 99.8, 0.0, cup = 120.0),
        food("honey", 304.0, 0.3, 82.4, 0.0, cup = 340.0),
        food("maple syrup", 260.0, 0.0, 67.0, 0.1, cup = 315.0),
        food("butter|unsalted butter|salted butter", 717.0, 0.9, 0.1, 81.0, cup = 227.0),
        food("oil|olive oil|vegetable oil|canola oil|sesame oil|coconut oil|neutral oil", 884.0, 0.0, 0.0, 100.0, cup = 216.0),
        food("milk|whole milk", 61.0, 3.2, 4.8, 3.3, cup = 244.0),
        food("buttermilk", 40.0, 3.3, 4.8, 0.9, cup = 245.0),
        food("heavy cream|whipping cream|double cream|cream", 340.0, 2.8, 2.7, 36.0, cup = 238.0),
        food("sour cream", 198.0, 2.4, 4.6, 19.0, cup = 230.0),
        food("yogurt|plain yogurt", 61.0, 3.5, 4.7, 3.3, cup = 245.0),
        food("greek yogurt", 97.0, 9.0, 3.9, 5.0, cup = 245.0),
        food("cream cheese", 342.0, 6.0, 4.0, 34.0, cup = 232.0),
        food("egg|eggs", 143.0, 12.6, 0.7, 9.5, each = 50.0),
        food("cheddar|cheddar cheese|cheese", 403.0, 25.0, 1.3, 33.0, cup = 113.0),
        food("parmesan|parmesan cheese|parmigiano", 431.0, 38.0, 4.1, 29.0, cup = 100.0),
        food("mozzarella", 280.0, 28.0, 3.1, 17.0, cup = 112.0),
        food("feta", 264.0, 14.0, 4.0, 21.0, cup = 150.0),
        food("ricotta", 174.0, 11.0, 3.0, 13.0, cup = 246.0),
        food("chicken breast", 120.0, 22.5, 0.0, 2.6, each = 200.0),
        food("chicken thigh", 135.0, 19.0, 0.0, 6.5, each = 110.0),
        food("chicken", 143.0, 20.0, 0.0, 7.0),
        food("ground beef|beef mince", 254.0, 17.2, 0.0, 20.0),
        food("beef|steak", 217.0, 26.0, 0.0, 12.0),
        food("pork|pork chop|pork loin", 200.0, 20.0, 0.0, 13.0, each = 180.0),
        food("bacon", 417.0, 13.0, 1.4, 40.0, each = 28.0),
        food("sausage", 301.0, 12.0, 2.0, 27.0, each = 75.0),
        food("ground turkey|turkey", 148.0, 19.0, 0.0, 8.0),
        food("salmon|salmon fillet", 208.0, 20.0, 0.0, 13.0, each = 170.0),
        food("shrimp|prawn", 85.0, 20.0, 0.0, 0.5),
        food("tuna", 116.0, 26.0, 0.0, 0.8, can = 140.0),
        food("cod|white fish|fish|tilapia", 82.0, 18.0, 0.0, 0.7, each = 150.0),
        food("tofu", 76.0, 8.0, 1.9, 4.8),
        food("rice|white rice|basmati rice|jasmine rice|long-grain rice|short-grain rice", 365.0, 7.1, 80.0, 0.7, cup = 185.0),
        food("cooked rice", 130.0, 2.7, 28.0, 0.3, cup = 158.0),
        food("pasta|spaghetti|penne|noodle|macaroni|linguine|fettuccine", 371.0, 13.0, 75.0, 1.5, cup = 100.0),
        food("cooked pasta", 158.0, 5.8, 31.0, 0.9, cup = 140.0),
        food("cooked quinoa", 120.0, 4.4, 21.0, 1.9, cup = 185.0),
        food("cooked lentil", 116.0, 9.0, 20.0, 0.4, cup = 198.0),
        food("oat|rolled oat|oats", 389.0, 16.9, 66.0, 6.9, cup = 90.0),
        food("quinoa", 368.0, 14.0, 64.0, 6.0, cup = 170.0),
        food("couscous", 376.0, 13.0, 77.0, 0.6, cup = 173.0),
        food("bread|sandwich bread|sourdough", 265.0, 9.0, 49.0, 3.2, each = 30.0),
        food("breadcrumb|panko", 395.0, 13.0, 72.0, 5.3, cup = 108.0),
        food("tortilla", 310.0, 8.0, 51.0, 8.0, each = 45.0),
        food("potato", 77.0, 2.0, 17.0, 0.1, cup = 150.0, each = 210.0),
        food("sweet potato", 86.0, 1.6, 20.0, 0.1, each = 130.0),
        food("onion|yellow onion|red onion|white onion", 40.0, 1.1, 9.3, 0.1, cup = 160.0, each = 110.0),
        food("shallot", 72.0, 2.5, 17.0, 0.1, each = 30.0),
        food("scallion|green onion|spring onion", 32.0, 1.8, 7.3, 0.2, cup = 100.0, each = 15.0),
        food("garlic", 149.0, 6.4, 33.0, 0.5, cup = 136.0, each = 3.0),
        food("ginger|fresh ginger", 80.0, 1.8, 18.0, 0.8, cup = 96.0),
        food("carrot", 41.0, 0.9, 9.6, 0.2, cup = 128.0, each = 61.0),
        food("celery|celery stalk", 16.0, 0.7, 3.0, 0.2, cup = 101.0, each = 40.0),
        food("tomato|cherry tomato", 18.0, 0.9, 3.9, 0.2, cup = 180.0, each = 123.0),
        food("canned tomato|crushed tomato|diced tomato|tomato sauce|passata", 32.0, 1.6, 7.0, 0.3, cup = 245.0, can = 400.0),
        food("tomato paste", 82.0, 4.3, 19.0, 0.5, cup = 262.0, can = 170.0),
        food("bell pepper|red bell pepper|green bell pepper", 31.0, 1.0, 6.0, 0.3, cup = 150.0, each = 120.0),
        food("spinach|baby spinach", 23.0, 2.9, 3.6, 0.4, cup = 30.0),
        food("kale", 49.0, 4.3, 8.8, 0.9, cup = 21.0),
        food("lettuce|romaine|mixed greens|arugula", 15.0, 1.4, 2.9, 0.2, cup = 47.0, each = 500.0),
        food("cabbage", 25.0, 1.3, 5.8, 0.1, cup = 89.0, each = 900.0),
        food("broccoli", 34.0, 2.8, 7.0, 0.4, cup = 91.0, each = 300.0),
        food("cauliflower", 25.0, 1.9, 5.0, 0.3, cup = 107.0, each = 600.0),
        food("green bean", 31.0, 1.8, 7.0, 0.2, cup = 100.0),
        food("mushroom", 22.0, 3.1, 3.3, 0.3, cup = 70.0, each = 18.0),
        food("zucchini|courgette", 17.0, 1.2, 3.1, 0.3, cup = 124.0, each = 200.0),
        food("cucumber", 15.0, 0.7, 3.6, 0.1, cup = 120.0, each = 300.0),
        food("avocado", 160.0, 2.0, 8.5, 14.7, each = 150.0),
        food("corn", 86.0, 3.3, 19.0, 1.4, cup = 150.0, can = 300.0),
        food("pea", 81.0, 5.4, 14.0, 0.4, cup = 145.0),
        food("bean|black bean|kidney bean|chickpea|cannellini bean|pinto bean", 120.0, 7.5, 21.0, 0.6, cup = 172.0, can = 260.0),
        food("lentil", 352.0, 25.0, 63.0, 1.0, cup = 192.0),
        food("lemon", 29.0, 1.1, 9.3, 0.3, each = 60.0),
        food("lemon juice|lime juice", 22.0, 0.4, 6.9, 0.2, cup = 244.0),
        food("lime", 30.0, 0.7, 10.5, 0.2, each = 67.0),
        food("apple", 52.0, 0.3, 14.0, 0.2, cup = 125.0, each = 180.0),
        food("banana", 89.0, 1.1, 23.0, 0.3, cup = 225.0, each = 118.0),
        food("berry|blueberry|strawberry|raspberry", 57.0, 0.7, 14.0, 0.3, cup = 148.0),
        food("raisin", 299.0, 3.0, 79.0, 0.5, cup = 145.0),
        food("coconut milk", 197.0, 2.0, 2.8, 21.0, cup = 240.0, can = 400.0),
        food("stock|broth|chicken stock|chicken broth|vegetable stock|beef stock", 7.0, 1.0, 0.4, 0.2, cup = 240.0),
        food("soy sauce|tamari", 53.0, 8.0, 4.9, 0.6, cup = 255.0),
        food("miso|white miso|miso paste|white miso paste", 199.0, 12.0, 26.0, 6.0, cup = 275.0),
        food("vinegar|rice vinegar|white wine vinegar|apple cider vinegar|balsamic vinegar", 18.0, 0.0, 0.0, 0.0, cup = 240.0),
        food("mayonnaise|mayo", 680.0, 1.0, 0.6, 75.0, cup = 220.0),
        food("ketchup", 101.0, 1.0, 27.0, 0.1, cup = 240.0),
        food("mustard|dijon mustard", 66.0, 4.4, 5.8, 4.0, cup = 250.0),
        food("wine|white wine|red wine", 82.0, 0.1, 2.6, 0.0, cup = 240.0),
        food("peanut butter", 588.0, 25.0, 20.0, 50.0, cup = 258.0),
        food("almond|walnut|pecan|cashew|nut|peanut", 600.0, 18.0, 18.0, 52.0, cup = 140.0),
        food("sesame seed", 573.0, 17.7, 23.5, 49.7, cup = 144.0),
        food("chocolate|chocolate chip|dark chocolate", 480.0, 4.2, 63.0, 24.0, cup = 170.0),
        food("cocoa|cocoa powder", 228.0, 19.6, 58.0, 13.7, cup = 86.0),
        food("cornstarch|corn starch", 381.0, 0.3, 91.0, 0.1, cup = 128.0),
        food("jam|jelly", 278.0, 0.4, 69.0, 0.1, cup = 320.0),
    )

    /** Too little to count, or no calories. Matched so they aren't reported as missing. */
    private val NEGLIGIBLE = listOf(
        "water", "ice", "salt", "kosher salt", "sea salt", "pepper", "black pepper", "salt pepper", "baking powder",
        "baking soda", "yeast", "vanilla", "vanilla extract", "cinnamon", "cumin", "paprika", "smoked paprika",
        "oregano", "thyme", "rosemary", "basil", "parsley", "cilantro", "dill", "mint", "chive", "sage", "bay leaf",
        "nutmeg", "garlic powder", "onion powder", "chili powder", "chili flake", "red pepper flake", "cayenne",
        "turmeric", "curry powder", "garam masala", "spice", "seasoning", "zest", "lemon zest", "herb",
        "cooking spray", "allspice", "clove", "cardamom", "coriander", "italian seasoning",
    ).map { it to Shopping.wordPattern(it) }

    /** Every food and seasoning name the table knows, for spotting ingredients in prose. */
    val INGREDIENT_NAMES: List<String> by lazy {
        (FOODS.flatMap { it.names } + NEGLIGIBLE.map { it.first }).distinct()
    }

    /** Every word in the food table's names ("sesame", "seed", "flour", …). */
    val FOOD_WORDS: Set<String> by lazy {
        FOODS.flatMap { f -> f.names.flatMap { it.split(' ', '-') } }.filter { it.length > 2 }.toSet()
    }

    private val FOOD_PATTERNS: List<Triple<String, Regex, Food>> =
        FOODS.flatMap { f -> f.names.map { n -> Triple(n, Shopping.wordPattern(n), f) } }

    private val FOODS_BY_NAME: Map<String, Food> = FOODS.flatMap { f -> f.names.map { it to f } }.toMap()

    /**
     * Normalized name for matching. Unlike the shopping key it keeps words like "cooked",
     * which change the numbers a lot (cooked rice has a third of dry rice's calories).
     */
    private fun key(name: String): String =
        name.lowercase()
            .substringBefore(',')
            .replace(Regex("""\([^)]*\)"""), " ")
            .replace(Regex("""[^a-z\s-]"""), " ")
            .split(Regex("""\s+"""))
            .filter { it.isNotBlank() && it != "of" && it != "and" }
            .joinToString(" ") { singular(it) }

    private fun singular(word: String): String = when {
        word.length > 4 && word.endsWith("oes") -> word.dropLast(2)
        word.length > 4 && word.endsWith("ies") -> word.dropLast(3) + "y"
        word.length > 3 && word.endsWith("s") && !word.endsWith("ss") && !word.endsWith("us") -> word.dropLast(1)
        else -> word
    }

    /** The food an ingredient name refers to; the longest (most specific) name wins. */
    fun match(ingredientName: String): Food? {
        val key = key(ingredientName)
        if (key.isBlank()) return null
        val best = FOOD_PATTERNS.filter { it.second.containsMatchIn(key) }.maxByOrNull { it.first.length } ?: return null
        // "3 cups cooked short-grain rice" → cooked rice, not dry rice.
        if (Shopping.wordPattern("cooked").containsMatchIn(key)) {
            val base = listOf("rice", "pasta", "quinoa", "lentil").firstOrNull { best.third.names.contains(it) }
            if (base != null) FOODS_BY_NAME["cooked $base"]?.let { return it }
        }
        return best.third
    }

    private val LIQUID_WORDS = listOf(
        "water", "milk", "oil", "stock", "broth", "vinegar", "juice", "cream", "wine", "sauce", "buttermilk", "syrup",
    ).map(Shopping::wordPattern)

    /** Foods with a known weight per US cup, for the cups ⇄ grams converter: name and grams. */
    val cupWeights: List<Pair<String, Double>> by lazy {
        FOODS.mapNotNull { f -> f.gramsPerCup?.let { f.names.first() to it } }
            .distinctBy { it.first }
            .sortedBy { it.first }
    }

    /** Grams per cup for showing a dry ingredient by weight in metric; null for liquids and unknown foods. */
    fun metricGramsPerCup(ingredientName: String): Double? {
        val key = key(ingredientName)
        if (LIQUID_WORDS.any { it.containsMatchIn(key) } && !key.contains("sour cream") && !key.contains("cream cheese")) return null
        return match(ingredientName)?.gramsPerCup
    }

    private fun isNegligible(ingredientName: String): Boolean {
        val key = key(ingredientName)
        val negligible = NEGLIGIBLE.filter { it.second.containsMatchIn(key) }.maxOfOrNull { it.first.length } ?: return false
        val food = FOOD_PATTERNS.filter { it.second.containsMatchIn(key) }.maxOfOrNull { it.first.length } ?: 0
        // "bell pepper" is a food even though "pepper" is a seasoning: the longer match decides.
        return negligible >= food
    }

    /** Grams for an amount of a food, or null if it can't be worked out. */
    fun grams(quantity: Double, unit: String?, food: Food): Double? {
        Units.convert(quantity, unit ?: return food.gramsEach?.times(quantity), "g")?.let { return it }
        Units.convert(quantity, unit, "ml")?.let { ml -> return ml / 236.588 * (food.gramsPerCup ?: 240.0) }
        return when (unit) {
            "clove" -> quantity * (food.gramsEach ?: 5.0)
            "can" -> quantity * (food.gramsPerCan ?: 400.0)
            "stick" -> quantity * 113.0
            "slice" -> quantity * (food.gramsEach ?: 28.0)
            "piece" -> quantity * (food.gramsEach ?: 50.0)
            "head" -> quantity * (food.gramsEach?.takeIf { it > 20 } ?: 50.0)
            "pinch", "dash" -> quantity * 0.4
            "sprig" -> quantity * 1.0
            "handful" -> quantity * 30.0
            "bunch" -> quantity * 100.0
            "package" -> quantity * 250.0
            "jar" -> quantity * 300.0
            else -> null
        }
    }

    fun estimate(ingredients: List<IngredientEntity>, servings: Int?): Estimate {
        var kcal = 0.0
        var protein = 0.0
        var carbs = 0.0
        var fat = 0.0
        val notCounted = mutableListOf<String>()
        for (ing in ingredients) {
            if (isNegligible(ing.name)) continue
            val food = match(ing.name)
            val quantity = ing.quantity?.let { q -> ing.quantityMax?.let { (q + it) / 2 } ?: q }
            val g = if (food != null && quantity != null) grams(quantity, ing.unit, food) else null
            if (food == null || g == null) {
                notCounted += Shopping.displayName(ing.name)
                continue
            }
            kcal += food.kcal * g / 100
            protein += food.protein * g / 100
            carbs += food.carbs * g / 100
            fat += food.fat * g / 100
        }
        val s = servings?.takeIf { it > 0 } ?: 4
        return Estimate(
            perServing = Nutrition(
                calories = (Math.round(kcal / s / 10.0) * 10).toInt(),
                proteinGrams = Math.round(protein / s).toDouble(),
                carbsGrams = Math.round(carbs / s).toDouble(),
                fatGrams = Math.round(fat / s).toDouble(),
            ),
            servingsUsed = s,
            notCounted = notCounted.distinct(),
        )
    }
}
