package app.mise.importer

/**
 * Video captions often reach us as one long line: TikTok, for one, flattens the line breaks a
 * creator typed into single or double spaces. This puts the breaks back so [TextRecipeParser]
 * can find the headings, ingredients and steps.
 */
object CaptionText {

    private val HASHTAG = Regex("""#[\p{L}\p{N}_]+""")
    /** "@Kinder's" -> "Kinder's"; only at the start of a word, so "f@t" stays. */
    private val MENTION = Regex("""(?<![\p{L}\p{N}])@(?=[\p{L}\p{N}_])""")
    private val WIDE_SPACE = Regex("""[     　]""")
    /** "—————", "-----", "______": a divider line between parts of the caption. */
    private val DIVIDER = Regex("""\s*[—–\-_=~]{4,}\s*""")
    /** A method verb glued to the end of an ingredient: "…banilla essence Mix dry ingredients…". */
    private val GLUED_STEP = Regex(
        """(?<=\p{Ll})\s+(?=(?:Mix|Add|Bake|Stir|Place|Preheat|Pre-heat|Combine|Cook|Whisk|Pour|Heat|Serve|Fold|Blend|Melt|""" +
            """Sprinkle|Boil|Simmer|Fry|Roast|Grill|Chop|Put|Remove|Transfer|Toss|Cover|Beat)\s+\p{Ll})""",
    )
    /** The same, written in lowercase: "…chocolate chips cream together the butter…". */
    private val GLUED_LOWER_STEP = Regex(
        """(?<=\p{Ll})\s+(?=(?:cream|mix|stir|whisk|combine|add|bake|beat|fold|melt|place|pour|preheat|heat)\s+""" +
            """(?:together|the|in|all|everything|until|well)\b)""",
    )
    /** A capitalised food after a lowercase item: "…teaspoon of oregano Sesame seeds…". */
    private val GLUED_FOOD = Regex("""(?<=\p{Ll})\s+(?=(\p{Lu}\p{Ll}+)(?:\s+(\p{Ll}+))?)""")
    private val FOOD_NAMES: Set<String> by lazy {
        app.mise.domain.NutritionCalculator.INGREDIENT_NAMES.map { it.lowercase() }.toSet()
    }

    /** TikTok's "Reply to @someone" / "Replying to @someone" in front of a video made as an answer. */
    private val REPLY = Regex("""^\s*Repl(?:y|ying) to @\S+\s*""", RegexOption.IGNORE_CASE)
    /** "👩‍🍳: @guacmylife", "Recipe by @someone": a credit, not part of the recipe. */
    private val CREDIT = Regex(
        """\s*(?:[👩👨🧑][\x{1F3FB}-\x{1F3FF}]?‍🍳|(?i:credit|recipe by|inspired by|original recipe by))\s*:?\s*@[\p{L}\p{N}_.]+""",
    )
    /** TikTok's search text tacked on the end: "How to make homemade salad dressing Recipes on TikTok". */
    private val SEO_TRAILER = Regex("""\s+[^.!?\n]{0,80}\bon TikTok\s*$""")
    /** TikTok's search words after the hashtags: "#viral  FYP Meal Plan Weeknight Dinners". */
    private val TAG_TRAILER = Regex("""(?<=#[\p{L}\p{N}_]{1,40})\s{2,}(?:\p{Lu}[\p{L}'’]*\s+){1,7}\p{Lu}[\p{L}'’]*\s*$""")
    /** "(I used @Ball Park beef) @Kinder's Seasonings…": a brand mention after a note starts a new item. */
    private val MENTION_AFTER_NOTE = Regex("""(?<=\))\s+(?=@[\p{L}\p{N}_])""")
    /** "3-4 lb Chuck Roast Salt, pepper, and garlic powder": seasoning glued to the item before it. */
    private val SALT_AND_PEPPER = Regex("""(?<=\p{L})\s+(?=Salt\s*(?:,|and\b|&)\s*(?:black\s+)?pepper)""")
    /** "1️⃣ Bring a pot…": keycap digits used as step numbers. */
    private val KEYCAP = Regex("""(\d{1,2})️?⃣\s*""")

