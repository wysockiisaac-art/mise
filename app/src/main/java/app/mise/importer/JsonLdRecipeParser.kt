package app.mise.importer

import org.json.JSONArray
import org.json.JSONObject
import org.json.JSONTokener
import org.jsoup.Jsoup
import org.jsoup.nodes.Document

/**
 * Reads the schema.org Recipe data that most recipe sites embed in their pages
 * (`<script type="application/ld+json">`). This is the cheap, accurate path;
 * pages without it fall back to [HtmlRecipeParser] and the plain-text parser.
 *
 * The same reader handles recipe files exported from Simmer, which use the same format.
 */
object JsonLdRecipeParser {

    fun parse(document: Document): ImportedRecipe? {
        val recipe = document.select("script[type=application/ld+json]")
            .asSequence()
            .mapNotNull { parseJson(it.data()) }
            .mapNotNull { findRecipes(it, depth = 0).firstOrNull() }
            .firstOrNull()
            ?: return null

        val pageUrl = document.location().ifBlank { null }
        val parsed = parseRecipeObject(recipe, pageUrl)
        return parsed.copy(
            // The recipe card shows group names and notes that the recipe data leaves out.
            ingredientSections = RecipeCardHtml.ingredientSections(document, parsed.ingredients.size),
            notes = RecipeCardHtml.notes(document),
            title = parsed.title.takeIf { it != UNTITLED }
                ?: document.select("meta[property=og:title]").attr("content").trim().ifBlank { null }
                ?: document.title().trim().ifBlank { UNTITLED },
            imageUrl = parsed.imageUrl
                ?: document.select("meta[property=og:image]").attr("abs:content").ifBlank { null },
        )
    }

    /** Every Recipe object in a JSON-LD document or file (a single recipe, an array or an @graph). */
    fun allRecipes(json: String): List<JSONObject> = parseJson(json)?.let { findRecipes(it, depth = 0) }.orEmpty()

    fun parseRecipeObject(recipe: JSONObject, pageUrl: String?): ImportedRecipe {
        val ingredientLines = stringList(recipe.opt("recipeIngredient") ?: recipe.opt("ingredients"))
            .map(::clean)
            .filter { it.isNotBlank() }

        val tags = (
            stringList(recipe.opt("recipeCategory")) +
                stringList(recipe.opt("recipeCuisine")) +
                stringList(recipe.opt("keywords")).flatMap { it.split(',') }
            )
            .map { clean(it) }
            .filter { it.isNotBlank() && it.length <= 24 }
            .distinctBy { it.lowercase() }
            .take(6)

        val (steps, stepSections) = instructionsWithSections(recipe.opt("recipeInstructions"))
        val prep = Durations.parseIsoMinutes(recipe.optString("prepTime"))
        // Some sites (WP Recipe Maker's "custom time") put the cooking time in performTime.
        val cook = Durations.parseIsoMinutes(recipe.optString("cookTime")) ?: Durations.parseIsoMinutes(recipe.optString("performTime"))
        return ImportedRecipe(
            title = clean(recipe.optString("name")).ifBlank { UNTITLED },
            sourceUrl = pageUrl ?: recipe.optString("url").takeIf { it.startsWith("http") },
            imageUrl = imageUrl(recipe.opt("image")),
            servings = servings(recipe.opt("recipeYield") ?: recipe.opt("yield")),
            yieldText = yieldText(recipe.opt("recipeYield") ?: recipe.opt("yield")),
            prepMinutes = prep,
            cookMinutes = cook,
            // Some sites give prep and cook but no total.
            totalMinutes = Durations.parseIsoMinutes(recipe.optString("totalTime")) ?: if (prep != null && cook != null) prep + cook else null,
            ingredients = ingredientLines.map(IngredientParser::parse),
            steps = steps,
            tags = tags,
            nutrition = nutrition(recipe.optJSONObject("nutrition")),
            stepSections = stepSections,
        )
    }

    const val UNTITLED = "Untitled recipe"

    private fun parseJson(text: String): Any? = try {
        // Some sites put a trailing semicolon after the block.
        JSONTokener(text.trim().removeSuffix(";")).nextValue()
    } catch (e: Exception) {
        null
    }

    /** Finds objects whose @type is Recipe, looking through @graph, arrays and nested objects. */
    private fun findRecipes(node: Any?, depth: Int): List<JSONObject> {
        if (depth > 6) return emptyList()
        return when (node) {
            is JSONObject ->
                if (isRecipe(node.opt("@type"))) {
                    listOf(node)
                } else {
                    node.keys().asSequence().toList().flatMap { findRecipes(node.opt(it), depth + 1) }
                }
            is JSONArray -> (0 until node.length()).flatMap { findRecipes(node.opt(it), depth + 1) }
            else -> emptyList()
        }
    }

    private fun isRecipe(type: Any?): Boolean = when (type) {
        is String -> type.substringAfterLast('/').substringAfterLast(':').equals("Recipe", ignoreCase = true)
        is JSONArray -> (0 until type.length()).any { isRecipe(type.opt(it)) }
        else -> false
    }

