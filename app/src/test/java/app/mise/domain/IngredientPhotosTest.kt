package app.mise.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class IngredientPhotosTest {

    private val photos = IngredientPhotos(File("src/main/assets/${IngredientPhotos.ASSET}").readLines().filter { it.isNotBlank() })

    @Test
    fun orangeChickenIngredients() {
        assertNull(photos.match("Frozen spicy chicken nuggets"))
        assertEquals("Warm Water", photos.match("warm water"))
        assertEquals("Water", photos.match("lukewarm water"))
        assertEquals("Soy Sauce", photos.match("soy sauce"))
        assertEquals("Honey", photos.match("honey"))
        assertEquals("Brown Sugar", photos.match("brown sugar"))
        assertEquals("Rice Vinegar", photos.match("rice wine vinegar"))
        assertEquals("Orange", photos.match("orange, zest and juice"))
        assertEquals("Garlic", photos.match("garlic, minced"))
        assertEquals("Ginger", photos.match("ginger, minced"))
        assertEquals("Sesame Seed Oil", photos.match("sesame oil"))
        assertEquals("Cornstarch", photos.match("corn starch"))
        assertEquals("Red Pepper Flakes", photos.match("chili flakes (optional)"))
    }

    @Test
    fun bananaBrownieIngredients() {
        assertEquals("Banana", photos.match("ripe bananas (about 1 cup mashed)"))
        assertTrue(photos.match("large eggs").orEmpty().lowercase().startsWith("egg"))
        assertEquals("Cocoa Powder", photos.match("unsweetened cocoa powder"))
        assertEquals("Baking Powder", photos.match("baking powder"))
        assertEquals("Dark Chocolate Chips", photos.match("dark chocolate chips, divided"))
        assertEquals("Salt", photos.match("salt (optional)"))
    }

    @Test
    fun namesFromImportedTikTokRecipes() {
        assertEquals("Gruyère", photos.match("Gruyère"))
        assertEquals("Gruyère", photos.match("gruyere"))
        assertEquals("Gruyère", photos.match("Gruyère cheese shredded"))
        assertEquals("Cream Cheese", photos.match("cream cheese"))
        assertEquals("Cheddar Cheese", photos.match("sharp cheddar"))
        assertEquals("Lemon", photos.match("Juice of half a lemon"))
        assertEquals("Vanilla Extract", photos.match("Vanilla essence (Go crazy)"))
        assertEquals("Lamb Loin Chops", photos.match("Lamb Chops"))
        assertEquals("Pork belly slices", photos.match("pork belly (sliced lengthwise)"))
        assertEquals("Sweetcorn", photos.match("Corn"))
        assertEquals("Tomato Ketchup", photos.match("ketchup"))
        assertEquals("Mayonnaise", photos.match("mayo"))
        assertEquals("Chicken Stock", photos.match("chicken broth (32-ounce)"))
        assertEquals("Tomato Puree", photos.match("tomato paste"))
        assertEquals("Plum Tomatoes", photos.match("roma tomatoes, halved"))
        assertEquals("Lettuce", photos.match("boston lettuce"))
        assertEquals("Parsley", photos.match("flat leaf parsley"))
        assertEquals("Pumpkin Puree", photos.match("can of pumpkin puree"))
        assertEquals("Parsley", photos.match("Handful of parsley, coriander and basil"))
        assertEquals("Lemon", photos.match("Juice of 1 lemon, plus wedges to serve"))
        assertEquals("Egg Noodles", photos.match("Extra Wide Egg Noodles"))
        assertEquals("Salmon", photos.match("salmon fillets"))
        assertEquals("Macaroni", photos.match("elbow macaroni noodles"))
        assertEquals("Egg", photos.match("Sunny side up egg"))
    }

    @Test
    fun namesSeenOnTheEmulator() {
        assertTrue(photos.match("eggs - beaten").orEmpty().lowercase().startsWith("egg"))
        assertEquals("Salt", photos.match("Pizca de Sal"))
        assertEquals("Garlic", photos.match("ajo"))
        assertEquals("Mayonnaise", photos.match("Mayonesa"))
        assertEquals("Butter", photos.match("Manteca"))
        assertEquals("Onion", photos.match("Buenas cebolla"))
        assertEquals("Extra Virgin Olive Oil", photos.match("EVOO"))
        assertEquals("Dill Pickles", photos.match("pickles"))
        assertEquals("Oil", photos.match("oil from the jar"))
        assertEquals("Salt", photos.match("salt to taste"))
        assertNull(photos.match("hot dogs (I used Ball Park Brand beef)")?.takeIf { it.lowercase() == "dog" })
    }

    @Test
    fun foodWordsAreNeverDroppedToReachAPhoto() {
        assertNull(photos.match("garlic salt"))
        assertNull(photos.match("pumpkin pie spice"))
        assertNull(photos.match("cheese crackers"))
    }

    @Test
    fun alternativesAndPairsUseTheFirstFood() {
        assertEquals("Butter", photos.match("butter or margarine"))
        assertTrue(photos.match("salt and pepper") != null)
    }

    @Test
    fun noLooseGuesses() {
        assertNull(photos.match(""))
        assertNull(photos.match("spicy chicken nuggets"))
        assertNull(photos.match("everything bagel seasoning blend"))
    }

    @Test
    fun photoUrlEncodesSpaces() {
        assertEquals(
            "https://www.themealdb.com/images/ingredients/Red%20Pepper%20Flakes-small.png",
            IngredientPhotos.photoUrl("Red Pepper Flakes"),
        )
    }
}
