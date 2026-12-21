package app.mise.importer

import org.jsoup.Jsoup
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class JsonLdRecipeParserTest {

    private fun page(jsonLd: String, head: String = "") = Jsoup.parse(
        """
        <html><head>
        <title>Page title</title>
        $head
        <script type="application/ld+json">$jsonLd</script>
        </head><body></body></html>
        """.trimIndent(),
        "https://example.com/recipes/miso-salmon",
    )

    @Test fun readsAPlainRecipeObject() {
        val recipe = JsonLdRecipeParser.parse(
            page(
                """
                {
                  "@context": "https://schema.org",
                  "@type": "Recipe",
                  "name": "Miso Salmon Bowls &amp; Rice",
                  "image": ["https://example.com/a.jpg", "https://example.com/b.jpg"],
                  "recipeYield": "4 servings",
                  "prepTime": "PT15M",
                  "cookTime": "PT20M",
                  "totalTime": "PT35M",
                  "recipeCategory": "Dinner",
                  "keywords": "fish, quick, weeknight",
                  "recipeIngredient": ["1 ½ lb salmon fillets", "3 tbsp white miso", "a knob of ginger"],
                  "recipeInstructions": [
                    {"@type": "HowToStep", "text": "Whisk the glaze."},
                    {"@type": "HowToStep", "text": "Bake 12&ndash;15 minutes."}
                  ]
                }
                """,
            ),
        )!!

        assertEquals("Miso Salmon Bowls & Rice", recipe.title)
        assertEquals("https://example.com/a.jpg", recipe.imageUrl)
        assertEquals(4, recipe.servings)
        assertEquals(15, recipe.prepMinutes)
        assertEquals(20, recipe.cookMinutes)
        assertEquals(35, recipe.totalMinutes)
        assertEquals(3, recipe.ingredients.size)
        assertEquals("salmon fillets", recipe.ingredients[0].name)
        assertEquals(1, recipe.ingredientsNeedingReview.size)
        assertEquals(listOf("Whisk the glaze.", "Bake 12–15 minutes."), recipe.steps)
        assertEquals(listOf("Dinner", "fish", "quick", "weeknight"), recipe.tags)
        assertEquals("https://example.com/recipes/miso-salmon", recipe.sourceUrl)
    }

    @Test fun findsRecipeInsideGraph() {
        val recipe = JsonLdRecipeParser.parse(
            page(
                """
                {"@context": "https://schema.org", "@graph": [
                  {"@type": "WebPage", "name": "Not this"},
                  {"@type": ["Recipe", "NewsArticle"], "name": "Banana Bread",
                   "image": {"@type": "ImageObject", "url": "https://example.com/bread.jpg"},
                   "recipeYield": ["1", "1 loaf"],
                   "recipeIngredient": ["3 ripe bananas"],
                   "recipeInstructions": "Mash the bananas.\nMix everything.\n\nBake."}
                ]}
                """,
            ),
        )!!

        assertEquals("Banana Bread", recipe.title)
        assertEquals("https://example.com/bread.jpg", recipe.imageUrl)
        assertEquals(1, recipe.servings)
        assertEquals(listOf("Mash the bananas.", "Mix everything.", "Bake."), recipe.steps)
    }

    @Test fun flattensHowToSections() {
        val recipe = JsonLdRecipeParser.parse(
            page(
                """
                [{"@type": "Organization"}, {"@type": "Recipe", "name": "Layer Cake",
                  "recipeIngredient": ["2 cups flour"],
                  "recipeInstructions": [
                    {"@type": "HowToSection", "name": "Cake", "itemListElement": [
                      {"@type": "HowToStep", "text": "Mix."}, {"@type": "HowToStep", "text": "Bake."}]},
                    {"@type": "HowToSection", "name": "Frosting", "itemListElement": [
                      {"@type": "HowToStep", "text": "Whip."}]}
                  ]}]
                """,
            ),
        )!!

        assertEquals(listOf("Mix.", "Bake.", "Whip."), recipe.steps)
        // The section names are kept: "Cake" starts at the first step, "Frosting" at the third.
        assertEquals(mapOf(0 to "Cake", 2 to "Frosting"), recipe.stepSections)
    }

    @Test fun oneSectionAroundEverythingIsNotAGroup() {
        val recipe = JsonLdRecipeParser.parse(
            page(
                """
                {"@type": "Recipe", "name": "Soup", "recipeIngredient": ["1 onion"],
                  "recipeInstructions": [{"@type": "HowToSection", "name": "Instructions", "itemListElement": [
                    {"@type": "HowToStep", "text": "Chop."}, {"@type": "HowToStep", "text": "Simmer."}]}]}
                """,
            ),
        )!!

        assertEquals(emptyMap<Int, String>(), recipe.stepSections)
    }

    @Test fun fallsBackToOpenGraphImage() {
        val recipe = JsonLdRecipeParser.parse(
            page(
                """{"@type": "Recipe", "name": "Soup", "recipeIngredient": ["1 onion"]}""",
                head = """<meta property="og:image" content="/img/soup.jpg">""",
            ),
        )!!

        assertEquals("https://example.com/img/soup.jpg", recipe.imageUrl)
    }

    @Test fun returnsNullWhenThereIsNoRecipe() {
        assertNull(JsonLdRecipeParser.parse(page("""{"@type": "Article", "name": "News"}""")))
    }

    @Test fun ignoresBrokenJson() {
        assertNull(JsonLdRecipeParser.parse(page("""{"@type": "Recipe", """)))
    }

    @Test fun parsesIsoDurations() {
        assertEquals(90, Durations.parseIsoMinutes("PT1H30M"))
        assertEquals(20, Durations.parseIsoMinutes("P0DT0H20M"))
        assertEquals(120, Durations.parseIsoMinutes("PT2H"))
        assertNull(Durations.parseIsoMinutes("PT0M"))
        assertNull(Durations.parseIsoMinutes(""))
    }

    @Test fun extractsUrlFromSharedText() {
        assertEquals(
            "https://example.com/r/123",
            RecipeLinkImporter.extractUrl("Look at this! https://example.com/r/123. So good"),
        )
        assertNull(RecipeLinkImporter.extractUrl("no link here"))
    }

    @Test fun readsOddDurationFormats() {
        assertEquals(35, Durations.parseIsoMinutes("P0Y0M0DT0H35M0.000S"))
        assertNull(Durations.parseIsoMinutes("P0Y0M0DT0H0M0S"))
        assertEquals(20, Durations.parseIsoMinutes("20 minutes"))
        assertEquals(90, Durations.parseIsoMinutes("1 hour 30 mins"))
        assertEquals(60, Durations.parseIsoMinutes("1 hr"))
        assertNull(Durations.parseIsoMinutes("PT0S"))
    }

    @Test fun takesCookTimeFromPerformTime() {
        val recipe = JsonLdRecipeParser.parse(
            page("""{"@type":"Recipe","name":"Wingstop Corn","prepTime":"PT10M","performTime":"PT5M","totalTime":"PT15M"}"""),
        )!!
        assertEquals(5, recipe.cookMinutes)
    }

    @Test fun picksTheFullSizePhotoOverThumbnails() {
        val recipe = JsonLdRecipeParser.parse(
            page(
                """{"@type":"Recipe","name":"Onion Boil","image":[
                "https://example.com/uploads/onion-225x225.jpg","https://example.com/uploads/onion-260x195.jpg",
                "https://example.com/uploads/onion-320x180.jpg","https://example.com/uploads/onion.jpg"]}""",
            ),
        )!!
        assertEquals("https://example.com/uploads/onion.jpg", recipe.imageUrl)
        val crops = JsonLdRecipeParser.parse(
            page(
                """{"@type":"Recipe","name":"Corn","image":[
                "https://example.com/u/corn-720x720.jpg","https://example.com/u/corn-720x540.jpg","https://example.com/u/corn-735x1103.jpg"]}""",
            ),
        )!!
        assertEquals("https://example.com/u/corn-735x1103.jpg", crops.imageUrl)
    }
}