    /** "INGREDIENTS:", "How to make:" (any case, with a colon) or a capitalised heading word on its own. */
    private val HEADING = Regex(
        """\s*\b((?i:(?:cooking\s+)?(?:ingredients?|instructions|directions)|method|steps|how to make(?: it)?|""" +
            """ingredientes|preparaci[oó]n|elaboraci[oó]n|instrucciones|pasos)(?=\s*:)|""" +
            """Ingredients|INGREDIENTS|Instructions|INSTRUCTIONS|Directions|DIRECTIONS|Method|METHOD|Steps|STEPS|""" +
            """Ingredientes|INGREDIENTES|Preparación|PREPARACIÓN|Elaboración|ELABORACIÓN)\b""" +
            // "Ingredients below!" points at the list; it isn't the heading.
            """(?!\s+(?i:below|above|list|in\b|are\b|you\b))\s*:?\s*""",
    )
    private val STEP_HEADING = Regex(
        """(?i)(?:cooking\s+)?(?:instructions|directions)|method|steps|how to make(?: it)?|preparaci[oó]n|elaboraci[oó]n|instrucciones|pasos""",
    )

    /**
     * "You'll need:", "Here's what you need:", "Here's the recipe:", "Here's how to make it:",
     * "Ingredients you'll need:", "Recipe:", "Recipe-": an ingredient list follows.
     */
    private val NEED_HEADING = Regex(
        """\s*(?<![\p{L}])(?:(?i:here(?:'|’)?s\s+)?(?:(?i:ingredients\s+)?(?i:what\s+)?(?i:you(?:'|’)?ll|you\s+will|you)\s+(?i:need)|""" +
            """(?<=(?i:here(?:'|’)?s)\s)(?i:the\s+recipe|how(?:\s+to\s+make\s+(?:it|them|this))?))\s*:|""" +
            // "Recipe:" opening a part of the caption, not "hot pocket recipe👇", "Full recipe:" or "Recipe- https://…".
            """(?<![\p{L},]\s)(?i:recipe)\s*(?:[:\-–—]+|(?:[⬇👇][️\x{1F3FB}-\x{1F3FF}]*\s*)+)(?!\s*https?:))\s*""",
    )
    /** "Lamb: 8-10 Lamb Chops", "Mint Chimichurri: ½ cup…": a capitalised group heading before an amount. */
    private val CAP_SUBHEADING = Regex(
        // After a lowercase word, so "Olive Oil: 1/3 cup" (a name and its amount) isn't split at "Oil:".
        """(?<=[\p{Ll}\d).,]\s)(?<!(?i:for|the)\s)(?<!\p{Lu}[\p{Ll}'’]{0,20}\s)""" +
            """((?:$NOT_LABEL\p{Lu}[\p{L}'’]*[ ]){0,2}$NOT_LABEL\p{Lu}[\p{L}'’]*)\s*:\s*(?=[\d½⅓⅔¼¾⅛])""",
    )
    /** Words that label servings, times or macros, never a group heading. */
    private const val NOT_LABEL =
        """(?!(?i:serves|servings?|yield|makes|prep|cook|total|calories|protein|carbs|fat|step|time|people|minutes?)\b)"""
    /** "…and easy #nutella tarts takes…": a hashtag inside a sentence keeps its word. */
    private val INLINE_HASHTAG = Regex("""#([\p{L}\p{N}_]+)(?=\s+\p{Ll})""")

