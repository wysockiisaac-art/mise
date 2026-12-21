package app.mise.importer

import org.jsoup.nodes.Document
import org.jsoup.nodes.Element

/**
 * Reads recipes from pages that don't publish schema.org JSON-LD, in order of reliability:
 * 1. schema.org microdata (`itemprop="recipeIngredient"`), used by older sites;
 * 2. the markup of common recipe plugins (WP Recipe Maker, Tasty Recipes, Mediavine Create);
 * 3. lists that follow "Ingredients" and "Instructions" headings.
 */
object HtmlRecipeParser {

    fun parse(document: Document): ImportedRecipe? =
        microdata(document) ?: plugins(document) ?: headings(document)

    private fun microdata(doc: Document): ImportedRecipe? {
        val scope = doc.select("[itemtype~=(?i)schema.org/Recipe]").firstOrNull() ?: return null
        fun prop(name: String): List<Element> = scope.select("[itemprop=$name]")
        fun value(e: Element): String = e.attr("content").ifBlank { e.attr("datetime") }.ifBlank { e.text() }.trim()

        val ingredients = (prop("recipeIngredient") + prop("ingredients")).map { value(it) }.filter { it.isNotBlank() }
        val steps = prop("recipeInstructions").flatMap { el ->
            val items = el.select("li")
            if (items.isNotEmpty()) items.map { it.text().trim() } else listOf(value(el))
        }.filter { it.isNotBlank() }
        if (ingredients.isEmpty() && steps.isEmpty()) return null

        return build(
            doc,
            title = prop("name").firstOrNull()?.let(::value),
            ingredients = ingredients,
            steps = steps,
            servings = prop("recipeYield").firstOrNull()?.let(::value),
            prep = prop("prepTime").firstOrNull()?.let(::value),
            cook = prop("cookTime").firstOrNull()?.let(::value),
            total = prop("totalTime").firstOrNull()?.let(::value),
            image = prop("image").firstOrNull()?.let { it.absUrl("src").ifBlank { it.absUrl("content") } },
        )
    }

    private data class Plugin(
        val title: String,
        val ingredient: String,
        val step: String,
        val servings: String,
    )

    private val PLUGINS = listOf(
        Plugin(".wprm-recipe-name", ".wprm-recipe-ingredient", ".wprm-recipe-instruction-text", ".wprm-recipe-servings"),
        Plugin(".tasty-recipes-title", ".tasty-recipes-ingredients li", ".tasty-recipes-instructions li", ".tasty-recipes-yield"),
        Plugin(".mv-create-title", ".mv-create-ingredients li", ".mv-create-instructions li", ".mv-create-yield"),
        Plugin(".recipe-card-title", ".recipe-card-ingredients li", ".recipe-card-instructions li", ".recipe-card-servings"),
    )

    private fun plugins(doc: Document): ImportedRecipe? {
        for (p in PLUGINS) {
            val ingredients = doc.select(p.ingredient).map { it.text().trim() }.filter { it.isNotBlank() }
            val steps = doc.select(p.step).map { it.text().trim() }.filter { it.isNotBlank() }
            if (ingredients.isEmpty() || steps.isEmpty()) continue
            return build(
                doc,
                title = doc.select(p.title).firstOrNull()?.text(),
                ingredients = ingredients,
                steps = steps,
                servings = doc.select(p.servings).firstOrNull()?.text(),
            )
        }
        return null
    }

    private val INGREDIENT_HEADING = Regex("""^\s*ingredients?\b""", RegexOption.IGNORE_CASE)
    private val STEP_HEADING = Regex("""^\s*(directions?|instructions?|method|steps|preparation|how to make)\b""", RegexOption.IGNORE_CASE)

    private fun headings(doc: Document): ImportedRecipe? {
        val headings = doc.select("h1, h2, h3, h4, h5, strong, b")
        val ingredients = headings.firstOrNull { INGREDIENT_HEADING.containsMatchIn(it.text()) }?.let(::listAfter).orEmpty()
        val steps = headings.firstOrNull { STEP_HEADING.containsMatchIn(it.text()) }?.let(::listAfter).orEmpty()
        if (ingredients.isEmpty() || steps.isEmpty()) return null
        return build(doc, title = null, ingredients = ingredients, steps = steps)
    }

    /** Items of the first list that follows [heading] in the page. */
    private fun listAfter(heading: Element): List<String> {
        var node: Element? = heading
        // Climb out of wrappers such as <p><strong>Ingredients</strong></p>.
        while (node != null && node.nextElementSibling() == null && node.parent() != null) node = node.parent()
        var sibling = node?.nextElementSibling()
        var hops = 0
        while (sibling != null && hops < 6) {
            val list = if (sibling.tagName() in setOf("ul", "ol")) sibling else sibling.selectFirst("ul, ol")
            if (list != null) return list.select("li").map { it.text().trim() }.filter { it.isNotBlank() }
            sibling = sibling.nextElementSibling()
            hops++
        }
        return emptyList()
    }

    private fun build(
        doc: Document,
        title: String?,
        ingredients: List<String>,
        steps: List<String>,
        servings: String? = null,
        prep: String? = null,
        cook: String? = null,
        total: String? = null,
        image: String? = null,
    ) = ImportedRecipe(
        title = title?.trim()?.ifBlank { null }
            ?: doc.select("meta[property=og:title]").attr("content").trim().ifBlank { null }
            ?: doc.title().trim().ifBlank { JsonLdRecipeParser.UNTITLED },
        sourceUrl = doc.location().ifBlank { null },
        imageUrl = image?.ifBlank { null } ?: doc.select("meta[property=og:image]").attr("abs:content").ifBlank { null },
        servings = servings?.let { Regex("""\d+""").find(it)?.value?.toIntOrNull() },
        prepMinutes = Durations.parseIsoMinutes(prep),
        cookMinutes = Durations.parseIsoMinutes(cook),
        totalMinutes = Durations.parseIsoMinutes(total),
        ingredients = ingredients.map(IngredientParser::parse),
        steps = steps,
        tags = emptyList(),
    )

    /** The page as lines of text (headings, paragraphs, list items), for the plain-text parser. */
    fun pageLines(doc: Document): String =
        doc.select("h1, h2, h3, h4, p, li").joinToString("\n") { it.text().trim() }
}
