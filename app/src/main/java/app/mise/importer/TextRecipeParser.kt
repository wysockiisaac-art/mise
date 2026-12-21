package app.mise.importer

import app.mise.data.RecipeSource

/**
 * Turns plain text (from on-device OCR of a cookbook page or card) into a recipe without
 * an AI model. Looks for "Ingredients" and "Directions"-style headings, and otherwise
 * treats lines that start with an amount as ingredients. Results always go through review.
 */
object TextRecipeParser {

    private val INGREDIENT_HEADING = Regex(
        // A bare "Recipe" line opens the list too ("…favorite dinner recipes!  Recipe  3-4 lb Chuck Roast").
        """^\s*(ingredients?|ingredientes|you will need|you['’]ll need|(what )?you need|recipe)\s*(\([^)]*\))?\s*:?\s*$""",
        RegexOption.IGNORE_CASE,
    )
    private val STEP_HEADING = Regex(
        """^\s*((cooking )?(directions?|instructions?)|method|steps|preparation|how to make( it)?|""" +
            """preparaci[oó]n|elaboraci[oó]n|instrucciones|pasos|modo de preparaci[oó]n)\s*:?\s*$""",
        RegexOption.IGNORE_CASE,
    )
    /** "Prep time: 5 mins", "Cook: 10 minutes", "Ready in 30 minutes", "5 minute prep time + 15 minute cook time". */
    private const val DURATION = """(\d+(?:\.\d+)?)\s*(?:-\s*\d+\s*)?(h|hrs?|hours?|m|mins?|minutes?)\b(?:\s*(?:and\s*)?(\d+)\s*(?:m|mins?|minutes?)\b)?"""
    // Labelled first ("Prep: 15 minutes") wins over number first ("5 minute prep time"), so in
    // "Prep: 15 minutes Cook: 10 minutes" the 15 isn't read as the cook time.
    private val PREP_TIME = listOf(
        Regex("""(?i)\bprep(?:aration)?(?:\s*time)?\s*:?\s*$DURATION"""),
        Regex("""(?i)$DURATION\s*prep(?:\s*time)?\b"""),
    )
    private val COOK_TIME = listOf(
        Regex("""(?i)\b(?:cook|bake|cooking|baking)(?:\s*time)?\s*:\s*$DURATION"""),
        Regex("""(?i)$DURATION\s*(?:cook|bake)(?:\s*time)?\b"""),
    )
    private val TOTAL_TIME = Regex("""(?i)\b(?:total(?:\s*time)?\s*:?|ready\s+in)\s*$DURATION""")
    /** A line that only gives servings or times ("Serves 4", "Prep: 15 minutes Cook: 10 minutes", "⏲5 minute prep time"). */
    private val META_LINE = Regex(
        // Also in brackets: "(Makes 4 Servings)".
        """^[\s\p{So}️(]*(?:(?:recipe\s+)?(?:serves|servings|yield|makes)\s*:?\s*(?:\d|several|about|a\s+few)[^.!?]{0,80}|""" +
            """(?:prep|cook|total)(?:\s*time)?\s*:\s*\d[^.!?]{0,80}|ready\s+in\s+\d[^.!?]{0,40}|""" +
            """\d+\s*(?:minute|min|hour|hr)s?\s+(?:prep|cook)(?:\s*time)?[^.!?]{0,80})[.!)]*\s*$""",
        RegexOption.IGNORE_CASE,
    )
    /** "Para la salsa.", "For the dressing." — a group label in Spanish or English, ending in a full stop. */
    private val PARA_SUBHEADING = Regex("""^(?:para|for)\s+(?:el|la|los|las|the)\s+[\p{L} ]{1,30}[.:]$""", RegexOption.IGNORE_CASE)
    /** "Olive Oil: 1/3 cup" — name first, amount after the colon. */
    private val NAME_COLON_AMOUNT = Regex("""^([\p{L}][\p{L}\s&'’-]{1,40}?)\s*:\s*((?:\d|[½⅓⅔¼¾⅛])[^:]*)$""")
    private val SERVES = Regex(
        """(?:serves|servings|yield|makes)\s*:?\s*(\d+)|(?:for\s+)?(\d+)\s+(?:servings|portions)\b""",
        RegexOption.IGNORE_CASE,
    )
    /** "54g of protein", "502 Calories": one nutrition figure on its own, never an ingredient. */
    private val SINGLE_MACRO = Regex(
        """^\s*(?:\d+(?:\.\d+)?\s*g(?:rams?)?\s*(?:of\s+)?(?:protein|carbs?|carbohydrates?|f[a@*]ts?|fibre|fiber|sugars?)|\d{2,4}\s*(?:k?cals?|calories))\s*$""",
        RegexOption.IGNORE_CASE,
    )
    private val STEP_NUMBER = Regex("""^\s*(?:step\s*)?(\d{1,2})[.):]\s*""", RegexOption.IGNORE_CASE)
    private val STARTS_WITH_AMOUNT = Regex("""^\s*[-•*]?\s*(\d|[½⅓⅔¼¾⅛]|a\s+(pinch|dash|handful)\b)""", RegexOption.IGNORE_CASE)
    private val BULLET = Regex("""^\s*[-–—•*▪●]\s*""")
    private val CHECKBOX = Regex("""^\s*[▢☐□◻⬜✓✔☑]\s*""")
    /** "1) Mix…", "Step 2: Fold…" — a numbered step, not an amount ("1.5 cups" has no word after the number). */
    private val NUMBERED_STEP = Regex("""^\s*(?:step\s*)?\d{1,2}[.):]\s*\p{L}""", RegexOption.IGNORE_CASE)