    /** "Nutella - 1 Tbsp Cream Cheese - 1 Tbsp Egg - 1": the name first, then the amount. */
    private val NAME_DASH_AMOUNT = Regex(
        """(?<![\p{L}])((?:\p{Lu}[\p{L}'’]*[ ]){0,2}\p{Lu}[\p{L}'’]*)[ ]+[-–][ ]+""" +
            """(\d+(?:/\d+)?(?:\s*(?i:tbsps?|tsps?|cups?|g|kg|ml|oz|lbs?|tablespoons?|teaspoons?)\b)?)(?=\s|$)""",
    )
    /** A list whose first dash comes straight after a heading and before an amount: "Ingredients: - 700g …". */
    private val DASH_FIRST = Regex("""(?:^|[:)\n])\s*[-–]\s*[\d½⅓⅔¼¾⅛]""")
    /** "…, to taste Jasmine rice…": a phrase that ends an item, before the next capitalised one. */
    private val ITEM_END = Regex(
        // Lowercase or bracketed only, so a heading like "OPTIONAL PINEAPPLE:" stays whole.
        """(?<=to taste|to serve|to season|for serving|for garnish|as needed|as desired|\((?i:optional)\))\s+(?=\p{Lu})""",
    )
    /** "…lemon 1 garlic clove Pinch of salt Handful of parsley", "Juice of half a lemon": items with no number. */
    private val WORD_ITEM_START = Regex(
        """(?<=[\p{L})])\s+(?=(?i:(?:juice|zest)\s+of|(?:a\s+)?(?:pinch|handful|dash|splash|drizzle)\s+of|handful|pinch|pizca)\b)""",
    )
    /** "…oil. 2 Buenas cebolla. 4 dientes de ajo.": items written as short sentences. */
    private val DOT_ITEM =
        Regex("""(?<=[.!?])\s+(?=[\d½⅓⅔¼¾⅛]\S*\s+(?!(?i:degrees?|minutes?|mins?|hours?|hrs?|seconds?|f|c)\b)\p{L})""")
    /** The same inside an ingredient line: "…pimentón dulce. Sal. Para la salsa." */
    private val DOT_WORD_ITEM = Regex(
        // Not after a unit's full stop: "12 oz. Extra Wide Egg Noodles".
        """(?<=\p{Ll}\.)(?<!(?i:\boz|\blbs?|\btbsp|\btsp|\bpkg|\bapprox|\bg|\bkg|\bml|\bc|\bt|\bpt|\bqt)\.)\s+(?=\p{Lu})""",
    )
    /** "Serves 4", "Prep time: 5 mins", "Makes 6-8 servings" glued to the text before them. */
    private val META = Regex(
        """(?<=\S)(?<!(?i:recipe))\s+(?=(?i:recipe\s+)?(?i:serves|servings|yield|makes)\s*:?\s*(?:\d|(?i:several|about|a\s+few)\b)|(?i:prep|cook|total)(?:\s*time)?\s*:\s*\d|""" +
            """⏲|⏱|🕒|⏰)""",
    )

    /** Bullets start a list item even when glued to it ("tortellini •1 can…", "▪️Cucumber"). */
    private val BULLET_MARK = Regex("""\s*[•▪●◦]+️?\s*""")
    /** " * 1.5 cups flour * …": asterisks used as bullets. */
    private val STAR_ITEM = Regex("""(?:^|\s+)\*\s+""")

    /** Section separators creators type between parts of a caption. */
    private val SEPARATOR = Regex("""\s+[·|]+\s+""")
    /** "502 Calories | 49g Protein | 45g Carbs": one nutrition line, not separate sections. */
    private val MACRO_BAR = Regex("""(?i)(calories|kcals?|protein|carbs?|carbohydrates|fats?|f@t)\s*\|\s*(?=\d)""")

    /** "…together 2) Fold in…", "…aside. 2. In a bowl…": a numbered step running on from the one before. */
    private val NUMBERED_STEP = Regex("""(?:^|(?<=\S)\s+)(?=(\d{1,2})[.)]\s*\p{L})""")
    private val FIRST_STEP = Regex("""^1[.)]\s*\p{L}""")

