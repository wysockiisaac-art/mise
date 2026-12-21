package app.mise.importer

/**
 * Some slideshows are a set of meals, one per picture: every slide repeats the series heading
 * ("$10 Dinners", "Lazy Mom Dinners") in the largest letters, then names its dish ("Chicken Parm
 * Nuggets- $10.21") a size smaller, above pictures of what goes in it. Each such slide becomes
 * its own recipe.
 *
 * Text recognition doesn't return a slide's text top to bottom, and product packaging repeats
 * across slides too ("Great Value"), so headings are found by letter size and position.
 */
object SlideRecipes {

    /** A line of recognised text: where it starts and how tall its letters are, in pixels. */
    data class Line(val text: String, val top: Int, val left: Int, val height: Int)

    /** A slide's recognised text: [blocks] each joined into one string, and the [lines] with positions. */
    data class Slide(val imageUrl: String, val blocks: List<String>, val lines: List<Line> = emptyList())

    /** "- $10.21", "$.74", "-$9.90 For the rice $1.92": a price, and anything after it. */
    private val PRICE_ON = Regex("""\s*[-–—:]?\s*\$\s*\d*[.,]?\d+.*$""")
    private val ONLY_PRICE = Regex("""^\s*[-–—]?\s*\$\s*\d*[.,]?\d+\s*$""")
    /** Instructions written on a slide ("Chop those pickles…") aren't dish names. */
    private val STEP_START = Regex(
        """^(?i:mix|add|stir|bake|place|preheat|combine|cook|whisk|pour|heat|serve|fold|blend|melt|sprinkle|boil|simmer|fry|chop|""" +
            """put|remove|transfer|toss|cover|beat|let|set|top|layer|season|slice|cut|enjoy|spread|dip|roll|drain|like|follow)\b""",
    )

    private fun key(text: String) = text.lowercase().replace(Regex("""[^\p{L}\p{N}$]+"""), " ").trim()

    private fun ignorable(line: Line) = ONLY_PRICE.matches(line.text) || line.text.trimStart().startsWith("@") || key(line.text).isEmpty()

    /** The slide's heading: its largest text (the topmost, if two are as large). */
    private fun headingOf(slide: Slide): Line? =
        slide.lines.filterNot(::ignorable).maxWithOrNull(compareBy<Line> { it.height }.thenByDescending { it.top })

    /**
     * The recipes in [slides], or an empty list when the slideshow isn't a set of meals (a single
     * recipe told across slides, or slides without a shared heading).
     */
    fun split(slides: List<Slide>, post: ImportedRecipe): List<ImportedRecipe> {
        if (slides.size < 2) return emptyList()
        val headings = slides.associateWith(::headingOf)
        // The series heading: the largest text on at least two slides.
        val series = headings.values.mapNotNull { it?.let { h -> key(h.text) } }
            .groupingBy { it }.eachCount().maxByOrNull { it.value }
            ?.takeIf { it.value >= 2 }?.key ?: return emptyList()

        val recipes = slides.mapNotNull { slide ->
            val heading = headings[slide]?.takeIf { key(it.text) == series } ?: return@mapNotNull null
            val (name, nameLines) = dishName(slide, heading) ?: return@mapNotNull null
            // Everything but the heading and the name's own lines; packaging that shares a word
            // with the name ("BROCCOLI" under "Cheddar Broccoli Sausage") stays.
            val nameKeys = nameLines.map { key(it.text) }
            val labels = slide.blocks.filterNot { block ->
                val k = key(block)
                block.trimStart().startsWith("@") || k.contains(series) || nameKeys.any { it.isNotEmpty() && k.contains(it) }
            }
            val ingredients = SlideIngredients.pick(labels)
            post.copy(
                title = name,
                imageUrl = slide.imageUrl,
                postImages = listOf(slide.imageUrl),
                ingredients = ingredients.map(IngredientParser::parse),
                steps = emptyList(),
                servings = null,
                prepMinutes = null,
                cookMinutes = null,
                totalMinutes = null,
                nutrition = null,
            )
        }.distinctBy { key(it.title) }
        // A set of meals shows the products on its slides; at least two must be readable. Then a
        // slide whose packaging didn't read well still comes in, for the cook to fill in.
        return if (recipes.count { it.ingredients.size >= 2 } >= 2) recipes else emptyList()
    }

    /**
     * The dish's name: the largest text below the heading, standing out from the packaging,
     * with a second line of the same size joined on ("Lazy Chicken" / "Quesadillas- $10.97").
     */
    private fun dishName(slide: Slide, heading: Line): Pair<String, List<Line>>? {
        val below = slide.lines.filter { it.top > heading.top && !ignorable(it) && key(it.text) != key(heading.text) }
        // Packaging's small print sets the scale; the name must stand out from it.
        val typical = slide.lines.map { it.height }.sorted().let { it[it.size / 4] }
        // The first large text under the heading; a brand logo further down can be larger still ("JACK DANIEL'S").
        val main = below.filter { it.height >= heading.height * 0.3 && it.height >= typical * 1.3 }.minByOrNull { it.top }
            ?: return null
        if (main.top > heading.top + heading.height * 4) return null
        val parts = below
            .filter { kotlin.math.abs(it.height - main.height) <= main.height * 0.2 && kotlin.math.abs(it.top - main.top) <= main.height * 1.8 }
            .sortedWith(compareBy<Line> { it.top / (main.height / 2).coerceAtLeast(1) }.thenBy { it.left })
        val name = parts.joinToString(" ") { it.text }.replace(PRICE_ON, "").trim().trimEnd('-', '–', '—', ':').trim()
        val words = name.split(Regex("""\s+"""))
        val valid = words.size in 1..7 && name.count { it.isLetter() } >= 3 && !STEP_START.containsMatchIn(name) &&
            !name.endsWith("...") && !name.endsWith("…")
        return if (valid) name to parts else null
    }
}