    /** "Crispy pork:", "For the sauce:", "toppings:" — a group label inside an ingredient list. */
    private val SUBHEADING = Regex("""^[\p{L}'’]+(?:\s+[\p{L}'’]+){0,3}\s*:$""")

    /** "1st layer:", "2nd day" — an ordinal, not an amount. */
    private val ORDINAL = Regex("""^\s*[-•*]?\s*\d+(?:st|nd|rd|th)\b""", RegexOption.IGNORE_CASE)

    private fun looksLikeIngredient(line: String) =
        STARTS_WITH_AMOUNT.containsMatchIn(line) && !NUMBERED_STEP.containsMatchIn(line) && !SINGLE_MACRO.matches(line) &&
            !ORDINAL.containsMatchIn(line)

    /** A list line with no amount ("Salt and pepper", "Spray oil", "- pita"): short and not a sentence. */
    private fun isShortItem(line: String): Boolean {
        val text = line.replace(BULLET, "").trim()
        // Notes in brackets don't count: "Sesame seeds (as much as you like)" is still a short item.
        val words = text.replace(Regex("""\([^)]*\)"""), " ").trim().split(Regex("""\s+"""))
        // A closing full stop is fine ("Handful of parsley, coriander and basil."), but not on an
        // instruction ("Whisk everything together.") or with a second sentence.
        val instruction = text.endsWith('.') && STEP_VERB.containsMatchIn(text)
        return text.isNotEmpty() && words.size <= 6 && !Regex("""[.!?]\s""").containsMatchIn(text) && !instruction &&
            !text.endsWith('!') && !NUMBERED_STEP.containsMatchIn(text) && !SINGLE_MACRO.matches(text) && !URL.containsMatchIn(text)
    }

