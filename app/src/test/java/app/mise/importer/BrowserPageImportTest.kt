package app.mise.importer

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class BrowserPageImportTest {

    private val importer = RecipeLinkImporter()
    private val url = "https://example.com/crumbl-sugar-cookies/"

    @Test fun cloudflareChallengePageIsReportedAsBlocked() = runBlocking {
        val html = """
            <!DOCTYPE html><html><head><title>Just a moment...</title></head>
            <body><div id="challenge-error-text">Enable JavaScript and cookies to continue</div>
            <script src="https://challenges.cloudflare.com/cdn-cgi/challenge-platform/x.js"></script></body></html>
        """.trimIndent()
        val error = importer.fromPage(html, url).exceptionOrNull()
        assertTrue(error is SiteBlockedException)
        assertEquals(url, (error as SiteBlockedException).url)
    }

    @Test fun readsTheRecipeFromAPageTheBrowserLoaded() = runBlocking {
        val html = """
            <html><head><title>Crumbl Sugar Cookies</title>
            <script type="application/ld+json" class="yoast-schema-graph">
            {"@context":"https:\/\/schema.org","@graph":[
              {"@type":"Article","headline":"Crumbl Sugar Cookies"},
              {"@type":"Recipe","name":"Crumbl Sugar Cookies",
               "recipeYield":["12","12 Cookies"],"prepTime":"PT15M","cookTime":"PT15M",
               "recipeIngredient":["1 cup (222g) salted butter","1 cup (230g) granulated sugar","2 eggs"],
               "recipeInstructions":[{"@type":"HowToStep","text":"Preheat oven to 350°F."},
                                     {"@type":"HowToStep","text":"Scrape the sides and add in the flour, &amp; baking powder."}]}
            ]}
            </script></head><body></body></html>
        """.trimIndent()
        val recipe = importer.fromPage(html, url).getOrThrow()
        assertEquals("Crumbl Sugar Cookies", recipe.title)
        assertEquals(12, recipe.servings)
        assertEquals(3, recipe.ingredients.size)
        assertEquals("Scrape the sides and add in the flour, & baking powder.", recipe.steps[1])
        assertEquals(url, recipe.sourceUrl)
    }
}
