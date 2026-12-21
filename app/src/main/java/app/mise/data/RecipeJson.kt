package app.mise.data

import app.mise.domain.NinjaSlushi
import app.mise.domain.Occasion
import app.mise.domain.RecipeCategory
import app.mise.domain.Sections
import app.mise.importer.Nutrition
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject
import org.json.JSONTokener

/**
 * A plain JSON form of a recipe, made for a round trip through an AI chat: Copy for AI puts
 * it on the clipboard with instructions, and Edit as JSON (or pasting it on the Add screen)
 * reads the answer back.
 *
 * Only what the AI may change is in it. Photos, the source link and the cook's own notes stay
 * with the draft. A field left out keeps its value; `null` clears it.
 */
object RecipeJson {
    const val FORMAT = "simmer-recipe/1"

    private val KNOWN = setOf(
        "format", "title", "servings", "yield", "prepMinutes", "cookMinutes", "totalMinutes", "tags",
        "category", "slushiProgram", "occasion", "ingredients", "steps", "tips", "nutrition",
    )
    private val NUTRITION_KEYS = listOf(
        "calories", "proteinGrams", "carbsGrams", "fatGrams", "saturatedFatGrams",
        "fiberGrams", "sugarGrams", "sodiumMg", "cholesterolMg",
    )

    // ---- Writing ----

    fun encode(draft: RecipeDraft): String {
        val o = JSONObject()
        o.put("format", FORMAT)
        o.put("title", draft.title.trim())
        o.put("servings", draft.servings.toIntOrNull() ?: JSONObject.NULL)
        o.put("yield", draft.yieldText.trim().ifEmpty { null } ?: JSONObject.NULL)
        o.put("prepMinutes", draft.prepMinutes.toIntOrNull() ?: JSONObject.NULL)
        o.put("cookMinutes", draft.cookMinutes.toIntOrNull() ?: JSONObject.NULL)
        o.put("totalMinutes", draft.totalMinutes.toIntOrNull() ?: JSONObject.NULL)
        o.put("tags", JSONArray(draft.tags.split(',').map { it.trim() }.filter { it.isNotEmpty() }))
        o.put("category", draft.category?.let(::categoryKey) ?: JSONObject.NULL)
        if (draft.category == RecipeCategory.NINJA_SLUSHI) {
            o.put("slushiProgram", draft.slushiSetting?.let(::slushiKey) ?: JSONObject.NULL)
        }
        o.put("occasion", draft.occasion?.name?.lowercase() ?: JSONObject.NULL)
        o.put("ingredients", groupsJson(draft.ingredients))
        o.put("steps", groupsJson(draft.steps))
        o.put("tips", draft.sourceNotes.trim().ifEmpty { null } ?: JSONObject.NULL)
        val n = draft.nutrition
        o.put(
            "nutrition",
            if (n == null || n.isEmpty) {
                JSONObject.NULL
            } else {
                JSONObject().apply {
                    n.calories?.let { put("calories", it) }
                    n.proteinGrams?.let { put("proteinGrams", tidy(it)) }
                    n.carbsGrams?.let { put("carbsGrams", tidy(it)) }
                    n.fatGrams?.let { put("fatGrams", tidy(it)) }
                    n.saturatedFatGrams?.let { put("saturatedFatGrams", tidy(it)) }
                    n.fiberGrams?.let { put("fiberGrams", tidy(it)) }
                    n.sugarGrams?.let { put("sugarGrams", tidy(it)) }
                    n.sodiumMg?.let { put("sodiumMg", tidy(it)) }
                    n.cholesterolMg?.let { put("cholesterolMg", tidy(it)) }
                }
            },
        )
        return o.toString(2).replace("\\/", "/")
    }

