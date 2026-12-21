package app.mise.domain

/**
 * Groups inside a recipe's ingredients or steps, such as "For the sauce" or "Dough".
 *
 * Saved ingredients and steps each carry their group's name (null when ungrouped). In a
 * [app.mise.data.RecipeDraft] the lines are plain text, so a group starts with a header line
 * made by [header]; every line after it belongs to that group until the next header.
 */
object Sections {
    private const val PREFIX = "## "

    /** The draft line that starts a group. A blank name ends the current group. */
    fun header(name: String): String = PREFIX + name

    /** The name as typed, for editing (spaces kept). */
    fun editableName(line: String): String = line.removePrefix(PREFIX.trimEnd()).removePrefix(" ")

    fun isHeader(line: String): Boolean = line.startsWith(PREFIX.trimEnd())

    /** The group's name from a header line. */
    fun name(line: String): String = line.removePrefix(PREFIX.trimEnd()).trim()

    /** "Crispy pork:", "For the sauce:", "Frosting:" — a label between ingredient lines. */
    private val LABEL = Regex("""^[\p{L}'’&/()\- ]{2,40}:$""")

    /** "For the dressing", "Para la salsa." */
    private val FOR_THE = Regex("""^(?:for|para)\s+(?:the|el|la|los|las)\s+[\p{L}'’&/\- ]{2,30}[.:]?$""", RegexOption.IGNORE_CASE)

    /** True when an imported line labels a group rather than naming an ingredient. */
    fun looksLikeHeader(line: String): Boolean {
        val text = line.trim()
        if (text.isEmpty() || text.any { it.isDigit() }) return false
        if (text.trimEnd(':', '.').split(Regex("""\s+""")).size > 5) return false
        return LABEL.matches(text) || FOR_THE.matches(text)
    }

    /** "For the sauce:" → "For the sauce". */
    fun labelName(line: String): String = line.trim().trimEnd(':', '.').trim()

    /**
     * Imported ingredient lines with group labels turned into header lines. A label only
     * counts when an ingredient follows it.
     */
    fun markHeaders(lines: List<String>): List<String> = lines.mapIndexed { i, line ->
        val next = lines.drop(i + 1).firstOrNull { it.isNotBlank() }
        if (next != null && looksLikeHeader(line) && !looksLikeHeader(next)) header(labelName(line)) else line
    }

    /**
     * Draft lines turned into items, each with the name of the group it's in. Blank lines and
     * groups with nothing in them are dropped.
     */
    fun <T> assign(lines: List<String>, make: (text: String, section: String?) -> T): List<T> {
        var section: String? = null
        val out = mutableListOf<T>()
        for (line in lines) {
            if (isHeader(line)) {
                section = name(line).ifEmpty { null }
                continue
            }
            val text = line.trim()
            if (text.isNotEmpty()) out += make(text, section)
        }
        return out
    }

    /** Draft lines for saved items: a header wherever the group changes. */
    fun <T> lines(items: List<T>, text: (T) -> String, section: (T) -> String?): List<String> {
        val out = mutableListOf<String>()
        var current: String? = null
        for (item in items) {
            val s = section(item)?.takeIf { it.isNotBlank() }
            if (s != current) {
                out += header(s.orEmpty())
                current = s
            }
            out += text(item)
        }
        return out
    }

    /** A run of items in one group; [items] keep their place in the whole list (for step numbers). */
    data class Group<T>(val name: String?, val items: List<IndexedValue<T>>)

    fun <T> group(items: List<T>, section: (T) -> String?): List<Group<T>> {
        val groups = mutableListOf<Group<T>>()
        var name: String? = null
        var run = mutableListOf<IndexedValue<T>>()
        items.forEachIndexed { index, item ->
            val s = section(item)?.takeIf { it.isNotBlank() }
            if (run.isNotEmpty() && s != name) {
                groups += Group(name, run)
                run = mutableListOf()
            }
            name = s
            run += IndexedValue(index, item)
        }
        if (run.isNotEmpty()) groups += Group(name, run)
        return groups
    }

    /** True when the items use more than "no group". */
    fun <T> hasGroups(items: List<T>, section: (T) -> String?): Boolean = items.any { !section(it).isNullOrBlank() }
}