    /** "-Set smoker…", " - add to crock pot": a dash that starts a list item. */
    // Also before an amount ("- 1kg pork belly"), but not in a range ("20 - 30 minutes").
    private val DASH_ITEM = Regex("""(?:^|(?<![\d\s])\s+)[-–—]\s?(?=[\p{L}\p{N}½⅓⅔¼¾⅛])""")

    /** A sub-heading glued to the end of a list item: "…, salt Stir fry:", "…, chopped toppings:". */
    private val TRAILING_SUBHEADING = Regex("""\s+(\p{Lu}[\p{L}']*(?:\s+[\p{L}']+){0,2}|[\p{L}']+):$""")
    /** "FOR THE GRAVY:", "SERVING:", "For the sauce:" inside a run of text: a group heading. */
    private val INLINE_SUBHEADING = Regex(
        """(?<![\p{L}])(?!(?:CALORIES|PROTEIN|CARBS?|FATS?|KCALS?)\b)((?:\p{Lu}{2,}\s+){0,3}\p{Lu}{2,}|""" +
            """For\s+(?:the\s+)?\p{L}+(?:\s+\p{L}+)?|\p{L}+(?:[ ]\p{L}+)?[ ]\([^)]{1,30}\))\s*:\s*""",
    )

    private const val AMOUNT =
        """(?:\d+(?:\s+and\s+(?:a\s+)?half)?(?:\s+\d+/\d+|\s*[½⅓⅔¼¾⅛])?(?:[./]\d+)?(?:\s*-\s*\d+(?:[./]\d+)?)?|[½⅓⅔¼¾⅛]|""" +
            """half|one|two|three|four|(?:a\s+)?quarter|third|eighth)"""
    private const val UNIT =
        """(?:cups?|c|tbsps?|tbs|tablespoons?|t|tsps?|teaspoons?|oz|ounces?|lbs?|pounds?|g|gr|grams?|kg|ml|l|liters?|litres?|cloves?|cans?|""" +
            """packages?|packets?|packs?|pkgs?|bags?|box(?:es)?|jars?|bottles?|bulbs?|cubes?|fillets?|pieces?|handfuls?|pints?|quarts?|parts?|""" +
            """ct|sticks?|slices?|pinch(?:es)?|dash(?:es)?|large|medium|small|whole|heads?|bunch(?:es)?|sprigs?|eggs?|""" +
            // Spanish: taza, cucharada, cucharadita, cda, cdta, pizca, diente, rama, chorrito, lata, sobre.
            """tazas?|cucharadas?|cucharaditas?|cdas?|cdtas?|cditas?|pizcas?|dientes?|ramas?|chorritos?|latas?|sobres?)"""

    /** A quantity and unit after a word ("…cheese 2 cup shredded…", "…sweet! 1/2 a cup…") starts a new ingredient. */
    private val INGREDIENT_START = Regex(
        // \p{Cs}: an emoji is two UTF-16 chars, and the lookbehind sees its second half ("try😋 1 part EVOO").
        """(?<=[\p{L})!.,%\p{So}\p{Cs}])\s+(?=$AMOUNT\s*(?:\([^)]{1,20}\)\s*)?(?:(?:an?|of\s+an?)\s+)?$UNIT(?!\p{L}))""",
        RegexOption.IGNORE_CASE,
    )
    /** A bare count after a word in an ingredient line ("…tomatoes 1 shallot…", "…leaves 4 bay leaves"). */
    private val COUNT_START = Regex(
        """(?<=[\p{L})])\s+(?=\d+(?:/\d+)?\s+(?!(?:min|mins|minutes?|hours?|hrs?|secs?|seconds?|degrees?|days?|servings?|people|times|x|or|to)\b)\p{L})""",
        RegexOption.IGNORE_CASE,
    )
    private val STARTS_WITH_AMOUNT =
        Regex("""^[-*]?\s*(\d|[½⅓⅔¼¾⅛]|(?i:(?:a\s+)?(?:pinch|handful|dash|juice|zest|half|quarter|eighth)\b))""")
    /** Words that tie an amount to what comes before: "4 x 400g", "1/3 cup + 2 tbsp", "or 2 cups". */
    private val JOINERS = setOf(
        "x", "+", "or", "to", "about", "around", "approx", "of", "for", "at", "by", "per", "than", "plus", "&", "use",
        "with", "into", "in", "each", "a", "an", "o", "y",
    )