    /** Where an ingredient list that starts at [from] ends: at the first line that reads like a sentence. */
    private fun ingredientRunEnd(lines: List<String>, from: Int): Int {
        var i = from
        while (i < lines.size) {
            val line = lines[i]
            // Long amount lines are still ingredients when they read like one item with notes
            // ("750g / 1.5 lb chicken thigh fillets, boneless and skinless (5 - 6 pieces)…"), not sentences.
            val oneItem = line.length < 80 || (line.length < 160 && !Regex("""[.!?]\s+\p{L}""").containsMatchIn(line))
            val listLine = (looksLikeIngredient(line) && oneItem) || isShortItem(line) || isSubheading(line) ||
                // A dashed line is a list item unless it's an instruction ("-Put everything into a food processor…").
                (line.startsWith("- ") && !NUMBERED_STEP.containsMatchIn(line) && line.length < 100 &&
                    !STEP_VERB.containsMatchIn(line.removePrefix("- ")))
            if (!listLine || STEP_HEADING.matches(line)) break
            i++
        }
        return i
    }

    /** Caption lines that are about the post, not the recipe ("Save this recipe…", "Tools used: …"). */
    private val PROMO = Regex(
        """^(?:[-–—•*]\s*)?(save this|follow (me|for|along)|tools used|tag (a|someone|your)|comment\b|share (this|with)|like (and|&|for)|""" +
            """link(ed)? in (my |our )?bio|full recipe|recipe below|recipe is (linked|in)|check out|don'?t forget to|find (more|all|the full)\b|""" +
            // "This quick and easy high protein queso dip recipe is so delicious": a blurb after the method.
            """this\b[^.!?]{0,80}\brecipes? (is|was|are)\b)""",
        RegexOption.IGNORE_CASE,
    )

    // Nutrition facts as creators write them: "270 calories 28g protein 14g carb 12g f@t".
    private val CALORIES = Regex("""(\d{2,4})\s*(?:k?cals?|calories)\b|\b(?:k?cals?|calories)\s*:?\s*(\d{2,4})""", RegexOption.IGNORE_CASE)
    private val PROTEIN = macro("""protein""")
    private val CARBS = macro("""carbs?|carbohydrates?""")
    private val FAT = macro("""f[a@*]ts?""")

    /**
     * "Protein: 38g" first, since in "Protein: 38g Fat: 26g" the number before "Fat" is protein's;
     * then "38g protein"; then "protein 38g".
     */
    private fun macro(name: String) = listOf(
        Regex("""\b(?:$name)\s*:\s*(\d+(?:\.\d+)?)\s*g\b""", RegexOption.IGNORE_CASE),
        Regex("""(\d+(?:\.\d+)?)\s*g(?:rams?)?\s*(?:of\s+)?(?:$name)\b""", RegexOption.IGNORE_CASE),
        Regex("""\b(?:$name)\s+(\d+(?:\.\d+)?)\s*g\b""", RegexOption.IGNORE_CASE),
    )

    /** The nutrition facts in a line, when it gives at least two of calories, protein, carbs and fat. */
    fun nutritionIn(line: String): Nutrition? {
        fun Regex.number() = find(line)?.groupValues?.drop(1)?.firstOrNull { it.isNotEmpty() }?.toDoubleOrNull()
        fun List<Regex>.number() = firstNotNullOfOrNull { it.number() }
        val nutrition = Nutrition(
            calories = CALORIES.number()?.toInt(),
            proteinGrams = PROTEIN.number(),
            carbsGrams = CARBS.number(),
            fatGrams = FAT.number(),
        )
        val found = listOf(nutrition.calories, nutrition.proteinGrams, nutrition.carbsGrams, nutrition.fatGrams).count { it != null }
        return nutrition.takeIf { found >= 2 }
    }

    /** Emoji and pointing hands that captions put after a title ("Hot pockets👇🏼🍕"). */
    private val TRAILING_EMOJI = Regex("""[\s\p{So}\p{Sk}\p{Cn}\p{Cs}️‍]+$""")
    /** Flags and emoji in front of a title ("🇹🇭Crispy Pad Kra Pao"). */
    private val LEADING_EMOJI = Regex("""^[\s\p{So}\p{Sk}\p{Cn}\p{Cs}️‍]+""")
    private val TRAILING_SYMBOLS =Regex("""[\s\p{So}\p{Sk}\p{Cn}\p{Cs}️‍:.,!-]+$""")

