package app.mise.domain

import java.net.URI

/**
 * Spots a recipe being imported that's already in the library: the same page or post (however
 * the link was shared), or the same title.
 */
object DuplicateRecipes {

    data class Saved(val id: Long, val title: String, val sourceUrl: String?)

    /** The saved recipe the import repeats, link matches first; null when it's new. */
    fun find(title: String, sourceUrl: String?, saved: List<Saved>): Saved? {
        val key = sourceUrl?.let(::linkKey)
        if (key != null) saved.firstOrNull { s -> s.sourceUrl?.let(::linkKey) == key }?.let { return it }
        val name = titleKey(title) ?: return null
        return saved.firstOrNull { titleKey(it.title) == name }
    }

    private val POST_ID = Regex("""/(?:video|photo)/(\d{8,})""")
    private val INSTAGRAM = Regex("""/(?:p|reel|reels|tv)/([A-Za-z0-9_-]+)""")
    private val YOUTUBE_SHORT = Regex("""/shorts/([A-Za-z0-9_-]+)""")

    /**
     * One key per page or post: TikTok and Instagram by post id, YouTube by video id, other pages
     * by host and path, without "www.", tracking parameters or a trailing slash.
     */
    fun linkKey(url: String): String? {
        val uri = runCatching { URI(url.trim()) }.getOrNull() ?: return null
        val host = uri.host?.lowercase()?.removePrefix("www.")?.removePrefix("m.") ?: return null
        val path = uri.rawPath.orEmpty()
        return when {
            host.endsWith("tiktok.com") -> POST_ID.find(path)?.let { "tiktok:${it.groupValues[1]}" } ?: "$host$path"
            host.endsWith("instagram.com") -> INSTAGRAM.find(path)?.let { "instagram:${it.groupValues[1]}" } ?: "$host$path"
            host == "youtu.be" -> "youtube:${path.trim('/')}"
            host.endsWith("youtube.com") ->
                YOUTUBE_SHORT.find(path)?.let { "youtube:${it.groupValues[1]}" }
                    ?: uri.rawQuery?.split('&')?.firstOrNull { it.startsWith("v=") }?.let { "youtube:${it.removePrefix("v=")}" }
                    ?: "$host$path"
            else -> "$host${path.trimEnd('/')}".lowercase()
        }
    }

    /** "The Best Miso Salmon!" and "the best miso salmon" match; very short titles don't count. */
    private fun titleKey(title: String): String? =
        title.lowercase().replace(Regex("""[^\p{L}\p{N}]+"""), " ").trim()
            .takeIf { it.length >= 4 && it != "untitled recipe" }
}