    /** Leaves text that already has line breaks alone. */
    fun reflow(text: String): String {
        // TikTok keeps some of the creator's spacing as non-breaking spaces, which regex \s misses.
        val trimmed = text.replace(WIDE_SPACE, " ").trim().replace(REPLY, "")
        if (trimmed.lines().size > 3 || trimmed.length < 80) return trimmed.replace(HASHTAG, " ").trim()

        var flat = trimmed
            .replace(CREDIT, " ")
            .replace(INLINE_HASHTAG, "$1")
            .replace(TAG_TRAILER, "")
            .replace(HASHTAG, " ")
            .replace(SEO_TRAILER, "")
            .replace(MENTION_AFTER_NOTE, "\n")
            .replace(MENTION, "")
            .replace(KEYCAP, " $1) ")
            .replace(DIVIDER, "\n")
            .replace(META, "\n")
            .replace(NEED_HEADING, "\nIngredients\n")
            .replace(HEADING) { "\n${it.groupValues[1]}\n" }
            .replace(INLINE_SUBHEADING) { "\n${it.groupValues[1]}:\n" }
            .replace(CAP_SUBHEADING) { "\n${it.groupValues[1]}:\n" }
        // "Nutella - 1 Tbsp Cream Cheese - 1 Tbsp": turned round to "1 Tbsp Nutella" before dashes become bullets.
        // Not when dashes come before the amounts ("(for 4 servings) - 700g Cubed Chicken - 2 tsp Basil").
        if (NAME_DASH_AMOUNT.findAll(flat).count() >= 2 && !DASH_FIRST.containsMatchIn(flat)) {
            flat = flat.replace(NAME_DASH_AMOUNT, "\n$2 $1\n")
        }
        flat = flat
            .replace(BULLET_MARK, "\n")
            .replace(MACRO_BAR, "$1 ")
            .replace(SEPARATOR, "\n")
            // Creators type a lone "." to keep a blank line; it arrives as " . ".
            .replace(Regex("""\s+\.(?=\s)"""), "\n")
        flat = splitNumberedSteps(flat)
        // Dashes count as list markers only when the caption uses them as a list (counted before
        // asterisk bullets become dashes, so "2 eggs - beaten" in a "*" list stays whole).
        if (DASH_ITEM.findAll(flat).count() >= 2) flat = flat.replace(DASH_ITEM, "\n- ")
        if (STAR_ITEM.findAll(flat).count() >= 2) flat = flat.replace(STAR_ITEM, "\n- ")

        val lines = flat
            // "1.  In a bowl": the step number stays with its step.
            .replace(Regex("""(?m)^(\d{1,2}[.)])[ \t]{2,}"""), "$1 ")
            .replace(Regex("""[ \t]{2,}"""), "\n")
            .lines()
            .map { it.trim() }
            .filter { it.isNotEmpty() }

        // Only the part before the steps holds ingredients; step text mentions amounts too.
        val stepsAt = lines.indexOfFirst { it.matches(STEP_HEADING) || FIRST_STEP.containsMatchIn(it) }
            .let { if (it < 0) lines.size else it }
        // Nutrition lines ("270 calories 28g protein…") look like amounts but aren't ingredients.
        return lines.mapIndexed { i, line ->
            if (i < stepsAt && TextRecipeParser.nutritionIn(line) == null) {
                val split = if (line.startsWith("- ")) line.replace(TRAILING_SUBHEADING, "\n$1:") else line
                split.split('\n').joinToString("\n") { part ->
                    val measured = splitAt(
                        splitAt(splitAt(splitAt(splitAt(part, DOT_ITEM), INGREDIENT_START), ITEM_END), WORD_ITEM_START),
                        SALT_AND_PEPPER,
                    )
                    measured.split('\n').joinToString("\n") {
                        if (STARTS_WITH_AMOUNT.containsMatchIn(it)) {
                            val items = splitAt(splitAt(splitAt(splitAt(it, GLUED_STEP), GLUED_LOWER_STEP), COUNT_START), DOT_WORD_ITEM)
                            splitGluedFood(items)
                        } else {
                            it
                        }
                    }
                }
            } else {
                line
            }
        }
            .joinToString("\n")
    }