    /** Emoji between a title and the chat after it: "Honey Garlic Chicken 🍯🧄🍗this recipe…". */
    private val EMOJI_RUN = Regex("""\s*[\p{So}\p{Cs}][\p{So}\p{Sk}\p{Cn}\p{Cs}️‍\s]*""")

    fun cleanTitle(line: String): String {
        var title = line.replace(LEADING_EMOJI, "").trim()
        EMOJI_RUN.find(title)?.let { if (it.range.first >= 10 && it.range.last < title.length - 1) title = title.substring(0, it.range.first) }
        title = title.replace(TRAILING_SYMBOLS, "").trim().ifEmpty { line.trim() }
        title = title.replaceFirstChar { it.uppercase() }
        // "HOT DOG BURNT ENDS" -> "Hot Dog Burnt Ends".
        if (title.none { it.isLowerCase() } && title.count { it.isLetter() } > 3) {
            title = title.lowercase().split(' ').joinToString(" ") { word -> word.replaceFirstChar { it.uppercase() } }
        }
        // A first line that runs on ("Forgot to mention garlic. Lots and lots…", "…Meal Prep! Only 502
        // Calories") is cut at its first sentence.
        val end = Regex("""[.!?]+\s+\S""").find(title)?.range?.first
        if (end != null && end in 10..80) title = title.substring(0, end)
        // "Crockpot French Dip Sandwiches are one of my favorite…", "Pumpkin Cobbler is SO good" -> the dish.
        Regex("""^(?!(?i:this|these|that|my|our|your)\s)((?:\p{Lu}[\p{L}'’-]*\s+){1,6}\p{Lu}[\p{L}'’-]*)\s+(?:is|are|was|were)\s+\S""")
            .find(title)?.let { title = it.groupValues[1] }
        // "Say "YUM" if you would eat this Creamy Protein Queso" -> "Creamy Protein Queso".
        Regex("""^.{8,}?\s(?:this|these|my|our)\s+((?:\p{Lu}[\p{L}'’-]*\s+){1,5}\p{Lu}[\p{L}'’-]*)$""")
            .find(title)?.let { title = it.groupValues[1] }
        // "21 Layer Air Fryer Nachos Layers below (makes a lot of nachos)" -> before the pointer.
        Regex("""\s+(?:\p{L}+\s+)?below\b""").find(title)?.let { if (it.range.first >= 10) title = title.substring(0, it.range.first) }
        // "To summarise the gatekept knowledge: Use a ratio…" -> the part before the colon.
        if (title.length > 80) {
            val colon = title.indexOf(": ")
            if (colon in 10..60) title = title.substring(0, colon)
        }
        if (title.length > 80) {
            title = title.take(80).substringBeforeLast(' ')
            // Don't stop inside brackets: "…compliments (and maybe even a" -> "…compliments".
            val open = title.lastIndexOf('(')
            if (open > 10 && title.indexOf(')', open) < 0) title = title.substring(0, open)
        }
        return title.trim()
    }

