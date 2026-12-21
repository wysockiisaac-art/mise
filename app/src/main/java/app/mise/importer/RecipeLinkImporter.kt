package app.mise.importer

import app.mise.data.RecipeSource
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import org.json.JSONTokener
import org.jsoup.HttpStatusException
import org.jsoup.Jsoup
import org.jsoup.nodes.Document
import java.io.File
import java.io.IOException

/**
 * Imports a recipe from a web page or a video link, entirely with on-device parsing:
 * 1. schema.org JSON-LD (most recipe sites);
 * 2. microdata, recipe-plugin markup or "Ingredients"/"Instructions" lists;
 * 3. for videos, a recipe link in the description (followed and read with 1–2),
 *    otherwise the description text itself;
 * 4. the page's text, through the plain-text parser.
 * Everything lands on the review screen, so the cook can fix what parsing got wrong.
 */
class RecipeLinkImporter {

    suspend fun fetch(url: String): Result<ImportedRecipe> {
        val cleanUrl = url.trim()
        if (!cleanUrl.startsWith("http://") && !cleanUrl.startsWith("https://")) {
            return Result.failure(ImportException("That doesn't look like a web link."))
        }
        val document = try {
            load(cleanUrl)
        } catch (e: HttpStatusException) {
            // Bot protection (Cloudflare and the like) turns away apps but lets browsers in;
            // the caller can open the page in a WebView and hand the HTML to [fromPage].
            if (e.statusCode in BLOCKED_STATUSES) return Result.failure(SiteBlockedException(cleanUrl))
            return Result.failure(ImportException("The site refused the request (error ${e.statusCode})."))
        } catch (e: IOException) {
            return Result.failure(ImportException("Couldn't load that page. Check the link and your connection."))
        } catch (e: IllegalArgumentException) {
            return Result.failure(ImportException("That doesn't look like a web link."))
        }
        if (isChallenge(document)) return Result.failure(SiteBlockedException(cleanUrl))
        return fromDocument(document, cleanUrl)
    }

    /**
     * Every picture on a saved recipe's page, fetched again when its cover sheet opens: nothing
     * is kept from the import, so the choices are whatever the page shows now.
     */
    suspend fun pageImages(url: String): Result<List<String>> {
        val document = try {
            load(url.trim())
        } catch (e: HttpStatusException) {
            return Result.failure(
                ImportException(
                    if (e.statusCode in BLOCKED_STATUSES) {
                        BLOCKED_PICTURES
                    } else {
                        "The recipe's page refused the request (error ${e.statusCode})."
                    },
                ),
            )
        } catch (e: IOException) {
            return Result.failure(ImportException("Couldn't reach the recipe's page. Check your connection."))
        } catch (e: IllegalArgumentException) {
            return Result.failure(ImportException("This recipe's link isn't a web page."))
        }
        if (isChallenge(document)) return Result.failure(ImportException(BLOCKED_PICTURES))
        val images = withContext(Dispatchers.Default) { PageImages.collect(document, cover = null) }
        return if (images.isEmpty()) Result.failure(ImportException("The recipe's page has no pictures to pick from.")) else Result.success(images)
    }

    /** Reads a page loaded elsewhere (the in-app browser), with the same parsers as [fetch]. */
    suspend fun fromPage(html: String, url: String): Result<ImportedRecipe> {
        val document = withContext(Dispatchers.Default) { Jsoup.parse(html, url) }
        if (isChallenge(document)) return Result.failure(SiteBlockedException(url))
        return fromDocument(document, url)
    }