    /** Hashtags that say nothing about the dish. */
    private val GENERIC_TAGS = setOf(
        "fyp", "foryou", "foryoupage", "fy", "viral", "trending", "trend", "explore", "explorepage", "food", "foodie", "foodies",
        "foodlover", "foodblogger", "recipe", "recipes", "recipeoftheday", "recipeideas", "recipeshare", "easyrecipe", "easyrecipes",
        "cooking", "cook", "cookwithme", "yummy", "delicious", "homemade", "homecooking", "asmr", "cookingasmr", "instafood",
        "creatorsearchinsights", "learnontiktok", "foodtok", "recipevideo", "recipetutorial", "cookingtutorial", "foodvideo",
    )

    /**
     * The caption's hashtags as recipe tags ("#airfryer #steak" -> "airfryer", "steak"), without
     * TikTok's own ("#fyp", "#foodtok") or generic ones, at most six.
     */
    fun tags(caption: String): List<String> =
        HASHTAG.findAll(caption)
            .map { it.value.drop(1).lowercase() }
            .filter { tag ->
                tag.length in 3..30 && tag !in GENERIC_TAGS && !tag.any { it.isDigit() } &&
                    listOf("tiktok", "fyp", "viral", "insta", "reels", "foryou", "creator").none { it in tag }
            }
            .distinct()
            .take(6)
            .toList()

    /** Words that end in a full stop without ending the sentence. */
    private val ABBREVIATIONS = setOf(
        "tbsp", "tsp", "approx", "min", "mins", "hr", "hrs", "oz", "lb", "lbs", "pkg", "etc", "e.g", "i.e", "vs", "no", "st",
        "dr", "mr", "mrs", "ms", "fl", "pt", "qt", "sec", "secs", "temp", "deg", "c", "f",
    )

    /**
     * Creators often write the whole method as one paragraph. A step of four or more sentences
     * is split into one step per sentence, so cook mode can go through it a sentence at a time.
     */
    fun splitParagraphSteps(steps: List<String>): List<String> = steps.flatMap { step ->
        val sentences = mutableListOf<String>()
        var from = 0
        for (m in Regex("""[.!?]+\s+(?=[\p{L}\d])""").findAll(step)) {
            val word = step.substring(from, m.range.first).substringAfterLast(' ').lowercase().trimStart('(')
            if (word in ABBREVIATIONS) continue
            sentences += step.substring(from, m.range.first + m.value.trimEnd().length).trim()
            from = m.range.last + 1
        }
        sentences += step.substring(from).trim()
        val parts = sentences.filter { it.isNotEmpty() }
        if (parts.size >= 4) parts.map { s -> s.replaceFirstChar { it.uppercase() } } else listOf(step)
    }

