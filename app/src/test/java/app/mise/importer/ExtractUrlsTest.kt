package app.mise.importer

import org.junit.Assert.assertEquals
import org.junit.Test

class ExtractUrlsTest {
    @Test
    fun `finds every link in pasted text, in order, without duplicates`() {
        val text = """
            https://example.com/pasta
            Try this one! https://www.tiktok.com/@cook/video/123.
            https://example.com/pasta
            (https://youtu.be/abc)
        """.trimIndent()
        assertEquals(
            listOf("https://example.com/pasta", "https://www.tiktok.com/@cook/video/123", "https://youtu.be/abc"),
            RecipeLinkImporter.extractUrls(text),
        )
    }

    @Test
    fun `links separated by spaces or commas`() {
        assertEquals(
            listOf("https://a.com/1", "https://b.com/2"),
            RecipeLinkImporter.extractUrls("https://a.com/1, https://b.com/2"),
        )
    }

    @Test
    fun `no links`() {
        assertEquals(emptyList<String>(), RecipeLinkImporter.extractUrls("just some text"))
        assertEquals(emptyList<String>(), RecipeLinkImporter.extractUrls(null))
    }
}
