package app.mise.importer

import org.jsoup.Jsoup
import org.junit.Assert.assertEquals
import org.junit.Test

class PageImagesTest {

    private fun page(head: String = "", body: String = "") = Jsoup.parse(
        "<html><head>$head</head><body>$body</body></html>",
        "https://example.com/recipes/miso-salmon",
    )

    @Test fun collectsRecipeStepShareAndArticlePhotosInOrder() {
        val doc = page(
            head = """
                <meta property="og:image" content="https://example.com/share.jpg">
                <script type="application/ld+json">
                {"@type": "Recipe", "name": "Salmon",
                 "image": ["https://example.com/a.jpg", {"@type": "ImageObject", "url": "https://example.com/b.jpg"}],
                 "recipeInstructions": [
                   {"@type": "HowToSection", "itemListElement": [
                     {"@type": "HowToStep", "text": "Glaze.", "image": "https://example.com/step1.jpg"}
                   ]}
                 ]}
                </script>
            """,
            body = """<article><p><img src="/img/plated.jpg" width="800" height="600"></p></article>""",
        )
        assertEquals(
            listOf(
                "https://example.com/cover.jpg",
                "https://example.com/a.jpg",
                "https://example.com/b.jpg",
                "https://example.com/step1.jpg",
                "https://example.com/share.jpg",
                "https://example.com/img/plated.jpg",
            ),
            PageImages.collect(doc, cover = "https://example.com/cover.jpg"),
        )
    }

    @Test fun mergesSizesOfTheSamePhotoAndPrefersTheWidestSrcset() {
        val doc = page(
            head = """<meta property="og:image" content="https://example.com/wp-content/uploads/salmon.jpg">""",
            body = """
                <div class="entry-content">
                  <img src="data:image/gif;base64,R0lGOD" data-lazy-src="https://example.com/wp-content/uploads/salmon-300x200.jpg">
                  <img src="https://example.com/wp-content/uploads/rice-300x200.jpg"
                       srcset="https://example.com/wp-content/uploads/rice-300x200.jpg 300w, https://example.com/wp-content/uploads/rice-1200x800.jpg 1200w">
                </div>
            """,
        )
        assertEquals(
            listOf(
                "https://example.com/wp-content/uploads/salmon.jpg",
                "https://example.com/wp-content/uploads/rice-1200x800.jpg",
            ),
            PageImages.collect(doc, cover = null),
        )
    }

    @Test fun leavesOutLogosIconsThumbnailsAndSidebars() {
        val doc = page(
            body = """
                <header><img src="https://example.com/hero.jpg"></header>
                <article>
                  <img src="https://example.com/site-logo.png">
                  <img src="https://example.com/arrow.svg">
                  <img src="https://example.com/thumb.jpg" width="80" height="80">
                  <div class="related-posts"><img src="https://example.com/other-recipe.jpg"></div>
                  <div class="comment-list"><img src="https://example.com/reader.jpg"></div>
                  <img src="https://example.com/real.jpg">
                </article>
            """,
        )
        assertEquals(listOf("https://example.com/real.jpg"), PageImages.collect(doc, cover = null))
    }
}
