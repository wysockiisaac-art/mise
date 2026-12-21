package app.mise.importer

/**
 * Splits an ingredient line such as "1 ½ cups (360 ml) whole milk, warmed" into
 * amount (1.5), unit ("cup") and item ("whole milk, warmed (360 ml)").
 * Anything it can't read stays in the item name, and the raw line is always kept.
 */
object IngredientParser {

    private val UNICODE_FRACTIONS = mapOf(
        '½' to "1/2", '⅓' to "1/3", '⅔' to "2/3", '¼' to "1/4", '¾' to "3/4",
        '⅕' to "1/5", '⅖' to "2/5", '⅗' to "3/5", '⅘' to "4/5", '⅙' to "1/6",
        '⅚' to "5/6", '⅛' to "1/8", '⅜' to "3/8", '⅝' to "5/8", '⅞' to "7/8",
    )

    private const val NUMBER = """(?:\d+\s+\d+/\d+|\d+/\d+|\d+(?:\.\d+)?|\.\d+)"""
    private val QUANTITY = Regex("""^($NUMBER)(?:\s*(?:-|–|—|to)\s*($NUMBER))?\s*""", RegexOption.IGNORE_CASE)
    private val ARTICLE = Regex("""^(a|an|one)\s+""", RegexOption.IGNORE_CASE)
    /** "Half a cup", "quarter teaspoon", "Eighth of a teaspoon", "a third cup". */
    private val HALF = Regex("""^(?:an?\s+)?(half|quarter|third|eighth)\s+(?:of\s+)?(?:an?\s+)?""", RegexOption.IGNORE_CASE)
    private val WORD_FRACTIONS = mapOf("half" to 0.5, "quarter" to 0.25, "third" to 1.0 / 3, "eighth" to 0.125)
    private val MULTIPACK = Regex(
        """^(\d+)\s*[x×]\s*(\d+(?:\.\d+)?\s*(?:g|kg|ml|l|oz|lb)s?)\s+(?:(cans?|tins?|jars?|packs?|packets?|bottles?|cartons?|bags?|box(?:es)?)\s+)?(?:of\s+)?(.+)$""",
        RegexOption.IGNORE_CASE,
    )
    private val PARENTHETICAL = Regex("""^\(([^)]*)\)\s*""")

    /** Case-sensitive spellings, checked first: "T" is tablespoon, "t" is teaspoon. */
    private val CASE_SENSITIVE_UNITS = mapOf("T" to "tbsp", "Tbsp" to "tbsp", "t" to "tsp")

    private val UNITS: Map<String, String> = buildMap {
        fun add(canonical: String, vararg spellings: String) {
            put(canonical, canonical)
            spellings.forEach { put(it, canonical) }
        }
        add("cup", "cups", "c", "taza", "tazas")
        add("tbsp", "tablespoon", "tablespoons", "tbs", "tbl", "tbsps", "cucharada", "cucharadas", "cda", "cdas")
        add("tsp", "teaspoon", "teaspoons", "tsps", "cucharadita", "cucharaditas", "cdta", "cdtas", "cdita", "cditas")
        add("fl oz", "fluid ounce", "fluid ounces")
        add("oz", "ounce", "ounces")
        add("lb", "lbs", "pound", "pounds")
        add("g", "gram", "grams", "gr")
        add("kg", "kilogram", "kilograms", "kgs")
        add("ml", "milliliter", "milliliters", "millilitre", "millilitres", "mls")
        add("l", "liter", "liters", "litre", "litres")
        add("pint", "pints", "pt")
        add("quart", "quarts", "qt")
        add("gallon", "gallons", "gal")
        add("pinch", "pinches", "pizca", "pizcas")
        add("dash", "dashes")
        add("clove", "cloves", "diente", "dientes")
        add("can", "cans", "lata", "latas", "tin", "tins")
        add("package", "packages", "pkg", "packet", "packets", "pack", "packs", "sobre", "sobres")
        add("stick", "sticks")
        add("slice", "slices")
        add("bunch", "bunches")
        add("sprig", "sprigs", "rama", "ramas")
        add("handful", "handfuls")
        add("piece", "pieces")
        add("head", "heads")
        add("jar", "jars")
        add("bottle", "bottles")
        add("bag", "bags")
        add("box", "boxes")
        add("part", "parts")
        // "16ct hot dogs": a pack of 16.
        add("count", "ct")
        add("splash", "splashes", "chorrito", "chorritos")
    }