    private suspend fun fromDocument(document: Document, cleanUrl: String): Result<ImportedRecipe> {
        val video = isVideo(cleanUrl)
        structured(document)?.let {
            val recipe = it.copy(source = if (video) RecipeSource.VIDEO else RecipeSource.LINK)
            // Video posts get their stills from the cover sheet's frames instead.
            return Result.success(if (video) recipe else recipe.withPageImages(document))
        }

        if (video) {
            val description = videoDescription(document)
            // The creator's hashtags ("#airfryer #steak") become the recipe's tags.
            val tags = CaptionText.tags(
                (listOfNotNull(tiktokItem(document)?.optString("desc")) +
                    document.select("meta[property=og:description], meta[name=description]").map { it.attr("content") }).joinToString(" "),
            )
            // Most recipe videos link to the full written recipe; that's the most reliable source.
            for (link in links(description).filterNot(::isVideo).take(3)) {
                val linked = runCatching { load(link) }.getOrNull() ?: continue
                structured(linked)?.let {
                    return Result.success(
                        it.withPageImages(linked)
                            .copy(source = RecipeSource.VIDEO, sourceUrl = cleanUrl, imageUrl = it.imageUrl ?: videoCover(document)),
                    )
                }
            }
            // Some creators only describe the method in prose; that still comes in, and the cook
            // adds the ingredients on the review screen.
            // Steps alone count only when they read like a method, not chat ("If you love onions…").
            TextRecipeParser.parse(description, RecipeSource.VIDEO)
                ?.takeIf { it.ingredients.size >= 2 || it.steps.any(TextRecipeParser::readsLikeMethod) }
                ?.let {
                    // No ingredient list: take the ones the method names, then the ones said in the video.
                    val ingredients = it.ingredients.ifEmpty {
                        val named = ProseIngredients.find(it.steps.joinToString(" "))
                        (if (named.size >= 2) named else spokenIngredients(document).ifEmpty { named }).map(IngredientParser::parse)
                    }
                    return Result.success(
                        it.copy(
                            // TikTok slideshows carry their own title; videos only have the caption.
                            title = ogTitle(document) ?: tiktokSlideshowTitle(document)
                                ?: it.title.ifBlank { suggestedTitle(document).orEmpty() },
                            ingredients = ingredients,
                            // A method written as one paragraph becomes a step per sentence, for cook mode.
                            steps = CaptionText.splitParagraphSteps(it.steps),
                            tags = it.tags.ifEmpty { tags },
                            sourceUrl = cleanUrl,
                            imageUrl = videoCover(document),
                            postImages = tiktokSlides(document),
                        ),
                    )
                }
            // The recipe is only in the video. Keep what the post gives (its name, cover and link)
            // so the cook can type the recipe in while watching, rather than starting from nothing.
            // TikTok's speech-to-text of the video often names the ingredients and the method.
            val transcript = tiktokTranscript(document)
            val caption = description.lines().map { it.trim() }.firstOrNull { it.isNotEmpty() }
            val title = ogTitle(document) ?: tiktokSlideshowTitle(document)
                ?: caption?.let(TextRecipeParser::cleanTitle)?.ifBlank { null } ?: suggestedTitle(document)
            val cover = videoCover(document)
            // TikTok sometimes withholds a post's details from apps ("content classification unavailable").
            if (isTikTok(cleanUrl) && tiktokItem(document) == null && title.isNullOrBlank()) {
                return Result.failure(
                    ImportException(
                        "TikTok didn't share this post's details. It may be private, age-restricted or removed — " +
                            "try opening it in TikTok and sharing it again.",
                    ),
                )
            }
            if (!title.isNullOrBlank() || cover != null) {
                return Result.success(
                    ImportedRecipe(
                        title = title.orEmpty(),
                        sourceUrl = cleanUrl,
                        imageUrl = cover,
                        servings = null,
                        prepMinutes = null,
                        cookMinutes = null,
                        totalMinutes = null,
                        ingredients = transcript?.let(ProseIngredients::find).orEmpty().map(IngredientParser::parse),
                        steps = transcript?.let(::spokenSteps).orEmpty(),
                        tags = tags,
                        source = RecipeSource.VIDEO,
                        postImages = tiktokSlides(document),
                    ),
                )
            }
            return Result.failure(
                ImportException("Couldn't find a recipe in that video's description. Try the recipe's web page instead."),
            )
        }

        TextRecipeParser.parse(HtmlRecipeParser.pageLines(document), RecipeSource.LINK)
            ?.takeIf { it.ingredients.size >= 2 && it.steps.isNotEmpty() }
            ?.let {
                return Result.success(
                    it.copy(
                        title = ogTitle(document) ?: it.title,
                        sourceUrl = cleanUrl,
                        imageUrl = ogImage(document),
                    ).withPageImages(document),
                )
            }
        return Result.failure(ImportException("Couldn't find a recipe on that page."))
    }