    /**
     * Splits off a capitalised food glued to a lowercase item ("1/2 teaspoon of oregano Sesame seeds").
     * Only in lines written in lowercase, since "700g Cubed Chicken Breast" capitalises every word.
     */
    private fun splitGluedFood(text: String): String = text.split('\n').joinToString("\n") { line ->
        val m = GLUED_FOOD.findAll(line).firstOrNull { m ->
            val before = line.substring(0, m.range.first)
            val one = m.groupValues[1].lowercase().removeSuffix("s")
            val two = "$one ${m.groupValues[2].lowercase().removeSuffix("s")}".trim()
            // The item before must be complete: it ends in a food ("oregano", "tomato paste"), not "1 cup" or "shredded".
            val words = before.trim().split(' ')
            val previous = words.last().lowercase().removeSuffix("s")
            val previousTwo = words.takeLast(2).joinToString(" ").lowercase().removeSuffix("s")
            // Single capitals are units ("2 T tomato paste"), not a capitalised line.
            val lowercaseLine = words.none { w -> w.length > 1 && w.any { it.isUpperCase() } }
            lowercaseLine && (previous in FOOD_NAMES || previousTwo in FOOD_NAMES) && (one in FOOD_NAMES || two in FOOD_NAMES)
        }
        if (m == null) line else line.substring(0, m.range.first) + "\n" + line.substring(m.range.last + 1)
    }

    /** Breaks [line] at each match of [at], except inside brackets or after a word like "x" or "or". */
    private fun splitAt(line: String, at: Regex): String {
        val cuts = at.findAll(line).map { it.range }.filter { range ->
            val before = line.substring(0, range.first)
            val open = before.count { it == '(' || it == '[' } > before.count { it == ')' || it == ']' }
            val previous = before.trimEnd().substringAfterLast(' ').lowercase()
            // "1 and half packs": the half belongs to the 1.
            val half = previous == "and" && Regex("""^\s*(?:a\s+)?half\b""", RegexOption.IGNORE_CASE).containsMatchIn(line.substring(range.first))
            !open && previous !in JOINERS && !half
        }.toList()
        if (cuts.isEmpty()) return line
        val out = StringBuilder()
        var from = 0
        for (cut in cuts) {
            out.append(line, from, cut.first).append('\n')
            from = cut.last + 1
        }
        return out.append(line, from, line.length).toString()
    }

    /**
     * "1. Mix… 2. Bake…": numbers count as step markers only when they run 1, 2, 3…, so a
     * stray "Bake for 2. Then…" or "180 degrees. 3 eggs" is left alone.
     */
    private fun splitNumberedSteps(text: String): String {
        val cuts = mutableListOf<IntRange>()
        var sequence = mutableListOf<IntRange>()
        var expected = 1
        for (m in NUMBERED_STEP.findAll(text)) {
            val n = m.groupValues[1].toInt()
            when {
                n == expected -> { sequence += m.range; expected++ }
                // A creator's slip ("…6. 7. 6. 7.") still marks a step once the list is under way.
                sequence.size >= 3 && n in 2 until expected && n >= expected - 2 -> { sequence += m.range; expected = n + 1 }
                n == 1 -> {
                    if (sequence.size >= 2) cuts += sequence
                    sequence = mutableListOf(m.range)
                    expected = 2
                }
            }
        }
        if (sequence.size >= 2) cuts += sequence
        if (cuts.isEmpty()) return text
        val out = StringBuilder()
        var from = 0
        for (cut in cuts.sortedBy { it.first }) {
            out.append(text, from, cut.first).append('\n')
            from = cut.last + 1
        }
        return out.append(text, from, text.length).toString()
    }

    /**
     * The spoken words of a WebVTT subtitle file (TikTok's speech-to-text of a video), as one
     * paragraph: the header, cue numbers, timings, notes and styling tags are dropped.
     */
    fun webVttText(vtt: String): String {
        val words = mutableListOf<String>()
        var skipBlock = false
        for (raw in vtt.lines()) {
            val line = raw.trim()
            if (line.isEmpty()) { skipBlock = false; continue }
            if (skipBlock) continue
            if (line.startsWith("WEBVTT") || line.startsWith("NOTE") || line == "STYLE" || line == "REGION") { skipBlock = true; continue }
            if ("-->" in line || line.all { it.isDigit() }) continue
            words += line.replace(Regex("""<[^>]*>"""), "").trim()
        }
        return words.filter { it.isNotEmpty() }.joinToString(" ").replace(Regex("""\s+"""), " ").trim()
    }
}
