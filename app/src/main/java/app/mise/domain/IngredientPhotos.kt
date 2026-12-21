package app.mise.domain

import java.net.URLEncoder
import java.text.Normalizer

/**
 * Finds the TheMealDB ingredient photo for an ingredient: "2 large eggs" → "Eggs",
 * "unsweetened cocoa powder" → "Cocoa Powder". [names] is the list of ingredients TheMealDB has
 * pictures for (bundled as an asset). Returns null when nothing fits, rather than a loose guess:
 * "spicy chicken nuggets" gets no photo instead of a roast chicken.
 */
class IngredientPhotos(names: Collection<String>) {

    private val byLower: Map<String, String> = names.associateBy { fold(it.trim()) }

    /**
     * Shopping keys of TheMealDB's names. When several share a key the shortest wins, so "water" is
     * "Water", not "Boiling Water", and "tomato" is "Tomato", not "Tomatoes".
     */
    private val byKey: Map<String, String> = names
        .map { it.trim() }
        .filter { Shopping.key(fold(it)).isNotBlank() }
        .groupBy { Shopping.key(fold(it)) }
        .mapValues { (_, same) -> same.minWith(compareBy<String> { it.length }.thenBy { it }) }

    /** TheMealDB's name for [ingredient], or null when it has no photo that fits. */
    fun match(ingredient: String): String? {
        val base = clean(ingredient)
        if (base.isEmpty()) return null
        byLower[base]?.let { return it }

        // "salt and pepper" → "salt": only once the whole name has failed.
        val firstOfPair = base.split(Regex("""\s+(and|&)\s+""")).first()
        val candidates = if (firstOfPair != base) listOf(base, firstOfPair) else listOf(base)
        for (candidate in candidates) {
            val key = Shopping.key(candidate).split(' ').filter { it.isNotBlank() }
            // "salmon fillets" → "salmon": the cut or form isn't what the photo needs to show.
            val forms = if (key.size > 1 && key.last() in FORMS) listOf(key, key.dropLast(1)) else listOf(key)
            // Whole names first, so "elbow macaroni noodles" finds "Macaroni" before "Noodles".
            for (form in forms) lookup(form.joinToString(" "))?.let { return it }
            for (form in forms) {
                var words = form
                while (words.isNotEmpty()) {
                    lookup(words.joinToString(" "))?.let { return it }
                    // Drop a leading word that only describes ("roma", "boston", "unsweetened"), never
                    // a food word, so "chicken nugget" doesn't fall back to "nugget" or "chicken".
                    if (words.size > 1 && !isFood(words.first())) words = words.drop(1) else break
                }
            }
        }
        return null
    }

    private fun lookup(key: String): String? =
        byKey[key]
            ?: SYNONYMS[key]?.let { byKey[it] }
            ?: key.replace("chili", "chilli").takeIf { it != key }?.let { byKey[it] }

