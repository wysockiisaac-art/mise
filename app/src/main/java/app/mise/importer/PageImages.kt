package app.mise.importer

import org.jsoup.nodes.Document
import org.jsoup.nodes.Element
import java.net.URL

/**
 * Every picture on a recipe page that could be its cover, offered during review: the recipe
 * data's own photos and step photos, the page's share images, then the photos in the article.
 * Logos, icons, tiny images and pictures from sidebars, comments and "related recipes" are
 * left out, as are different sizes of the same photo.
 */
object PageImages {
    const val MAX = 12

    /** [cover] (the import's chosen image) comes first so it's never dropped as a duplicate. */
    fun collect(document: Document, cover: String?): List<String> {
        val base = document.location()
        val found = buildList {
            cover?.let(::add)
            addAll(JsonLdRecipeParser.images(document))
            document.select(
                "meta[property=og:image], meta[property=og:image:url], meta[property=og:image:secure_url], " +
                    "meta[name=twitter:image], meta[property=twitter:image]",
            ).forEach { add(it.attr("content")) }
            addAll(articleImages(document))
        }
        val seen = mutableSetOf<String>()
        return found.asSequence()
            .mapNotNull { resolve(base, it.trim()) }
            .filterNot(::isJunk)
            .filter { seen.add(key(it)) }
            .take(MAX)
            .toList()
    }

    private val CONTENT = listOf(".entry-content", ".post-content", ".article-content", "article", "main", "[itemtype~=(?i)schema.org/Recipe]")
    private val CHROME_TAGS = setOf("nav", "header", "footer", "aside", "form")
    private val CHROME_CLASS = Regex(
        """^(.*related.*|comments?|comment-.*|.*-comments?|sidebar.*|.*-sidebar|widget.*|.*-widget|ads?|.*-ads?|advert.*|author.*|.*-author|newsletter.*)$""",
        RegexOption.IGNORE_CASE,
    )

    private fun articleImages(document: Document): List<String> {
        val scope = CONTENT.firstNotNullOfOrNull { document.selectFirst(it) } ?: document.body() ?: return emptyList()
        return scope.select("img").mapNotNull { img ->
            if (tooSmall(img) || inChrome(img, scope)) return@mapNotNull null
            largest(img.attr("data-lazy-srcset").ifBlank { img.attr("data-srcset") }.ifBlank { img.attr("srcset") })
                ?: listOf("data-lazy-src", "data-src", "data-original", "src")
                    .map { img.attr(it).trim() }
                    .firstOrNull { it.isNotEmpty() && !it.startsWith("data:") }
        }
    }

    /** Width or height set below 200px: thumbnails, buttons and icons. */
    private fun tooSmall(img: Element): Boolean =
        listOf("width", "height").any { (img.attr(it).toIntOrNull() ?: Int.MAX_VALUE) < 200 }

    private fun inChrome(img: Element, scope: Element): Boolean =
        img.parents().takeWhile { it !== scope }.any { p ->
            p.tagName() in CHROME_TAGS || (p.classNames() + p.id()).any { it.isNotEmpty() && CHROME_CLASS.matches(it) }
        }

    /** The widest entry of a srcset ("a.jpg 300w, b.jpg 1200w" -> "b.jpg"). */
    private fun largest(srcset: String): String? =
        srcset.split(',')
            .mapNotNull { entry ->
                val parts = entry.trim().split(Regex("""\s+"""))
                val url = parts.firstOrNull()?.takeIf { it.isNotEmpty() && !it.startsWith("data:") } ?: return@mapNotNull null
                url to (parts.getOrNull(1)?.trimEnd('w', 'x')?.toDoubleOrNull() ?: 1.0)
            }
            .maxByOrNull { it.second }
            ?.first

    private fun resolve(base: String, url: String): String? {
        if (url.isEmpty() || url.startsWith("data:")) return null
        val absolute = if (base.isBlank()) url else runCatching { URL(URL(base), url).toString() }.getOrNull() ?: return null
        // A "#primaryimage" reference points at other JSON-LD, not a picture.
        return absolute.takeIf { it.startsWith("http") && '#' !in it }
    }

    private val JUNK_NAME = Regex("""(?i)(logo|icon|avatar|gravatar|sprite|badge|emoji|pixel|spacer|placeholder|blank|lazy)""")

    private fun isJunk(url: String): Boolean {
        val path = url.substringBefore('?')
        val ext = path.substringAfterLast('.', "").lowercase()
        return ext in setOf("svg", "gif", "ico") || JUNK_NAME.containsMatchIn(path.substringAfterLast('/')) || "gravatar.com" in url
    }

    /** Sizes of one photo share a key: ".../salmon-1200x800.jpg" and ".../salmon.jpg?w=300" match. */
    private fun key(url: String): String =
        url.substringBefore('?').lowercase()
            .replace(Regex("""-\d+x\d+(?=\.\w+$)"""), "")
            .replace(Regex("""-scaled(?=\.\w+$)"""), "")
            .substringAfter("://")
}
