package app.mise.domain

import org.json.JSONObject
import java.net.URLEncoder

/**
 * The second source of ingredient photos, for foods TheMealDB has no picture of: the lead photo of
 * the food's English Wikipedia article ("onion powder" → the "Onion powder" article's photo).
 */
object WikipediaPhotos {

    /** The article titles to try, most specific first, at most three. */
    fun titles(ingredient: String): List<String> {
        val base = IngredientPhotos.clean(ingredient)
            .split(Regex("""\s+(and|&)\s+""")).first()
        var words = Shopping.key(base).split(' ').filter { it.isNotBlank() }
        val titles = mutableListOf<String>()
        while (words.isNotEmpty() && titles.size < 3) {
            titles += words.joinToString(" ").replace('-', ' ').replaceFirstChar { it.uppercase() }
            // "Frozen spicy chicken nugget" → "Chicken nugget", but never past a food word, so "garlic salt"
            // doesn't become the "Salt" article, and only towards a name that still has a food word in it,
            // so "buenas cebolla" doesn't land on a town called Cebolla.
            // A describing word ("mini", "frozen") can always go: "Mini tarts" → "Tart".
            val rest = words.drop(1)
            val first = words.first()
            val canDrop = IngredientPhotos.isDescriptor(first) ||
                (!IngredientPhotos.isFood(first) && IngredientPhotos.hasFoodWord(rest))
            if (words.size > 1 && canDrop) words = rest else break
        }
        return titles
    }

    /** What the photo is remembered under: the same for "2 large eggs" and "eggs, beaten". */
    fun cacheKey(ingredient: String): String? = titles(ingredient).firstOrNull()?.lowercase()

    fun summaryUrl(title: String): String =
        "https://en.wikipedia.org/api/rest_v1/page/summary/" +
            URLEncoder.encode(title.replace(' ', '_'), "UTF-8").replace("+", "%20")

    /**
     * What to search Wikipedia for when no article has the ingredient's own name, or null when the name
     * has no food word the app knows: a search for "ajo" or "sal" finds towns and actors, not garlic.
     */
    fun searchQuery(ingredient: String): String? =
        IngredientPhotos.clean(ingredient).split(Regex("""\s+(and|&)\s+""")).first().trim()
            .takeIf { it.isNotEmpty() && IngredientPhotos.hasFoodWord(Shopping.key(it).split(' ')) }

    /** A search for the article that best fits [query], with each result's lead photo. */
    fun searchUrl(query: String): String =
        "https://en.wikipedia.org/w/api.php?action=query&format=json&formatversion=2&generator=search" +
            "&gsrnamespace=0&gsrlimit=3&prop=pageimages&piprop=thumbnail&pithumbsize=330&redirects=1&gsrsearch=" +
            URLEncoder.encode(query, "UTF-8").replace("+", "%20")

    /**
     * The photo of the best search result that is about the same food: every word of its title must be
     * in the ingredient's name, so "beef consommé" takes "Consommé" and "turkey pepperoni" takes
     * "Pepperoni", but "eggs" doesn't take "Scrambled eggs" and nothing takes "Ajo, Arizona".
     */
    fun photoFromSearch(json: String, ingredient: String): String? = runCatching {
        val words = words(ingredient)
        if (words.isEmpty()) return null
        val pages = JSONObject(json).optJSONObject("query")?.optJSONArray("pages") ?: return null
        (0 until pages.length()).map { pages.getJSONObject(it) }
            .sortedBy { it.optInt("index", Int.MAX_VALUE) }
            .firstOrNull { page ->
                val title = page.optString("title")
                !title.contains("disambiguation", ignoreCase = true) &&
                    page.optJSONObject("thumbnail") != null &&
                    words(title).let { it.isNotEmpty() && it.all { w -> w in words } }
            }
            ?.optJSONObject("thumbnail")?.optString("source")?.takeIf { it.startsWith("https://") }
    }.getOrNull()

    /** An ingredient's or title's words, folded and singular ("Tomatoes" → "tomato"). */
    private fun words(text: String): Set<String> =
        IngredientPhotos.clean(text).split(Regex("""[^a-z]+""")).filter { it.length > 2 }
            .map { Shopping.key(it).ifBlank { it } }.toSet()

    /**
     * The photo in an article summary, or null when the article has none or isn't an ordinary article
     * (a page listing several meanings of the name, for instance).
     */
    fun photoFromSummary(json: String): String? = runCatching {
        val summary = JSONObject(json)
        if (summary.optString("type") != "standard") return null
        summary.optJSONObject("thumbnail")?.optString("source")?.takeIf { it.startsWith("https://") }
    }.getOrNull()
}