    /** Offers every picture on the page as a cover; a page whose recipe named none gets the first. */
    private fun ImportedRecipe.withPageImages(document: Document): ImportedRecipe {
        val options = PageImages.collect(document, imageUrl)
        return copy(imageUrl = imageUrl ?: options.firstOrNull(), imageOptions = options)
    }

    /** A "checking your browser" interstitial rather than the page itself. */
    private fun isChallenge(document: Document): Boolean {
        val title = document.title().trim()
        return title.equals("Just a moment...", ignoreCase = true) ||
            title.equals("Attention Required! | Cloudflare", ignoreCase = true) ||
            document.selectFirst("#challenge-form, #challenge-error-text, script[src*=challenges.cloudflare.com]") != null
    }

    private fun structured(document: Document): ImportedRecipe? =
        (JsonLdRecipeParser.parse(document) ?: HtmlRecipeParser.parse(document))
            ?.takeIf { it.ingredients.isNotEmpty() || it.steps.isNotEmpty() }

    private suspend fun load(url: String): Document = withContext(Dispatchers.IO) {
        Jsoup.connect(url)
            .userAgent(USER_AGENT)
            .timeout(20_000)
            .followRedirects(true)
            .maxBodySize(8 * 1024 * 1024)
            .get()
    }

    private fun ogTitle(document: Document): String? =
        document.select("meta[property=og:title]").attr("content").trim().ifBlank { null }

    private fun ogImage(document: Document): String? =
        document.select("meta[property=og:image]").attr("abs:content").ifBlank { null }

    /**
     * Video sites put recipes in the description: YouTube and TikTok in embedded JSON, others in
     * meta tags. Captions that arrive as one flattened line get their line breaks back.
     */
    private fun videoDescription(document: Document): String {
        val parts = mutableListOf<String>()
        val match = Regex(""""shortDescription":("(?:[^"\\]|\\.)*")""").find(document.html())
        if (match != null) {
            runCatching { JSONObject("{\"d\":${match.groupValues[1]}}").getString("d") }.getOrNull()?.let { parts += it }
        }
        tiktokItem(document)?.optString("desc")?.takeIf { it.isNotBlank() }?.let { parts += it }
        document.select("meta[property=og:description], meta[name=description]")
            .map { it.attr("content") }
            .filter { it.isNotBlank() }
            .forEach { parts += it }
        return parts.map(CaptionText::reflow).distinct().joinToString("\n")
    }

    private suspend fun spokenIngredients(document: Document): List<String> =
        tiktokTranscript(document)?.let(ProseIngredients::find).orEmpty()

    /** The sentences of a spoken transcript that describe cooking, as steps (none when it's just chat). */
    private fun spokenSteps(transcript: String): List<String> {
        val sentences = CaptionText.splitParagraphSteps(listOf(transcript)).takeIf { it.size > 1 }
            ?: transcript.split(Regex("""(?<=[.!?])\s+""")).map { it.trim() }.filter { it.isNotEmpty() }
        val chat = Regex("""(?i)\b(let me know|comments?|follow|subscribe|link in (?:my )?bio|coaching|cookbook|grocery store|on sale)\b|\$\d""")
        val method = sentences.filter { TextRecipeParser.readsLikeMethod(it) && !chat.containsMatchIn(it) }
        return if (method.size >= 2) method else emptyList()
    }

    /**
     * TikTok's automatic speech-to-text of the video, as plain text, in English (the food names
     * [ProseIngredients] knows are English). Null when the post has none or it can't be loaded.
     */
    private suspend fun tiktokTranscript(document: Document): String? {
        val infos = tiktokItem(document)?.optJSONObject("video")?.optJSONArray("subtitleInfos") ?: return null
        val url = (0 until infos.length()).mapNotNull { infos.optJSONObject(it) }
            .filter { it.optString("Format").equals("webvtt", ignoreCase = true) || it.optString("Format").isEmpty() }
            .firstOrNull { it.optString("LanguageCodeName").lowercase().startsWith("eng") }
            ?.optString("Url")?.takeIf { it.startsWith("http") } ?: return null
        val vtt = withContext(Dispatchers.IO) {
            runCatching {
                Jsoup.connect(url).userAgent(USER_AGENT).referrer("https://www.tiktok.com/").ignoreContentType(true)
                    .timeout(15_000).maxBodySize(1024 * 1024).execute().body()
            }.getOrNull()
        } ?: return null
        return CaptionText.webVttText(vtt).ifBlank { null }
    }