    fun parse(text: String, source: RecipeSource, photos: List<String> = emptyList()): ImportedRecipe? {
        // Recipe cards copied from a web page put a checkbox before each ingredient ("▢ 1 lb chicken").
        val allLines = text.lines().map { it.replace(CHECKBOX, "").trim() }.filter { it.isNotEmpty() }
        if (allLines.isEmpty()) return null
        // Nutrition lines go to the recipe's nutrition, never to ingredients or steps.
        // A caption with no line breaks can carry its macros on the first line too.
        // A macro list ("Macros: - 560 Calories - 64g Protein - 54g Carbs") gives one figure per line.
        val macroLines = allLines.filter { SINGLE_MACRO.matches(it.replace(BULLET, "")) }
        val nutrition = allLines.drop(1).firstNotNullOfOrNull(::nutritionIn) ?: nutritionIn(allLines.first())
            ?: nutritionIn(macroLines.joinToString(" "))
        // Serving and time lines go to the recipe's details, not the method; a bare link
        // ("Recipe- https://…") is neither ingredient nor step.
        val lines = allLines.filterIndexed { i, line ->
            i == 0 || (nutritionIn(line) == null && !PROMO.containsMatchIn(line) && !isMeta(line) && !LINK_LINE.matches(line) &&
                line !in macroLines && !MACRO_LABEL.matches(line))
        }
        val prepMinutes = PREP_TIME.firstNotNullOfOrNull { minutes(it.find(text)) }
        val cookMinutes = COOK_TIME.firstNotNullOfOrNull { minutes(it.find(text)) }
        val totalMinutes = minutes(TOTAL_TIME.find(text))

        val servings = SERVES.find(text)?.groupValues?.drop(1)?.firstOrNull { it.isNotEmpty() }?.toIntOrNull()
        val ingredientStart = lines.indexOfFirst { INGREDIENT_HEADING.matches(it) }
        val stepStart = lines.indexOfFirst { STEP_HEADING.matches(it) }
        // With no ingredient heading, the list starts at the first amount ("1 lb frozen tortellini").
        val listStart = if (ingredientStart >= 0) ingredientStart + 1 else lines.indexOfFirst(::looksLikeIngredient)

        // The title is the first line that isn't a heading, a list item or an ingredient
        // ("1 lb frozen tortellini"); a caption that opens straight into "How to make: - …" or
        // its ingredient list has none.
        val firstHeading = listOf(ingredientStart, stepStart).filter { it >= 0 }.minOrNull() ?: lines.size
        var titleAt = lines.indexOfFirst { !BULLET.containsMatchIn(it) && !isMeasuredIngredient(it) }
            .takeIf { it in 0 until firstHeading && lines.take(it).none(::isMeasuredIngredient) }
        // A chatty first line ("This soup was super easy to make…") gives way to the dish's name
        // when the caption puts one right before the ingredients ("Layered dessert", "Creamy chicken soup:").
        val nameAt = (if (ingredientStart >= 0) ingredientStart else listStart) - 1
        // The chat before a dish name moved up to the title is left out of the method.
        var introEnd = 0
        // Also when the name is labelled ("Turos Csusza:") or the first line just describes it
        // ("creamy vegetable soup thats perfect for the fall!" before "Creamy Vegetable Soup").
        fun betterName(first: String, name: String) = looksLikeDishName(name) &&
            (looksChatty(first) || (name.endsWith(":") && name.trim().split(Regex("""\s+""")).size >= 2) ||
                first.lowercase().contains(name.removeSuffix(":").trim().lowercase()))
        if (titleAt != null && nameAt > titleAt && betterName(lines[titleAt], lines[nameAt])) {
            titleAt = nameAt
            introEnd = nameAt
        }
        val untitled = if (source == RecipeSource.LINK || source == RecipeSource.VIDEO) "" else "Scanned recipe"
        var title = titleAt?.let { lines[it] } ?: untitled
        fun List<String>.withoutTitle(offset: Int) = filterIndexed { i, _ -> i + offset != titleAt && i + offset >= introEnd }
        val ingredientLines: List<String>
        val stepLines: List<String>

        if (ingredientStart >= 0 && stepStart > ingredientStart) {
            ingredientLines = lines.subList(ingredientStart + 1, stepStart)
            stepLines = lines.subList(stepStart + 1, lines.size)
        } else if (ingredientStart >= 0 && stepStart >= 0) {
            // "Directions: … Ingredients: …" — the method came first.
            ingredientLines = lines.subList(ingredientStart + 1, lines.size)
            stepLines = lines.subList(stepStart + 1, ingredientStart)
        } else if (stepStart >= 0) {
            val before = lines.subList(0, stepStart).withoutTitle(0)
            ingredientLines = before.filter(::looksLikeIngredient)
            stepLines = lines.subList(stepStart + 1, lines.size)
        } else if (ingredientStart >= 0) {
            // "Ingredients:" with no method heading: the list runs until the first sentence.
            val end = ingredientRunEnd(lines, ingredientStart + 1)
            ingredientLines = lines.subList(ingredientStart + 1, end)
            val after = lines.subList(end, lines.size)
            // Text before the list is usually chat about the post; it's the method only when nothing follows.
            stepLines = after.ifEmpty { lines.subList(0, ingredientStart).withoutTitle(0) }
        } else if (listStart >= 0) {
            // No headings: the ingredients are the run of list lines from the first amount. A title
            // that starts with a number ("21 Layer Air Fryer Nachos…") isn't the first of them.
            val start = if (listStart == titleAt && looksLikeNumberedTitle(lines[listStart])) listStart + 1 else listStart
            val end = ingredientRunEnd(lines, start)
            ingredientLines = lines.subList(start, end)
            // Short labels before the list ("CHICKEN AND MARINADE") aren't method.
            val labels = lines.subList(0, start).filter(::isShortItem).toSet()
            stepLines = lines.withoutTitle(0).filter { it !in ingredientLines && it !in labels && !SERVES.containsMatchIn(it) }
        } else {
            // No headings or amounts, but a dashed list of short items ("- lettuce - tomatoes - fries"):
            // that's the ingredients.
            val dashAt = lines.indexOfFirst(::isDashedItem)
            var dashEnd = dashAt
            while (dashEnd in lines.indices && isDashedItem(lines[dashEnd])) dashEnd++
            if (dashAt >= 0 && dashEnd - dashAt >= 3) {
                ingredientLines = lines.subList(dashAt, dashEnd)
                stepLines = lines.withoutTitle(0).filter { it !in ingredientLines && !SERVES.containsMatchIn(it) }
                // "One of my favorite lunches!! Cheeseburger bowl" before the list: the dish is the last sentence.
                if (titleAt == dashAt - 1) {
                    val parts = title.split(Regex("""[.!?]+\s+"""))
                    val last = parts.last().replace(TRAILING_EMOJI, "").trim()
                    if (parts.size >= 2 && looksLikeDishName(last) && last.split(' ').size in 2..5) title = last
                }
            } else {
                ingredientLines = emptyList()
                stepLines = lines.withoutTitle(0).filter { !SERVES.containsMatchIn(it) }
            }
        }

        val ingredients = ingredientLines
            .filterNot { SERVES.containsMatchIn(it) && !looksLikeIngredient(it) || isSubheading(it) || SINGLE_MACRO.matches(it) }
            .flatMap(::splitGluedItems)
            .map { cleanIngredient(it.replace(BULLET, "")) }
            .filter { it.isNotBlank() }
            .map(IngredientParser::parse)
        var steps = joinWrappedSteps(stepLines.filterNot(::isSubheading))
        // A short caption ("Well done air fried steak. 400 degrees F for 10 minutes, flip…") keeps
        // its method on the title line; what follows the dish name is the method.
        if (steps.isEmpty() && titleAt != null) {
            val line = lines[titleAt]
            Regex("""[.!?]+\s+""").find(line)?.let { end ->
                val rest = line.substring(end.range.last + 1).trim()
                // Only a short instruction with a time or temperature, not more chat about the post.
                if (rest.length < 200 && TIMED.containsMatchIn(rest) && METHOD_WORDS.containsMatchIn(rest)) steps = listOf(rest)
            }
        }
        if (ingredients.isEmpty() && steps.isEmpty()) return null

        return ImportedRecipe(
            title = if (title.isEmpty()) "" else cleanTitle(title),
            sourceUrl = null,
            imageUrl = photos.firstOrNull(),
            servings = servings,
            prepMinutes = prepMinutes,
            cookMinutes = cookMinutes,
            totalMinutes = totalMinutes ?: if (prepMinutes != null && cookMinutes != null) prepMinutes + cookMinutes else null,
            ingredients = ingredients,
            steps = steps,
            tags = emptyList(),
            nutrition = nutrition,
            source = source,
            originalPhotos = photos,
        )
    }