    /** Every picture the page's Recipe data names: the recipe's own photos, then each step's. */
    fun images(document: Document): List<String> =
        document.select("script[type=application/ld+json]")
            .flatMap { allRecipes(it.data()) }
            .flatMap { imageUrls(it.opt("image")) + stepImages(it.opt("recipeInstructions"), depth = 0) }

    private fun imageUrls(node: Any?): List<String> = when (node) {
        is String -> listOf(node).filter { it.isNotBlank() }
        is JSONArray -> (0 until node.length()).flatMap { imageUrls(node.opt(it)) }
        is JSONObject -> listOf(node.optString("url").ifBlank { node.optString("contentUrl") }.ifBlank { node.optString("@id") })
            .filter { it.isNotBlank() }
        else -> emptyList()
    }

    private fun stepImages(node: Any?, depth: Int): List<String> = if (depth > 4) emptyList() else when (node) {
        is JSONArray -> (0 until node.length()).flatMap { stepImages(node.opt(it), depth + 1) }
        is JSONObject -> imageUrls(node.opt("image")) + stepImages(node.opt("itemListElement"), depth + 1)
        else -> emptyList()
    }

    /**
     * The recipe's photo at its largest. WordPress sites list several crops of one photo, often
     * thumbnails first ("onion-225x225.jpg", "onion-260x195.jpg", "onion.jpg"): the uncropped
     * original, or else the biggest crop, makes the cover.
     */
    private fun imageUrl(node: Any?): String? {
        val urls = imageUrls(node)
        if (urls.size <= 1) return urls.firstOrNull()
        fun area(url: String): Long? =
            SIZE_SUFFIX.find(url.substringBefore('?'))?.destructured?.let { (w, h) -> w.toLong() * h.toLong() }
        val sameStem = urls.map { it.substringBefore('?').replace(SIZE_SUFFIX, "") }.distinct().size == 1
        if (!sameStem) return urls.first()
        return urls.firstOrNull { area(it) == null } ?: urls.maxByOrNull { area(it) ?: 0L }
    }

    private val SIZE_SUFFIX = Regex("""-(\d{2,4})x(\d{2,4})(?=\.\w+$)""")

    /**
     * Servings from recipeYield. A yield that's only an amount of food ("1 quart", "4 cups")
     * gives no servings; ["15", "2 loaves"] gives 15.
     */
    private fun servings(node: Any?): Int? = when (node) {
        is Number -> node.toInt().takeIf { it > 0 }
        is String -> if (MEASURED_YIELD.containsMatchIn(node)) null else Regex("""\d+""").find(node)?.value?.toIntOrNull()?.takeIf { it > 0 }
        is JSONArray -> (0 until node.length()).firstNotNullOfOrNull { servings(node.opt(it)) }
        else -> null
    }

    /** "12 sliders" from ["12", "12 sliders"]; null when the yield only counts servings ("4", "4 servings", "Serves 4"). */
    fun yieldText(node: Any?): String? {
        val texts = when (node) {
            is String -> listOf(node)
            is JSONArray -> (0 until node.length()).mapNotNull { node.opt(it) as? String }
            else -> emptyList()
        }
        return texts.asSequence()
            .map { clean(it).replace(SERVINGS_PART, "").trim().trim(',', ';').trim() }
            .firstOrNull { it.any(Char::isLetter) && !JUST_SERVINGS.matches(it) }
            ?.take(60)
    }

    private val SERVINGS_PART = Regex("""(?i),?\s*\b\d+\s*(?:serving\(s\)|(?:servings?|portions?)\b)|^\s*(?:serves|servings?)\s*:?\s*\d+\s*,?""")
    private val JUST_SERVINGS = Regex("""(?i)^\s*(?:\d+\s*)?(?:servings?|serving\(s\)|people|persons?|portions?)?\s*$""")
    private val MEASURED_YIELD = Regex("""(?i)^\s*[\d½¼¾⅓⅔./\s-]+\s*(?:cups?|quarts?|qts?|pints?|gallons?|liters?|litres?|l|ml|oz|ounces?|fl\.? oz|lbs?|pounds?|g|grams?|kg)\b""")

    private fun nutrition(node: JSONObject?): Nutrition? {
        if (node == null) return null
        fun number(key: String): Double? =
            Regex("""\d+(?:\.\d+)?""").find(node.optString(key))?.value?.toDoubleOrNull()
        // Milligrams are sometimes given in grams ("0.5 g" of sodium).
        fun milligrams(key: String): Double? {
            val text = node.optString(key)
            val value = number(key) ?: return null
            return if (Regex("""(?i)\d\s*g\b""").containsMatchIn(text) && !text.contains("mg", ignoreCase = true)) value * 1000 else value
        }
        return Nutrition(
            calories = number("calories")?.toInt(),
            proteinGrams = number("proteinContent"),
            carbsGrams = number("carbohydrateContent"),
            fatGrams = number("fatContent"),
            saturatedFatGrams = number("saturatedFatContent"),
            fiberGrams = number("fiberContent"),
            sugarGrams = number("sugarContent"),
            sodiumMg = milligrams("sodiumContent"),
            cholesterolMg = milligrams("cholesterolContent"),
        ).takeUnless { it.isEmpty }
    }

