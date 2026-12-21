package app.mise.importer

import org.jsoup.nodes.Document
import org.jsoup.nodes.Element
import org.jsoup.nodes.TextNode

/**
 * What a recipe page's card shows but its schema.org data leaves out: the names of the
 * ingredient groups ("Korean Sauce", "For the marinade") and the author's recipe notes
 * ("Use HEAVY cream…"). Read from the recipe-card plugins most food blogs use (WP Recipe
 * Maker, Tasty Recipes, Mediavine Create) and from Allrecipes-family sites.
 */
object RecipeCardHtml {

    /** One group as the page shows it: its name (null for the unnamed first group) and how many lines it holds. */
    data class Group(val name: String?, val count: Int)

    /** The groups of the page's first recipe card, in order. Empty when the page has none or only one unnamed group. */
    fun ingredientGroups(document: Document): List<Group> {
        val groups = wprmGroups(document) ?: mediavineGroups(document) ?: tastyGroups(document) ?: dotdashGroups(document) ?: return emptyList()
        val named = groups.filter { it.count > 0 }
        return if (named.none { it.name != null }) emptyList() else named
    }

    /**
     * Ingredient lines' groups, by position: the index of each group's first line and its name.
     * Only used when the card's lines line up one-to-one with the recipe data's.
     */
    fun ingredientSections(document: Document, ingredientCount: Int): Map<Int, String> {
        val groups = ingredientGroups(document)
        if (groups.isEmpty() || groups.sumOf { it.count } != ingredientCount) return emptyMap()
        val out = mutableMapOf<Int, String>()
        var at = 0
        for (g in groups) {
            g.name?.let { out[at] = it }
            at += g.count
        }
        return out
    }

    /** The recipe card's notes as plain text, a line per paragraph or list item. Null when there are none. */
    fun notes(document: Document): String? {
        val body = NOTES.firstNotNullOfOrNull { document.selectFirst(it) } ?: return null
        val copy = body.clone()
        // The card's own "Notes" heading isn't part of them.
        copy.select("h2, h3, h4, .wprm-recipe-header, .mv-create-notes-title, script, style, button, svg").remove()
        val text = lines(copy)
            // Some editors leave markup as text ("<span data-mce-type=…>") and invisible marks behind.
            .map { it.replace(Regex("""<[^>]*>"""), "").replace(Regex("""[​﻿]"""), "").trim() }
            // "WATCH HOW TO MAKE:" points at a video the app doesn't show.
            .filterNot { it.isEmpty() || it == "•" || (it.length < 40 && VIDEO_PROMPT.containsMatchIn(it)) }
            .joinToString("\n").trim()
        return text.takeIf { it.length >= 3 }?.take(MAX_NOTES)
    }

    private val NOTES = listOf(".wprm-recipe-notes", ".tasty-recipes-notes-body", ".mv-create-notes-content", ".tasty-recipes-notes")
    private const val MAX_NOTES = 3000
    private val VIDEO_PROMPT = Regex("""(?i)^(?:•\s*)?(?:watch|video|see the video|pin (?:it|this))\b""")

    /** Paragraphs and list items as lines; list items get a bullet. */
    private fun lines(root: Element): List<String> {
        val out = mutableListOf<String>()
        val current = StringBuilder()
        fun flush() {
            val line = current.toString().replace(Regex("""\s+"""), " ").trim()
            if (line.isNotEmpty()) out += line
            current.clear()
        }
        fun walk(node: org.jsoup.nodes.Node) {
            when (node) {
                is TextNode -> current.append(node.text())
                is Element -> {
                    val tag = node.normalName()
                    val block = tag in BLOCKS
                    if (block) flush()
                    if (tag == "br") {
                        flush()
                        return
                    }
                    if (tag == "li") current.append("• ")
                    node.childNodes().forEach(::walk)
                    if (block) flush()
                }
            }
        }
        walk(root)
        flush()
        return out.filter { it != "•" }
    }

    private val BLOCKS = setOf("p", "li", "div", "ul", "ol", "h5", "h6", "blockquote")

    private fun Element.cleanText(): String? = text().trim().trimEnd(':').trim().ifEmpty { null }

    private fun wprmGroups(document: Document): List<Group>? {
        val card = document.selectFirst(".wprm-recipe-container, .wprm-recipe") ?: document
        val groups = card.select(".wprm-recipe-ingredient-group")
        if (groups.isEmpty()) return null
        return groups.map { g ->
            Group(g.selectFirst(".wprm-recipe-group-name")?.cleanText(), g.select("li.wprm-recipe-ingredient").size)
        }
    }

    private fun mediavineGroups(document: Document): List<Group>? {
        val card = document.selectFirst(".mv-create-ingredients") ?: return null
        val groups = card.select(".mv-create-ingredient-group")
        if (groups.isEmpty()) return null
        return groups.map { g ->
            Group(g.selectFirst("h4, h5, .mv-create-ingredient-group-title")?.cleanText(), g.select("li").size)
        }
    }

    /** Tasty Recipes: headings (or a bold line) between the lists, all in one body. */
    private fun tastyGroups(document: Document): List<Group>? {
        val body = document.selectFirst(".tasty-recipes-ingredients-body") ?: return null
        return headedLists(body) { it.normalName() in setOf("h4", "h5", "h6") || (it.normalName() == "p" && it.select("li").isEmpty() && it.text().isNotBlank()) }
    }

    /** Allrecipes, Southern Living, The Spruce Eats and their sister sites. */
    private fun dotdashGroups(document: Document): List<Group>? {
        val body = document.selectFirst(".mm-recipes-structured-ingredients") ?: return null
        return headedLists(body) { it.hasClass("mm-recipes-structured-ingredients__list-heading") }
    }

    private fun headedLists(body: Element, isHeading: (Element) -> Boolean): List<Group>? {
        val groups = mutableListOf<Group>()
        var name: String? = null
        for (el in body.children()) {
            when {
                el.normalName() == "ul" || el.normalName() == "ol" -> {
                    groups += Group(name, el.select("li").size)
                    name = null
                }
                isHeading(el) -> name = el.cleanText()
            }
        }
        return groups.ifEmpty { null }
    }
}