    /** "Macros:", "Nutrition facts:": the label over a macro list. */
    private val MACRO_LABEL = Regex("""^(?i:macros|nutrition(?:al)?(?:\s+(?:facts|info))?)\s*:?$""")

    /** "- lettuce", "- homemade "Mac" sauce (Greek yogurt, mayo, …)": a short dashed list item. */
    private fun isDashedItem(line: String) = line.startsWith("- ") && isShortItem(line) && !STEP_VERB.containsMatchIn(line.removePrefix("- "))

    /** "21 Layer Air Fryer Nachos…": a dish name that starts with a number, not an ingredient line. */
    private fun looksLikeNumberedTitle(line: String): Boolean {
        val words = line.split(Regex("""\s+"""))
        return words.size >= 4 && IngredientParser.parse(line).unit == null &&
            words[1].first().isUpperCase() && words[2].first().isUpperCase()
    }

    /** "Sub rolls Provolone cheese": two short items with no amounts run together. */
    private fun splitGluedItems(line: String): List<String> {
        val text = line.replace(BULLET, "").trim()
        if (text.isEmpty() || STARTS_WITH_AMOUNT.containsMatchIn(text) || !text.first().isUpperCase() || text.any { it in "(),:" }) {
            return listOf(line)
        }
        val words = text.split(Regex("""\s+"""))
        if (words.size !in 3..6) return listOf(line)
        val joiners = setOf("and", "or", "of", "with", "de", "the", "for", "to", "a", "in", "on")
        val at = (1 until words.size).firstOrNull { i ->
            words[i].first().isUpperCase() && words[i - 1].all { it.isLowerCase() } && words[i - 1] !in joiners
        } ?: return listOf(line)
        return listOf(words.take(at).joinToString(" "), words.drop(at).joinToString(" "))
    }

