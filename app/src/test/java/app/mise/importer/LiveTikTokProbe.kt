package app.mise.importer

import kotlinx.coroutines.runBlocking
import org.jsoup.Jsoup
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.io.File

/** Temporary: runs the real importer against live TikTok links. Only runs with -Dmise.live=true. */
class LiveTikTokProbe {

    @Test fun probe() = runBlocking {
        val listFile = System.getProperty("mise.live.urls") ?: System.getenv("MISE_LIVE_URLS")
        assumeTrue(listFile != null)
        val out = File(System.getProperty("mise.live.out") ?: System.getenv("MISE_LIVE_OUT")!!)
        val sb = StringBuilder()
        val importer = RecipeLinkImporter()
        for (url in File(listFile!!).readLines().map { it.trim() }.filter { it.isNotEmpty() }) {
            sb.append("=== ").append(url).append('\n')
            // Raw caption, for judging the parse.
            val caption = runCatching {
                val doc = Jsoup.connect(url).userAgent("Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124.0 Mobile Safari/537.36").timeout(20_000).followRedirects(true)
                    .maxBodySize(8 * 1024 * 1024).get()
                val m = Regex("\"desc\":\"((?:[^\"\\\\]|\\\\.)*)\"").find(doc.html())
                "final=" + doc.location() + "\nCAPTION: " + (m?.groupValues?.get(1)?.let { org.json.JSONTokener("\"" + it + "\"").nextValue().toString() } ?: "<none>")
            }.getOrElse { "CAPTION ERROR: $it" }
            sb.append(caption).append('\n')
            val r = importer.fetch(url)
            r.onSuccess { rec ->
                sb.append("OK title=").append(rec.title).append('\n')
                sb.append("servings=${rec.servings} prep=${rec.prepMinutes} cook=${rec.cookMinutes} total=${rec.totalMinutes} tags=${rec.tags}\n")
                sb.append("image=${rec.imageUrl != null} slides=${rec.postImages.size}\n")
                sb.append("INGREDIENTS (${rec.ingredients.size}):\n")
                rec.ingredients.forEach { sb.append("  - ").append(it.raw).append("   [q=${it.quantity} u=${it.unit} n=${it.name}]\n") }
                sb.append("STEPS (${rec.steps.size}):\n")
                rec.steps.forEachIndexed { i, s -> sb.append("  ${i + 1}. ").append(s).append('\n') }
            }.onFailure { sb.append("FAIL ").append(it::class.simpleName).append(": ").append(it.message).append('\n') }
            sb.append('\n')
            out.writeText(sb.toString())
        }
    }
}