    /** The video's still: og:image where the site has one, otherwise TikTok's cover frame. */
    private fun videoCover(document: Document): String? =
        ogImage(document) ?: tiktokItem(document)?.optJSONObject("video")?.let { video ->
            listOf("cover", "originCover").map { video.optString(it) }.firstOrNull { it.startsWith("http") }
        } ?: tiktokSlides(document).firstOrNull()

    /**
     * A name for a post whose caption has none ("•1 lb frozen tortellini…", hashtags only), from
     * TikTok's search suggestions: the one that best matches the caption and its hashtags.
     */
    private fun suggestedTitle(document: Document): String? {
        val html = document.html()
        val words = Regex(""""suggestedWords":(\[[^\]]*\])""").find(html)
            ?.let { runCatching { JSONArray(it.groupValues[1]) }.getOrNull() } ?: return null
        val caption = tiktokItem(document)?.optString("desc").orEmpty().lowercase()
        val hashtags = Regex("""#([\p{L}\p{N}_]+)""").findAll(caption).map { it.groupValues[1] }.toSet()
        val captionWords = caption.split(Regex("""[^\p{L}]+""")).toSet()
        val filler = setOf("recipe", "recipes", "idea", "ideas", "easy", "how", "to", "make", "making", "homemade", "best", "the", "a",
            "and", "of", "with", "for", "in", "lady", "food", "dinner", "lunch")
        return (0 until words.length()).map { words.optString(it).trim() }.filter { it.isNotEmpty() }.mapNotNull { suggestion ->
            val content = suggestion.lowercase().split(Regex("""\s+""")).filter { it !in filler }
                .map { if (it.length > 3) it.removeSuffix("s") else it }
            // Every word must come from the post, so the name describes this dish.
            if (content.isEmpty() || content.any { w -> hashtags.none { w in it } && captionWords.none { it.startsWith(w) } }) return@mapNotNull null
            val tagsHit = hashtags.count { tag -> content.any { it in tag } }
            Triple(suggestion, tagsHit, content.size)
        }.maxWithOrNull(compareBy({ it.second }, { it.third }))
            ?.first?.split(' ')?.joinToString(" ") { w -> w.replaceFirstChar { it.uppercase() } }
    }

    private fun tiktokSlideshowTitle(document: Document): String? =
        tiktokItem(document)?.optJSONObject("imagePost")?.optString("title")?.trim()?.ifBlank { null }

    /** The pictures of a TikTok photo slideshow, in order (empty for a video). */
    private fun tiktokSlides(document: Document): List<String> {
        val images = tiktokItem(document)?.optJSONObject("imagePost")?.optJSONArray("images") ?: return emptyList()
        return (0 until images.length()).mapNotNull { i ->
            images.optJSONObject(i)?.optJSONObject("imageURL")?.optJSONArray("urlList")?.optString(0)?.takeIf { it.startsWith("http") }
        }
    }

    /**
     * TikTok has no description meta tags; the caption and cover sit in a JSON blob, on the
     * video's item (the object with a `desc` alongside `video` or `author`).
     */
    private fun tiktokItem(document: Document): JSONObject? {
        val script = document.selectFirst("script#__UNIVERSAL_DATA_FOR_REHYDRATION__, script#SIGI_STATE") ?: return null
        val json = runCatching { JSONTokener(script.data()).nextValue() }.getOrNull() ?: return null
        fun find(node: Any?, depth: Int): JSONObject? {
            if (depth > 8) return null
            return when (node) {
                is JSONObject -> {
                    if (node.optString("desc").isNotBlank() && (node.has("video") || node.has("author"))) {
                        node
                    } else {
                        node.keys().asSequence().toList().firstNotNullOfOrNull { find(node.opt(it), depth + 1) }
                    }
                }
                is JSONArray -> (0 until node.length()).firstNotNullOfOrNull { find(node.opt(it), depth + 1) }
                else -> null
            }
        }
        return find(json, 0)
    }