    /** True when [text] reads like cooking instructions rather than chat about the post. */
    // A cooking verb, not just a duration: "(30 minutes outside seattle)" is chat.
    fun readsLikeMethod(text: String): Boolean = STEP_VERB.containsMatchIn(text) ||
        Regex("""(?i)\b(\d+\s*(?:°|degrees)|bake|cook|fry|air\s*fry|mix|stir|boil|simmer|roast|grill|preheat|whisk|blend|flip)\b""").containsMatchIn(text)

    /** A first line that talks about the post rather than naming the dish. */
    private fun looksChatty(line: String): Boolean =
        line.length > 60 || Regex("""[.!?]\s+\S""").containsMatchIn(line.replace(TRAILING_SYMBOLS, ""))

    /** "Layered dessert", "Creamy chicken and rice soup:" — short, not a sentence, not shouting a group label. */
    private fun looksLikeDishName(line: String): Boolean {
        val text = line.removeSuffix(":").trim()
        val words = text.split(Regex("""\s+"""))
        return words.size in 1..10 && text.any { it.isLowerCase() } && !Regex("""[.!?,]""").containsMatchIn(text) &&
            !STARTS_WITH_AMOUNT.containsMatchIn(text) && !BULLET.containsMatchIn(line) && !PROMO.containsMatchIn(text) &&
            // "For the dressing:" labels a group of ingredients; it isn't the dish.
            !Regex("""^(?i:for|para)\s""").containsMatchIn(text)
    }

    /** "400 grams of margarine.", "6 cups of flour.(250ml x6)", "Vanilla essence 😜" tidied up. */
    private fun cleanIngredient(line: String): String {
        val tidy = line.replace(Regex("""\.\("""), " (").replace(TRAILING_EMOJI, "").trim().removeSuffix(".").trim()
        // "Olive Oil: 1/3 cup" -> "1/3 cup Olive Oil", so the amount is read.
        return NAME_COLON_AMOUNT.matchEntire(tidy)?.let { "${it.groupValues[2].trim()} ${it.groupValues[1].trim()}" } ?: tidy
    }

