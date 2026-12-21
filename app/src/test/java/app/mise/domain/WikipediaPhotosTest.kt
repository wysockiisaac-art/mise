package app.mise.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class WikipediaPhotosTest {

    @Test
    fun titlesTryTheFullNameThenDropDescribingWords() {
        assertEquals(
            listOf("Frozen spicy chicken nugget", "Spicy chicken nugget", "Chicken nugget"),
            WikipediaPhotos.titles("Frozen spicy chicken nuggets"),
        )
        assertEquals(listOf("White miso", "Miso"), WikipediaPhotos.titles("white miso"))
        assertEquals(listOf("Onion powder"), WikipediaPhotos.titles("onion powder"))
    }

    @Test
    fun titlesNeverDropAFoodWord() {
        assertEquals(listOf("Garlic salt"), WikipediaPhotos.titles("Garlic Salt"))
        assertEquals(listOf("Pumpkin pie spice"), WikipediaPhotos.titles("pumpkin pie spice"))
    }

    @Test
    fun cacheKeyIgnoresAmountsAndPreparation() {
        assertEquals("frozen tortellini", WikipediaPhotos.cacheKey("frozen tortellini, cooked"))
        assertEquals(WikipediaPhotos.cacheKey("onion powder"), WikipediaPhotos.cacheKey("Onion Powder (optional)"))
        assertNull(WikipediaPhotos.cacheKey(""))
    }

    @Test
    fun summaryUrlEncodesTheTitle() {
        assertEquals(
            "https://en.wikipedia.org/api/rest_v1/page/summary/Onion_powder",
            WikipediaPhotos.summaryUrl("Onion powder"),
        )
    }

    private fun search(vararg pages: Pair<String, String?>): String =
        """{"query":{"pages":[""" + pages.mapIndexed { i, (title, photo) ->
            """{"ns":0,"title":"$title","index":${i + 1}""" + (photo?.let { ""","thumbnail":{"source":"$it"}""" } ?: "") + "}"
        }.joinToString(",") + "]}}"

    @Test
    fun searchTakesTheFirstResultAboutTheSameFood() {
        assertEquals("beef consomme", WikipediaPhotos.searchQuery("Beef consommé"))
        assertEquals(
            "https://upload.wikimedia.org/c.jpg",
            WikipediaPhotos.photoFromSearch(search("Consommé" to "https://upload.wikimedia.org/c.jpg"), "beef consommé"),
        )
        assertEquals(
            "https://upload.wikimedia.org/o.jpg",
            WikipediaPhotos.photoFromSearch(search("Instant soup" to "https://upload.wikimedia.org/i.jpg", "Onion soup" to "https://upload.wikimedia.org/o.jpg"), "onion soup mix"),
        )
        assertEquals(
            "https://upload.wikimedia.org/p.jpg",
            WikipediaPhotos.photoFromSearch(search("Pepperoni" to "https://upload.wikimedia.org/p.jpg"), "turkey pepperoni"),
        )
    }

    @Test
    fun searchSkipsUnrelatedPhotolessAndDisambiguationResults() {
        assertNull(WikipediaPhotos.photoFromSearch(search("Kinder Surprise" to "https://upload.wikimedia.org/k.jpg"), "onion soup mix"))
        assertNull(WikipediaPhotos.photoFromSearch(search("Snake bean" to null), "snake beans"))
        assertNull(WikipediaPhotos.photoFromSearch(search("Miso (disambiguation)" to "https://upload.wikimedia.org/d.jpg"), "miso"))
        assertNull(WikipediaPhotos.photoFromSearch("""{"batchcomplete":true}""", "miso"))
        // Describing words alone don't make two foods the same.
        assertNull(WikipediaPhotos.photoFromSearch(search("White House" to "https://upload.wikimedia.org/w.jpg"), "white miso"))
        // A title with words the ingredient doesn't have is a different dish (seen on the emulator).
        assertNull(WikipediaPhotos.photoFromSearch(search("Scrambled eggs" to "https://upload.wikimedia.org/s.jpg"), "eggs"))
    }

    @Test
    fun noSearchForNamesWithoutAKnownFood() {
        // Seen on the emulator: "ajo" found "Ajo, Arizona" and "sal" an actor. Spanish names are now
        // translated first, and a name with no food word the app knows isn't searched at all.
        assertEquals("garlic", WikipediaPhotos.searchQuery("ajo"))
        assertNull(WikipediaPhotos.searchQuery("Marie biscuitz"))
        assertNull(WikipediaPhotos.searchQuery("Doritos"))
    }

    @Test
    fun titlesOnlyDropTowardsAFood() {
        assertEquals(listOf("Hot dog"), WikipediaPhotos.titles("hot dogs (I used Ball Park Brand beef)"))
        assertEquals(listOf("Buenas onion", "Onion"), WikipediaPhotos.titles("Buenas cebolla"))
        assertEquals(listOf("Mini tart", "Tart"), WikipediaPhotos.titles("Mini Tarts"))
        assertEquals(listOf("Nut"), WikipediaPhotos.titles("Chopped Nuts for garnish"))
    }

    @Test
    fun photoComesFromStandardArticlesOnly() {
        val article = """{"type":"standard","title":"Miso","thumbnail":{"source":"https://upload.wikimedia.org/x/330px-Miso.jpg","width":330,"height":220}}"""
        assertEquals("https://upload.wikimedia.org/x/330px-Miso.jpg", WikipediaPhotos.photoFromSummary(article))
        assertNull(WikipediaPhotos.photoFromSummary("""{"type":"disambiguation","thumbnail":{"source":"https://a/b.jpg"}}"""))
        assertNull(WikipediaPhotos.photoFromSummary("""{"type":"standard","title":"Mix"}"""))
        assertNull(WikipediaPhotos.photoFromSummary("not json"))
    }
}