    companion object {
        const val ASSET = "mealdb-ingredients.txt"

        /**
         * The food in an ingredient line, lower case and without accents: "Juice of 1 lemon, plus
         * wedges" → "lemon", "butter or margarine" → "butter".
         */
        fun clean(ingredient: String): String {
            var text = fold(ingredient)
                .replace(Regex("""\([^)]*\)"""), " ")
                .substringBefore(',')
                .substringBefore(" - ") // "eggs - beaten"
                .replace(Regex("""\s+(for (garnish|serving|topping|dipping|the \w+)|to (serve|taste|garnish)|as needed|from the \w+)\b.*"""), "")
                .split(Regex("""\s+or\s+""")).first()
                .replace(Regex("""\s+"""), " ")
                .trim()
            // Spanish names, common in TikTok recipes: whole phrases first, then single words.
            SPANISH_PHRASES.forEach { (es, en) -> text = text.replace(Regex("""\b$es\b"""), en) }
            text = text.split(' ').joinToString(" ") { SPANISH_WORDS[it] ?: it }
            return text.replace(FILLER, "").replace(Regex("""\s+"""), " ").trim()
        }

        private val SPANISH_PHRASES = listOf(
            "pizca de" to "pinch of", "aceite de oliva" to "olive oil", "harina de garbanzos?" to "chickpea flour",
            "harina de maiz" to "cornmeal", "azucar morena" to "brown sugar", "ajo en polvo" to "garlic powder",
            "cebolla en polvo" to "onion powder", "queso crema" to "cream cheese", "crema de leche" to "heavy cream",
        )

        private val SPANISH_WORDS = mapOf(
            "sal" to "salt", "ajo" to "garlic", "cebolla" to "onion", "cebollas" to "onions", "aceite" to "oil",
            "manteca" to "butter", "mantequilla" to "butter", "harina" to "flour", "azucar" to "sugar",
            "huevo" to "egg", "huevos" to "eggs", "leche" to "milk", "mayonesa" to "mayonnaise",
            "bicarbonato" to "baking soda", "garbanzos" to "chickpeas", "limon" to "lemon", "tomate" to "tomato",
            "tomates" to "tomatoes", "pimienta" to "pepper", "queso" to "cheese", "pollo" to "chicken",
            "arroz" to "rice", "patata" to "potato", "patatas" to "potatoes", "maiz" to "corn", "agua" to "water",
            "perejil" to "parsley", "canela" to "cinnamon", "vainilla" to "vanilla", "nata" to "cream",
            "cerdo" to "pork", "atun" to "tuna", "zanahoria" to "carrot", "zanahorias" to "carrots",
            "pimenton" to "paprika", "comino" to "cumin", "levadura" to "yeast", "miel" to "honey",
            "vinagre" to "vinegar", "lechuga" to "lettuce", "aguacate" to "avocado", "frijoles" to "beans",
            "lentejas" to "lentils", "espinaca" to "spinach", "espinacas" to "spinach", "champinones" to "mushrooms",
            "evoo" to "extra virgin olive oil",
        )

        /** A word that names a food ("chicken"), as opposed to one that only describes it ("spicy"). */
        fun isFood(word: String): Boolean = word !in DESCRIPTORS && word in Shopping.FOOD_WORDS

        /** A word that only describes a food: "spicy", "frozen", "white". */
        fun isDescriptor(word: String): Boolean = word in DESCRIPTORS

        /** Lower case without accents, so "Gruyère" and "gruyere" meet. */
        private fun fold(text: String): String =
            Normalizer.normalize(text, Normalizer.Form.NFD).replace(Regex("""\p{Mn}+"""), "").lowercase()

        /** True when any of [words] names a food the aisle rules know: "chicken nugget", but not "cebolla" alone. */
        fun hasFoodWord(words: List<String>): Boolean = words.any { isFood(it) }

        /** Leading measures that aren't the food: "handful of parsley", "can of pumpkin puree", "juice of 1 lemon". */
        private val FILLER = Regex(
            """^(a |an |some )?(big |small |large )?(handful|pinch|dash|splash|sprinkle|drizzle|squeeze|knob|bunch|can|tin|jar|box|bag|packet|pack|each|juice|zest)( of)?\s+([0-9½¼¾⅓⅔/.]+\s+|half an? |an? )?""",
        )

        /** Cuts and forms dropped from the end when the full name has no photo. */
        private val FORMS = setOf("fillet", "slice", "piece", "chunk", "strip", "cube", "wedge", "floret", "noodle", "cheese")

        /** The small (100 px) cut-out photo for one of TheMealDB's ingredient names. */
        fun photoUrl(mealDbName: String): String =
            "https://www.themealdb.com/images/ingredients/" +
                URLEncoder.encode(mealDbName, "UTF-8").replace("+", "%20") + "-small.png"

        /** Words that only describe the food, safe to drop from the front of a name. */
        private val DESCRIPTORS = setOf(
            "unsweetened", "sweetened", "spicy", "mild", "frozen", "dried", "dry", "organic", "natural", "plain",
            "low-fat", "fat-free", "reduced-fat", "light", "unsalted", "salted", "kosher", "fine", "coarse", "pure",
            "instant", "lean", "free-range", "baby", "mini", "good", "quality", "store-bought", "homemade",
            "canned", "tinned", "firm", "soft", "thick", "thin", "sharp", "aged", "simple", "nonfat",
            // Colours and kinds: the aisle rules list them inside phrases ("white pepper", "sweet potato"),
            // but alone they only describe. Whole names are always tried first, so "sweet potato" still matches.
            "white", "black", "red", "green", "yellow", "brown", "purple", "sweet", "italian", "dark",
        )

        /** Our wording (as a shopping key) → TheMealDB's (as a shopping key). */
        private val SYNONYMS = mapOf(
            "corn starch" to "cornstarch",
            "corn flour" to "cornstarch",
            "sesame oil" to "sesame seed oil",
            "toasted sesame oil" to "sesame seed oil",
            "chili flake" to "red pepper flake",
            "chilli flake" to "red pepper flake",
            "red chili flake" to "red chilli flake",
            "rice wine vinegar" to "rice vinegar",
            "scallion" to "spring onion",
            "green onion" to "spring onion",
            "all-purpose flour" to "plain flour",
            "all purpose flour" to "plain flour",
            "confectioner sugar" to "icing sugar",
            "confectioners sugar" to "icing sugar",
            "garlic clove" to "garlic",
            "clove garlic" to "garlic",
            "heavy whipping cream" to "heavy cream",
            "whipping cream" to "heavy cream",
            "baking soda" to "bicarbonate soda",
            "corn" to "sweetcorn",
            "corn kernel" to "sweetcorn",
            "ketchup" to "tomato ketchup",
            "mayo" to "mayonnaise",
            "chicken broth" to "chicken stock",
            "beef broth" to "beef stock",
            "vegetable broth" to "vegetable stock",
            "bone broth" to "beef stock",
            "tomato paste" to "tomato puree",
            "roma tomato" to "plum tomato",
            "flat leaf parsley" to "parsley",
            "flat-leaf parsley" to "parsley",
            "leaf parsley" to "parsley",
            "skirt steak" to "skirty steak",
            "sub roll" to "bread roll",
            "hoagie roll" to "bread roll",
            "roll" to "bread roll",
            "elbow macaroni" to "macaroni",
            "cheddar" to "cheddar cheese",
            "pickle" to "dill pickle",
            "sharp cheddar" to "cheddar cheese",
            "vanilla essence" to "vanilla extract",
            "lamb chop" to "lamb loin chop",
            "pork belly" to "pork belly slice",
        )
    }
}