    /** Minutes in a duration match: "1 hr 30 min" -> 90, "15 minutes" -> 15. */
    private fun minutes(m: MatchResult?): Int? {
        val g = m?.groupValues?.drop(1) ?: return null
        // The pattern appears twice in each regex (label before or after), so take the filled-in copy.
        val (value, unit, extra) = g.chunked(3).firstOrNull { it[0].isNotEmpty() } ?: return null
        val n = value.toDoubleOrNull() ?: return null
        val base = if (unit.lowercase().startsWith("h")) n * 60 else n
        return (base + (extra.toIntOrNull() ?: 0)).toInt().takeIf { it in 1..2880 }
    }

    private fun isSubheading(line: String) = SUBHEADING.matches(line) || PARA_SUBHEADING.matches(line) ||
        Regex("""^[\p{L}'’]+(?:\s+[\p{L}'’]+){0,3}\s*\([^)]{1,30}\)\s*:$""").matches(line)

    private val STEP_VERB = Regex(
        """^(?i:mix|add|stir|bake|place|preheat|combine|cook|whisk|pour|heat|serve|fold|blend|melt|sprinkle|boil|simmer|fry|""" +
            """roast|grill|chop|put|remove|transfer|toss|cover|beat|let|set|stick|top|layer|repeat|season|slice|cut|enjoy|spread|""" +
            """refrigerate|chill|freeze|store|garnish|drizzle|bring|reduce|drain|rinse)\b""",
    )
    private val TIMED = Regex("""(?i)\d+\s*(?:°|degrees|minutes?|mins?|hours?|hrs?)\b""")
    private val URL = Regex("""https?://""")
    /** "Recipe- https://…", or the "Recipe-" left when the link went to its own line. */
    private val LINK_LINE = Regex("""^\S{0,12}[\s:\-–]*https?://\S+\s*$|^(?i:recipe|full recipe|link)\s*[:\-–]+\s*$""")

    /** Words that show a bit of text is method, not chat. */
    private val METHOD_WORDS = Regex(
        """(?i)\b(\d+\s*(?:°|degrees|minutes?|mins?|hours?)|bake|cook|fry|air\s*fry|mix|stir|boil|simmer|roast|grill|preheat|whisk|blend|flip)\b""",
    )

    private fun isMeta(line: String) = META_LINE.matches(line) && !looksLikeIngredient(line)

    /** An amount and a unit up front: "1/2 stick butter", but not a title like "5 Minute Fudge". */
    private fun isMeasuredIngredient(line: String): Boolean =
        STARTS_WITH_AMOUNT.containsMatchIn(line) && IngredientParser.parse(line.replace(BULLET, "")).unit != null

    /** OCR breaks long sentences across lines; a new step starts at a number or after a full stop. */
    private fun joinWrappedSteps(lines: List<String>): List<String> {
        val steps = mutableListOf<StringBuilder>()
        var lastEndedSentence = true
        for (line in lines) {
            // A numbered or bulleted line always starts a new step.
            val marker = STEP_NUMBER.find(line) ?: BULLET.find(line)
            val text = if (marker != null) line.substring(marker.range.last + 1).trim() else line
            if (text.isEmpty()) continue
            if (marker != null || steps.isEmpty() || (lastEndedSentence && text.first().isUpperCase())) {
                steps += StringBuilder(text.replaceFirstChar { it.uppercase() })
            } else {
                steps.last().append(' ').append(text)
            }
            // Captions often end a sentence with an emoji instead of a full stop.
            val end = text.replace(TRAILING_EMOJI, "")
            lastEndedSentence = end.endsWith('.') || end.endsWith('!') || end.endsWith('?') || end.length < text.trimEnd().length
        }
        return steps.map { it.toString().trim() }.filter { it.isNotEmpty() }
    }
}