    fun parse(line: String): ParsedIngredient {
        val raw = line.trim()
        var rest = normalize(raw)

        var quantity: Double? = null
        var quantityMax: Double? = null

        // "4 x 400g cans chopped tomatoes" -> 4 cans of chopped tomatoes (400g).
        MULTIPACK.find(rest)?.let { m ->
            val (count, size, container, item) = m.destructured
            val unit = container.takeIf { it.isNotEmpty() }?.let { readUnit(it)?.first }
            return ParsedIngredient(count.toDouble(), null, unit, "${item.trim()} (${size.replace(" ", "")})", raw)
        }

        val q = QUANTITY.find(rest)
        if (q != null) {
            quantity = parseNumber(q.groupValues[1])
            quantityMax = q.groupValues[2].takeIf { it.isNotEmpty() }?.let(::parseNumber)
            rest = rest.substring(q.range.last + 1)
            // "1/2 a cup of soy sauce".
            ARTICLE.find(rest)?.let { if (it.value.trim().lowercase() != "one" && readUnit(rest.substring(it.range.last + 1)) != null) rest = rest.substring(it.range.last + 1) }
        } else {
            // "a pinch of salt" -> 1 pinch, "half a cup of milk" -> 0.5 cup. Only when a unit follows,
            // so "a few sprigs" style lines aren't misread.
            val article = ARTICLE.find(rest)
            val half = HALF.find(rest)
            if (half != null && readUnit(rest.substring(half.range.last + 1)) != null) {
                quantity = WORD_FRACTIONS[half.groupValues[1].lowercase()]
                rest = rest.substring(half.range.last + 1)
            } else if (article != null && readUnit(rest.substring(article.range.last + 1)) != null) {
                quantity = 1.0
                rest = rest.substring(article.range.last + 1)
            }
        }

        // "1 (14 oz) can tomatoes": keep the size note, move it to the end.
        val suffixes = mutableListOf<String>()
        PARENTHETICAL.find(rest)?.let {
            suffixes += it.value.trim()
            rest = rest.substring(it.range.last + 1)
        }

        var unit: String? = null
        if (quantity != null) {
            readUnit(rest)?.let { (canonical, length) ->
                unit = canonical
                rest = rest.substring(length).trimStart()
            }
        }

        PARENTHETICAL.find(rest)?.let {
            suffixes += it.value.trim()
            rest = rest.substring(it.range.last + 1)
        }

        rest = rest.removePrefix("of ").removePrefix("de ").trim().trimStart(',', ' ')
        val name = (listOf(rest) + suffixes).filter { it.isNotBlank() }.joinToString(" ").ifBlank { raw }

        return ParsedIngredient(quantity, quantityMax, unit, name, raw)
    }

    /** Returns the canonical unit and how many characters of [text] it used, or null. */
    private fun readUnit(text: String): Pair<String, Int>? {
        // Two-word unit first.
        val twoWords = Regex("""^(fl\.?\s*oz\.?|fluid\s+ounces?)(?=\s|$|,)""", RegexOption.IGNORE_CASE).find(text)
        if (twoWords != null) return "fl oz" to twoWords.value.length

        val word = Regex("""^([A-Za-z]+)\.?(?=\s|$|,|\))""").find(text) ?: return null
        val token = word.groupValues[1]
        val canonical = CASE_SENSITIVE_UNITS[token] ?: UNITS[token.lowercase()] ?: return null
        return canonical to word.value.length
    }

    private fun normalize(text: String): String {
        val sb = StringBuilder()
        for (ch in text) {
            val frac = UNICODE_FRACTIONS[ch]
            if (frac != null) {
                // "1½" -> "1 1/2"
                if (sb.isNotEmpty() && sb.last().isDigit()) sb.append(' ')
                sb.append(frac)
            } else {
                sb.append(
                    when (ch) {
                        '⁄' -> '/'
                        // Non-breaking and thin spaces, which captions keep and \s doesn't match.
                        ' ', ' ', ' ', ' ', ' ' -> ' '
                        else -> ch
                    },
                )
            }
        }
        return sb.toString()
            .replace(Regex("""\s+"""), " ")
            // "1 and half packs", "2 and a half cups" -> "1 1/2", "2 1/2".
            .replace(Regex("""\b(\d+)\s+and\s+(?:a\s+)?half\b""", RegexOption.IGNORE_CASE), "$1 1/2")
            .trim()
            .trimStart('-', '•', '*', '·', ' ')
    }

    private fun parseNumber(text: String): Double? {
        val parts = text.trim().split(Regex("""\s+"""))
        var total = 0.0
        for (part in parts) {
            total += if (part.contains('/')) {
                val (num, den) = part.split('/').map { it.toDoubleOrNull() ?: return null }
                if (den == 0.0) return null
                num / den
            } else {
                part.toDoubleOrNull() ?: return null
            }
        }
        return total
    }
}