    /** What a TikTok post offers as cover choices. */
    sealed interface TikTokMedia {
        data class Slides(val urls: List<String>) : TikTokMedia
        /** The video was downloaded to the file passed in. */
        data object Video : TikTokMedia
        data object Nothing : TikTokMedia
    }

    /**
     * For picking a cover: a slideshow's pictures, or the video downloaded into [videoDest].
     * TikTok only serves the video file along with the cookies its page sets, so both
     * requests share one session.
     */
    suspend fun tiktokMedia(pageUrl: String, videoDest: File): TikTokMedia = withContext(Dispatchers.IO) {
        runCatching {
            val session = Jsoup.newSession().userAgent(USER_AGENT).timeout(30_000).followRedirects(true)
            val page = session.newRequest(pageUrl).maxBodySize(8 * 1024 * 1024).get()
            tiktokSlides(page).takeIf { it.isNotEmpty() }?.let { return@runCatching TikTokMedia.Slides(it) }
            val video = tiktokItem(page)?.optJSONObject("video") ?: return@runCatching TikTokMedia.Nothing
            val address = listOf("playAddr", "downloadAddr").map { video.optString(it) }.firstOrNull { it.startsWith("http") }
                ?: return@runCatching TikTokMedia.Nothing
            val response = session.newRequest(address)
                .ignoreContentType(true)
                .maxBodySize(MAX_VIDEO_BYTES)
                .referrer("https://www.tiktok.com/")
                .execute()
            videoDest.outputStream().use { out -> response.bodyStream().use { it.copyTo(out) } }
            if (videoDest.length() > 0) TikTokMedia.Video else TikTokMedia.Nothing
        }.getOrDefault(TikTokMedia.Nothing)
    }

    private fun links(text: String): List<String> =
        Regex("""https?://[^\s"'<>]+""").findAll(text).map { it.value.trimEnd('.', ',', ')', '!', '?') }.distinct().toList()

    companion object {
        private const val BLOCKED_PICTURES = "The recipe's site didn't let the app in to get its pictures."

        private const val USER_AGENT =
            "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124.0 Mobile Safari/537.36"

        // 402: Allrecipes and the other Dotdash Meredith sites answer apps with "Payment Required".
        private val BLOCKED_STATUSES = setOf(402, 403, 429, 503)
        private const val MAX_VIDEO_BYTES = 80 * 1024 * 1024

        fun isTikTok(url: String?): Boolean {
            val host = runCatching { java.net.URI(url.orEmpty()).host.orEmpty().lowercase() }.getOrDefault("")
            return host == "tiktok.com" || host.endsWith(".tiktok.com")
        }

        private val VIDEO_HOSTS = listOf("youtube.com", "youtu.be", "tiktok.com", "instagram.com", "facebook.com", "vimeo.com")

        fun isVideo(url: String): Boolean {
            val host = runCatching { java.net.URI(url).host.orEmpty().lowercase() }.getOrDefault("")
            return VIDEO_HOSTS.any { host == it || host.endsWith(".$it") }
        }

        /** Pulls the first web link out of shared text such as "Try this! https://… via @someone". */
        fun extractUrl(text: String?): String? =
            text?.let { Regex("""https?://[^\s"'<>]+""").find(it)?.value?.trimEnd('.', ',', ')', '!', '?') }

        /** Every distinct web link in pasted or shared text, in order, for importing several at once. */
        fun extractUrls(text: String?): List<String> =
            Regex("""https?://[^\s"'<>]+""").findAll(text.orEmpty())
                .map { it.value.trimEnd('.', ',', ')', '!', '?') }
                .distinct()
                .toList()
    }
}

open class ImportException(message: String) : Exception(message)

/** The site only lets browsers in; open [url] in the in-app browser and read it from there. */
class SiteBlockedException(val url: String) :
    ImportException("That site only lets web browsers in. Finish any check it shows, then tap Read recipe.")