    /**
     * Flattens strings, HowToStep objects and HowToSection groups into plain step text, plus the named HowToSection groups they're in: the index of each group's
     * first step and its name. A single group around every step isn't worth showing.
     */
    private fun instructionsWithSections(node: Any?): Pair<List<String>, Map<Int, String>> {
        val out = mutableListOf<String>()
        val sections = mutableMapOf<Int, String>()
        fun walk(n: Any?) {
            when (n) {
                is String -> out += splitInstructionText(n).filter { it.isNotBlank() }
                is JSONArray -> for (i in 0 until n.length()) walk(n.opt(i))
                is JSONObject -> {
                    val items = n.opt("itemListElement")
                    if (items != null && items != JSONObject.NULL) {
                        val name = clean(n.optString("name"))
                        val start = out.size
                        walk(items)
                        if (name.isNotBlank() && out.size > start) sections[start] = name
                    } else {
                        val text = clean(n.optString("text")).ifBlank { clean(n.optString("name")) }
                        if (text.isNotBlank()) out += text
                    }
                }
            }
        }
        walk(node)
        val useful = if (sections.size == 1 && sections.keys.single() == 0) emptyMap() else sections
        return out to useful
    }

    private fun splitInstructionText(text: String): List<String> {
        if (text.contains("<li", ignoreCase = true)) {
            return Jsoup.parse(text).select("li").map { it.text().trim() }
        }
        return text.split(Regex("""\r?\n+""")).map(::clean)
    }

    private fun stringList(node: Any?): List<String> = when (node) {
        is String -> listOf(node)
        is JSONArray -> (0 until node.length()).mapNotNull { node.opt(it) as? String }
        else -> emptyList()
    }

    /** Decodes HTML entities and strips any tags. */
    private fun clean(text: String): String =
        if (text.isBlank() || text == "null") "" else Jsoup.parse(text).text().trim()
}

object Durations {
    private val ISO = Regex(
        """^P(?:(\d+(?:\.\d+)?)D)?(?:T(?:(\d+(?:\.\d+)?)H)?(?:(\d+(?:\.\d+)?)M)?(?:(\d+(?:\.\d+)?)S)?)?$""",
        RegexOption.IGNORE_CASE,
    )

    /** "P0Y0M0DT0H35M0.000S", from older WordPress plugins: years and months before the days. */
    private val ISO_WITH_YEARS = Regex("""^P(?:\d+Y)?(?:\d+M)?(?=\d+D|T|$)""", RegexOption.IGNORE_CASE)
    /** "20 minutes", "1 hour 30 mins", "1 hr", "45 min": what some sites write instead of ISO. */
    private val PLAIN = Regex(
        """^(?:(\d+(?:\.\d+)?)\s*(?:h|hrs?|hours?))?\s*(?:and\s*)?(?:(\d+(?:\.\d+)?)\s*(?:m|mins?|minutes?))?$""",
        RegexOption.IGNORE_CASE,
    )

    /** "PT1H30M" -> 90. Returns null for blank, zero or unreadable values. */
    fun parseIsoMinutes(value: String?): Int? {
        val raw = value?.trim().orEmpty()
        if (raw.isEmpty() || raw == "null") return null
        if (!raw.startsWith("P", ignoreCase = true)) return parsePlain(raw)
        // Years and months never matter for a recipe and only get in the way of the "M" for minutes.
        val text = raw.replaceFirst(ISO_WITH_YEARS, "P").replace(Regex("""\s+"""), "")
        val m = ISO.find(text) ?: return null
        val (d, h, min, s) = m.destructured
        val minutes = (d.toDoubleOrNull() ?: 0.0) * 1440 +
            (h.toDoubleOrNull() ?: 0.0) * 60 +
            (min.toDoubleOrNull() ?: 0.0) +
            (s.toDoubleOrNull() ?: 0.0) / 60
        return minutes.toInt().takeIf { it > 0 }
    }

    private fun parsePlain(text: String): Int? {
        val m = PLAIN.matchEntire(text) ?: return null
        val (h, min) = m.destructured
        if (h.isEmpty() && min.isEmpty()) return null
        return ((h.toDoubleOrNull() ?: 0.0) * 60 + (min.toDoubleOrNull() ?: 0.0)).toInt().takeIf { it > 0 }
    }

    /** 90 -> "PT1H30M", for exports. */
    fun toIso(minutes: Int?): String? {
        if (minutes == null || minutes <= 0) return null
        val h = minutes / 60
        val m = minutes % 60
        return "PT" + (if (h > 0) "${h}H" else "") + (if (m > 0) "${m}M" else "")
    }
}