    /** The instructions and the recipe, ready to paste into an AI chat. */
    fun aiPrompt(draft: RecipeDraft): String = buildString {
        appendLine("Here is a recipe from my recipe app, Simmer, as JSON. Please improve it: fill in anything missing")
        appendLine("(amounts, times, servings, tags, nutrition), make the steps clear and complete, and fix mistakes.")
        appendLine("Keep it the same dish unless I ask otherwise.")
        appendLine()
        appendLine("Reply with ONLY the JSON, in exactly this shape, so I can paste it back into the app:")
        appendLine("- Keep \"format\": \"$FORMAT\".")
        appendLine("- \"servings\", \"prepMinutes\", \"cookMinutes\", \"totalMinutes\": whole numbers, or null.")
        appendLine("- \"yield\": what it makes when that isn't just servings (\"12 sliders\"), or null.")
        appendLine("- \"tags\": a list of short words.")
        appendLine("- \"category\": one of ${RecipeCategory.entries.joinToString(", ") { "\"${categoryKey(it)}\"" }}, or null.")
        appendLine(
            "- \"slushiProgram\" (only for ninja_slushi): one of " +
                "${NinjaSlushi.Setting.entries.joinToString(", ") { "\"${slushiKey(it)}\"" }}, or null.",
        )
        appendLine("- \"occasion\": ${Occasion.entries.joinToString(", ") { "\"${it.name.lowercase()}\"" }}, or null for everyday.")
        appendLine("- \"ingredients\" and \"steps\": a list of groups. Each group is {\"section\": name or null, \"items\": [text, …]}.")
        appendLine("  Use one group with \"section\": null when the recipe has no sections.")
        appendLine("  Write each ingredient as amount, unit, then item, e.g. \"2 cups flour\" or \"1 tbsp olive oil, divided\".")
        appendLine("  Write each step as one instruction; don't number them.")
        appendLine("- \"tips\": tips, swaps or storage notes as plain text, or null.")
        appendLine("- \"nutrition\": per serving, numbers only: ${NUTRITION_KEYS.joinToString(", ")}; or null.")
        appendLine()
        append(encode(draft))
    }

    private fun groupsJson(lines: List<String>): JSONArray {
        val groups = JSONArray()
        var name: String? = null
        var items = mutableListOf<String>()
        var started = false
        fun flush() {
            if (items.isNotEmpty()) groups.put(JSONObject().put("section", name ?: JSONObject.NULL).put("items", JSONArray(items)))
        }
        for (line in lines) {
            if (Sections.isHeader(line)) {
                if (started) flush()
                name = Sections.name(line).ifEmpty { null }
                items = mutableListOf()
                started = true
                continue
            }
            started = true
            line.trim().takeIf { it.isNotEmpty() }?.let { items += it }
        }
        flush()
        return groups
    }

    private fun tidy(value: Double): Number {
        val r = Math.round(value * 10) / 10.0
        return if (r % 1.0 == 0.0) r.toLong() else r
    }

    private fun categoryKey(c: RecipeCategory) = c.name.lowercase()
    private fun slushiKey(s: NinjaSlushi.Setting) = s.name.lowercase()

    // ---- Reading ----

    sealed interface Result {
        data class Ok(val draft: RecipeDraft, val warnings: List<String>) : Result
        data class Invalid(val errors: List<String>) : Result
    }

    /** True when the text is most likely this format (possibly wrapped in a chat reply). */
    fun looksLikeRecipeJson(text: String): Boolean =
        text.contains("\"format\"") && text.contains("simmer-recipe") ||
            text.trimStart().startsWith("{") && text.contains("\"ingredients\"") && text.contains("\"title\"")

    /**
     * The JSON object in [text], without the ```json fences and chat around it that AIs add.
     * Null when there is no `{` at all.
     */
    fun extractJson(text: String): String? {
        val end = text.lastIndexOf('}')
        fun from(start: Int) = if (end > start) text.substring(start, end + 1) else text.substring(start)
        // A `{` that starts a line is most likely the object; one inside a sentence is an example.
        val starts = text.indices.filter { text[it] == '{' }
        if (starts.isEmpty()) return null
        val lineStarts = starts.filter { i -> text.substring(text.lastIndexOf('\n', i - 1) + 1, i).isBlank() }
        for (i in lineStarts + starts) {
            val candidate = from(i)
            val parsed = runCatching { JSONTokener(candidate).nextValue() as? JSONObject }.getOrNull() ?: continue
            if (parsed.keys().asSequence().any { it in KNOWN }) return candidate
        }
        return from(lineStarts.firstOrNull() ?: starts.first())
    }

    /** Reads [text] onto [base]: fields that are left out keep their value in [base]. */
    fun decode(text: String, base: RecipeDraft): Result {
        val json = extractJson(text) ?: return Result.Invalid(listOf("There's no JSON here. It should start with {."))
        val root = try {
            val value = JSONTokener(json).nextValue()
            value as? JSONObject ?: return Result.Invalid(listOf("The JSON should be one object, starting with {."))
        } catch (e: JSONException) {
            return Result.Invalid(listOf(syntaxError(json, e)))
        }

        val errors = mutableListOf<String>()
        val warnings = mutableListOf<String>()
        var d = base

        if (root.has("format")) {
            val format = root.opt("format")
            if (format !is String || !format.startsWith("simmer-recipe")) {
                errors += "\"format\" should be \"$FORMAT\"."
            } else if (format != FORMAT) {
                warnings += "Made for $format; read as $FORMAT."
            }
        }
        root.keys().asSequence().filter { it !in KNOWN }.forEach { warnings += "Ignored \"$it\" (not a Simmer field)." }
        if (root.keys().asSequence().none { it in KNOWN && it != "format" }) {
            return Result.Invalid(listOf("None of the recipe's fields are here (title, ingredients, steps…)."))
        }

        fun has(key: String) = root.has(key)
        fun isNull(key: String) = root.isNull(key)

        if (has("title")) {
            when (val v = root.opt("title")) {
                is String -> if (v.isBlank()) errors += "\"title\" can't be empty." else d = d.copy(title = v.trim())
                else -> errors += "\"title\" should be text."
            }
        }

        fun wholeNumber(key: String, max: Int, apply: (String) -> Unit) {
            if (!has(key)) return
            if (isNull(key)) return apply("")
            val n = number(root.opt(key))
            when {
                n == null -> errors += "\"$key\" should be a whole number${if (key.endsWith("Minutes")) " of minutes" else ""}, or null."
                n < 0 -> errors += "\"$key\" can't be negative."
                n > max -> errors += "\"$key\" is too big ($n)."
                else -> apply(if (n.toLong() == 0L && key == "servings") "" else Math.round(n).toString())
            }
        }
        wholeNumber("servings", 999) { d = d.copy(servings = it) }
        wholeNumber("prepMinutes", 9999) { d = d.copy(prepMinutes = it) }
        wholeNumber("cookMinutes", 9999) { d = d.copy(cookMinutes = it) }
        wholeNumber("totalMinutes", 9999) { d = d.copy(totalMinutes = it) }

        if (has("yield")) {
            when (val v = root.opt("yield")) {
                JSONObject.NULL -> d = d.copy(yieldText = "")
                is String -> d = d.copy(yieldText = v.trim())
                is Number -> d = d.copy(yieldText = v.toString())
                else -> errors += "\"yield\" should be text, or null."
            }
        }
        if (has("tips")) {
            when (val v = root.opt("tips")) {
                JSONObject.NULL -> d = d.copy(sourceNotes = "")
                is String -> d = d.copy(sourceNotes = v.trim())
                is JSONArray -> strings(v)?.let { d = d.copy(sourceNotes = it.joinToString("\n")) }
                    ?: run { errors += "\"tips\" should be text, or null." }
                else -> errors += "\"tips\" should be text, or null."
            }
        }
        if (has("tags")) {
            when (val v = root.opt("tags")) {
                JSONObject.NULL -> d = d.copy(tags = "")
                is String -> d = d.copy(tags = v.split(',').map { it.trim() }.filter { it.isNotEmpty() }.joinToString(", "))
                is JSONArray -> strings(v)?.let { tags -> d = d.copy(tags = tags.map { it.trim().trimEnd(',') }.filter { it.isNotEmpty() }.joinToString(", ")) }
                    ?: run { errors += "\"tags\" should be a list of text." }
                else -> errors += "\"tags\" should be a list of text."
            }
        }
        if (has("category")) {
            val v = root.opt("category")
            if (v == JSONObject.NULL) {
                d = d.copy(category = null)
            } else {
                val c = (v as? String)?.let(::findCategory)
                if (c == null) {
                    errors += "\"category\" should be one of ${RecipeCategory.entries.joinToString(", ") { categoryKey(it) }}, or null."
                } else {
                    d = d.copy(category = c)
                }
            }
        }
        if (has("slushiProgram")) {
            val v = root.opt("slushiProgram")
            if (v == JSONObject.NULL) {
                d = d.copy(slushiSetting = null)
            } else {
                val s = (v as? String)?.let(::findSlushi)
                if (s == null) {
                    errors += "\"slushiProgram\" should be one of ${NinjaSlushi.Setting.entries.joinToString(", ") { slushiKey(it) }}, or null."
                } else {
                    d = d.copy(slushiSetting = s)
                }
            }
        }
        if (has("occasion")) {
            val v = root.opt("occasion")
            if (v == JSONObject.NULL || v == "" || (v as? String)?.lowercase() in setOf("everyday", "none")) {
                d = d.copy(occasion = null)
            } else {
                val o = (v as? String)?.let { s -> Occasion.entries.firstOrNull { it.name.equals(s.trim(), true) || it.label.equals(s.trim(), true) } }
                if (o == null) {
                    errors += "\"occasion\" should be ${Occasion.entries.joinToString(", ") { it.name.lowercase() }}, or null."
                } else {
                    d = d.copy(occasion = o)
                }
            }
        }
        if (has("ingredients")) groups(root.opt("ingredients"), "ingredients", errors, warnings)?.let { d = d.copy(ingredients = it.ifEmpty { listOf("") }) }
        if (has("steps")) groups(root.opt("steps"), "steps", errors, warnings)?.let { d = d.copy(steps = it.ifEmpty { listOf("") }) }
        if (has("nutrition")) {
            when (val v = root.opt("nutrition")) {
                JSONObject.NULL -> d = d.copy(nutrition = null)
                is JSONObject -> nutrition(v, errors, warnings)?.let { d = d.copy(nutrition = it.takeUnless { n -> n.isEmpty }) }
                else -> errors += "\"nutrition\" should be an object like {\"calories\": 420}, or null."
            }
        }

        if (d.title.isBlank()) errors += "The recipe needs a \"title\"."
        if (d.category != RecipeCategory.NINJA_SLUSHI && d.slushiSetting != null && has("slushiProgram")) {
            warnings += "\"slushiProgram\" only applies to ninja_slushi recipes."
        }
        // Ingredients and steps given in JSON are a full recipe, not an idea.
        if (has("ingredients") || has("steps")) d = d.copy(quick = false)

        return if (errors.isEmpty()) Result.Ok(d, warnings) else Result.Invalid(errors)
    }

    /** Groups as draft lines (a header line starts each named group), or null after adding an error. */
    private fun groups(value: Any?, key: String, errors: MutableList<String>, warnings: MutableList<String>): List<String>? {
        val steps = key == "steps"
        if (value == JSONObject.NULL) return emptyList()
        if (value !is JSONArray) {
            errors += "\"$key\" should be a list of groups like {\"section\": null, \"items\": [\"…\"]}."
            return null
        }
        val lines = mutableListOf<String>()
        var named = false
        for (i in 0 until value.length()) {
            when (val g = value.opt(i)) {
                // A flat list of text is fine too.
                is String -> {
                    if (named) {
                        lines += Sections.header("")
                        named = false
                    }
                    clean(g, steps)?.let { lines += it }
                }
                is JSONObject -> {
                    val name = when (val s = if (g.has("section")) g.opt("section") else g.opt("name")) {
                        null, JSONObject.NULL -> null
                        is String -> s.trim().trimEnd(':').trim().ifEmpty { null }
                        else -> {
                            errors += "\"$key\" group ${i + 1}: \"section\" should be text or null."
                            return null
                        }
                    }
                    val items = g.opt("items")
                    val texts = (items as? JSONArray)?.let(::strings)
                    if (texts == null) {
                        errors += "\"$key\" group ${i + 1}: \"items\" should be a list of text."
                        return null
                    }
                    g.keys().asSequence().filter { it !in setOf("section", "name", "items") }.forEach {
                        warnings += "Ignored \"$it\" in $key group ${i + 1}."
                    }
                    val kept = texts.mapNotNull { clean(it, steps) }
                    if (kept.isEmpty()) continue
                    if (name != null) {
                        lines += Sections.header(name)
                        named = true
                    } else if (named) {
                        lines += Sections.header("")
                        named = false
                    }
                    lines += kept
                }
                else -> {
                    errors += "\"$key\" item ${i + 1} should be a group or text."
                    return null
                }
            }
        }
        return lines
    }

    private fun nutrition(o: JSONObject, errors: MutableList<String>, warnings: MutableList<String>): Nutrition? {
        val values = mutableMapOf<String, Double?>()
        var ok = true
        for (key in o.keys()) {
            if (key !in NUTRITION_KEYS) {
                warnings += "Ignored nutrition \"$key\"."
                continue
            }
            val v = o.opt(key)
            if (v == JSONObject.NULL) {
                values[key] = null
                continue
            }
            val n = number(v)
            if (n == null || n < 0) {
                errors += "nutrition \"$key\" should be a number (no units), or null."
                ok = false
            } else {
                values[key] = n
            }
        }
        if (!ok) return null
        return Nutrition(
            calories = values["calories"]?.let { Math.round(it).toInt() },
            proteinGrams = values["proteinGrams"],
            carbsGrams = values["carbsGrams"],
            fatGrams = values["fatGrams"],
            saturatedFatGrams = values["saturatedFatGrams"],
            fiberGrams = values["fiberGrams"],
            sugarGrams = values["sugarGrams"],
            sodiumMg = values["sodiumMg"],
            cholesterolMg = values["cholesterolMg"],
        )
    }

    /** A number, or digits in text ("4"); null for anything else ("4 people"). */
    private fun number(v: Any?): Double? = when (v) {
        is Number -> v.toDouble().takeIf { it.isFinite() }
        is String -> v.trim().toDoubleOrNull()?.takeIf { it.isFinite() }
        else -> null
    }

    private fun strings(a: JSONArray): List<String>? =
        (0 until a.length()).map { a.opt(it) as? String ?: return null }

    private val BULLET = Regex("""^[-•*]\s+""")
    private val STEP_NUMBER = Regex("""^(?:step\s*)?\d{1,2}[.):]\s+(?=\D)""", RegexOption.IGNORE_CASE)

    /** A line as text, without a bullet (or a step's number), never mistaken for a section header. */
    private fun clean(line: String, step: Boolean): String? {
        var t = line.trim().trimStart('#').trim().replace(BULLET, "")
        if (step) t = t.replace(STEP_NUMBER, "")
        return t.trim().ifEmpty { null }
    }

    private fun findCategory(s: String): RecipeCategory? {
        val key = s.trim().lowercase().replace(' ', '_').replace('-', '_')
        return RecipeCategory.entries.firstOrNull { it.name.lowercase() == key || it.label.equals(s.trim(), true) }
    }

    private fun findSlushi(s: String): NinjaSlushi.Setting? {
        val key = s.trim().lowercase().replace(' ', '_').replace('-', '_')
        return NinjaSlushi.Setting.entries.firstOrNull { it.name.lowercase() == key || it.label.equals(s.trim(), true) }
    }

    /** "Expected ',' on line 12, column 5." from org.json's "… at character 240 of {…}". */
    private fun syntaxError(json: String, e: JSONException): String {
        val raw = e.message.orEmpty()
        val what = raw.substringBefore(" at character ").substringBefore(" at ").trim().ifEmpty { "Not valid JSON" }
        // Android: "… at character 28 of {…}"; desktop org.json: "… at 28 [character 3 line 3]".
        val at = Regex("""\bat (?:character )?(\d+)""").find(raw)?.groupValues?.get(1)?.toIntOrNull()
            ?: return "$what. Check for a missing comma, quote or bracket."
        val upTo = json.substring(0, at.coerceIn(0, json.length))
        val line = upTo.count { it == '\n' } + 1
        val column = at - (upTo.lastIndexOf('\n') + 1) + 1
        val hint = when {
            at >= json.length -> " The JSON stops early; something isn't closed (a } or ])."
            else -> ""
        }
        return "$what, on line $line, column $column.$hint"
    }

    // ---- Comparing ----

    /** What applying [after] would change from [before], one line each, for the preview. */
    fun changes(before: RecipeDraft, after: RecipeDraft): List<String> {
        val out = mutableListOf<String>()
        fun field(name: String, a: String, b: String) {
            if (a.trim() == b.trim()) return
            out += when {
                a.isBlank() -> "$name: added ${quote(b)}"
                b.isBlank() -> "$name: cleared"
                else -> "$name: ${quote(a)} → ${quote(b)}"
            }
        }
        field("Title", before.title, after.title)
        field("Serves", before.servings, after.servings)
        field("Makes", before.yieldText, after.yieldText)
        field("Prep min", before.prepMinutes, after.prepMinutes)
        field("Cook min", before.cookMinutes, after.cookMinutes)
        field("Total min", before.totalMinutes, after.totalMinutes)
        field("Tags", before.tags, after.tags)
        field("Category", before.category?.label.orEmpty(), after.category?.label.orEmpty())
        field("Slushi program", before.slushiSetting?.label.orEmpty(), after.slushiSetting?.label.orEmpty())
        field("Only for", before.occasion?.label.orEmpty(), after.occasion?.label.orEmpty())
        lines("Ingredients", "ingredient", before.ingredients, after.ingredients)?.let { out += it }
        lines("Steps", "step", before.steps, after.steps)?.let { out += it }
        if (before.sourceNotes.trim() != after.sourceNotes.trim()) {
            out += if (after.sourceNotes.isBlank()) "Recipe notes: cleared" else "Recipe notes: changed"
        }
        if ((before.nutrition?.takeUnless { it.isEmpty }) != (after.nutrition?.takeUnless { it.isEmpty })) {
            out += if (after.nutrition == null || after.nutrition.isEmpty) "Nutrition: cleared" else "Nutrition: updated"
        }
        return out
    }

    private fun lines(title: String, noun: String, a: List<String>, b: List<String>): String? {
        val x = a.map { it.trim() }.filter { it.isNotEmpty() && !Sections.isHeader(it) }
        val y = b.map { it.trim() }.filter { it.isNotEmpty() && !Sections.isHeader(it) }
        val sectionsChanged = a.filter(Sections::isHeader).map(Sections::name).filter { it.isNotEmpty() } !=
            b.filter(Sections::isHeader).map(Sections::name).filter { it.isNotEmpty() }
        if (x == y && !sectionsChanged) return null
        val added = y.count { it !in x }
        val removed = x.count { it !in y }
        val parts = buildList {
            if (added > 0) add("$added ${plural(noun, added)} added or reworded")
            if (removed > 0) add("$removed removed or reworded")
            if (added == 0 && removed == 0 && x != y) add("reordered")
            if (sectionsChanged) add("sections changed")
        }
        return "$title: ${parts.joinToString(", ")} (${x.size} → ${y.size})"
    }

    private fun plural(noun: String, n: Int) = if (n == 1) noun else noun + "s"

    private fun quote(s: String): String = "\"" + s.trim().let { if (it.length > 40) it.take(39) + "…" else it } + "\""
}
