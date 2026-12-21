package app.mise.ui

import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.mise.domain.IngredientPhotos
import app.mise.domain.Shopping
import app.mise.domain.WikipediaPhotos
import app.mise.ui.theme.Chip
import app.mise.ui.theme.HerbInk
import app.mise.ui.theme.HerbLight
import app.mise.ui.theme.Ice
import app.mise.ui.theme.IceInk
import app.mise.ui.theme.InkMuted
import app.mise.ui.theme.Manrope
import app.mise.ui.theme.TomatoDark
import app.mise.ui.theme.TomatoLight
import app.mise.ui.theme.isDarkTheme
import coil.compose.AsyncImage
import coil.request.ImageRequest
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.ConcurrentHashMap

/** Wikimedia asks apps to say what they are; nothing about the person using it. */
private const val USER_AGENT = "Simmer recipe app (Android; ingredient photos)"

/** TheMealDB's ingredient names, read once from the bundled asset. */
private object IngredientPhotoIndex {
    @Volatile private var cached: IngredientPhotos? = null

    fun get(context: Context): IngredientPhotos = cached ?: synchronized(this) {
        cached ?: IngredientPhotos(
            context.assets.open(IngredientPhotos.ASSET).bufferedReader().useLines { lines -> lines.filter { it.isNotBlank() }.toList() },
        ).also { cached = it }
    }
}

/**
 * Wikipedia photos for ingredients TheMealDB has no picture of: the article with the food's name, or
 * failing that the best search result about the same food. Each ingredient is looked up once and
 * the answer kept (on the phone, and in memory while the app runs); "no photo" is asked again after
 * a month in case an article has gained one. A failed request (offline) is not remembered.
 */
private object WikipediaPhotoCache {
    private const val PREFS = "ingredient_photos"
    private const val NONE = "none:"
    private const val RETRY_DAYS = 30
    private val memory = ConcurrentHashMap<String, String>()

    private sealed interface Answer
    private data class Found(val url: String) : Answer
    private data object Missing : Answer
    private data object Unreachable : Answer

    suspend fun find(context: Context, ingredient: String): String? = withContext(Dispatchers.IO) {
        val key = WikipediaPhotos.cacheKey(ingredient) ?: return@withContext null
        memory[key]?.let { return@withContext it.ifEmpty { null } }
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val today = System.currentTimeMillis() / 86_400_000L
        prefs.getString(key, null)?.let { saved ->
            if (!saved.startsWith(NONE)) return@withContext saved.also { memory[key] = it }
            val since = saved.removePrefix(NONE).toLongOrNull() ?: 0L
            if (today - since < RETRY_DAYS) return@withContext null.also { memory[key] = "" }
        }
        // One lookup at a time, so a long shopping list doesn't fire dozens of requests at once.
        lookups.withLock {
            memory[key]?.let { return@withContext it.ifEmpty { null } }
            if (System.currentTimeMillis() < pausedUntil) return@withContext null
            // The article with the food's own name first; then a search ("beef consommé" → "Consommé").
            val requests = WikipediaPhotos.titles(ingredient).map { title ->
                { fetch(WikipediaPhotos.summaryUrl(title)) { WikipediaPhotos.photoFromSummary(it) } }
            } + listOfNotNull(WikipediaPhotos.searchQuery(ingredient)).map { query ->
                { fetch(WikipediaPhotos.searchUrl(query)) { WikipediaPhotos.photoFromSearch(it, ingredient) } }
            }
            for (request in requests) {
                when (val answer = request()) {
                    is Found -> {
                        memory[key] = answer.url
                        prefs.edit().putString(key, answer.url).apply()
                        return@withContext answer.url
                    }
                    Missing -> continue
                    Unreachable -> return@withContext null
                }
            }
            memory[key] = ""
            prefs.edit().putString(key, NONE + today).apply()
            null
        }
    }

    private val lookups = Mutex()

    /** Set when Wikipedia asks us to slow down; lookups wait until then (they're retried on the next visit). */
    @Volatile private var pausedUntil = 0L

    private fun fetch(url: String, read: (String) -> String?): Answer = try {
        val connection = (URL(url).openConnection() as HttpURLConnection).apply {
            connectTimeout = 8_000
            readTimeout = 8_000
            // Wikimedia asks apps to say what they are; nothing about the person using it.
            setRequestProperty("User-Agent", USER_AGENT)
            setRequestProperty("Accept", "application/json")
        }
        try {
            when (connection.responseCode) {
                200 -> read(connection.inputStream.bufferedReader().use { it.readText() })?.let { Found(it) } ?: Missing
                404 -> Missing
                429 -> {
                    pausedUntil = System.currentTimeMillis() + 60_000
                    Unreachable
                }
                else -> Unreachable
            }
        } finally {
            connection.disconnect()
        }
    } catch (e: Exception) {
        Unreachable
    }
}

/**
 * A small photo of an ingredient. TheMealDB's cut-out photos come first, on a light tile; for foods it
 * doesn't have, the lead photo of the food's Wikipedia article, cropped to fill. Photos load over the
 * internet the first time and are cached after that. Until a photo arrives, or when there is none, the
 * tile shows the ingredient's first letter in its shopping aisle's colour.
 */
@Composable
fun IngredientPhoto(
    name: String,
    modifier: Modifier = Modifier,
    size: Dp = 44.dp,
    shape: Shape = RoundedCornerShape(size * 0.28f),
    /** Light tile even in the dark theme (cook mode), so the cut-out photos keep their colours. */
    alwaysLight: Boolean = false,
) {
    val context = LocalContext.current
    val match = remember(name) { IngredientPhotoIndex.get(context).match(name) }
    var mealDbFailed by remember(match) { mutableStateOf(false) }
    val useWikipedia = match == null || mealDbFailed
    val wikipedia by produceState<String?>(null, name, useWikipedia) {
        value = if (useWikipedia) WikipediaPhotoCache.find(context, name) else null
    }
    val photo = if (!useWikipedia) IngredientPhotos.photoUrl(match!!) else wikipedia
    var loaded by remember(photo) { mutableStateOf(false) }
    var failed by remember(photo) { mutableStateOf(false) }
    val dark = isDarkTheme && !alwaysLight
    val (field, ink) = when (Shopping.aisle(Shopping.key(name))) {
        "Produce" -> HerbLight to HerbInk
        "Dairy & eggs" -> Ice to IceInk
        "Meat & fish" -> TomatoLight to TomatoDark
        else -> Chip to InkMuted
    }
    // The letter tile shows until the photo has arrived (and stays if it never does), so a tile is
    // never blank while a photo downloads.
    Box(
        modifier.size(size).clip(shape).background(if (loaded) (if (dark) Color(0xFFE9E7E2) else Color.White) else field),
        contentAlignment = Alignment.Center,
    ) {
        if (!loaded) {
            Text(
                // From the food, not its description: "whole chicken" → C.
                Shopping.key(name).ifBlank { Shopping.displayName(name) }.firstOrNull { it.isLetterOrDigit() }?.uppercase().orEmpty(),
                color = ink,
                fontFamily = Manrope,
                fontWeight = FontWeight.ExtraBold,
                fontSize = (size.value * 0.4f).sp,
                lineHeight = (size.value * 0.4f).sp,
            )
        }
        if (photo != null && !failed) {
            // TheMealDB's cut-outs sit inside the tile; Wikipedia's full photos fill it.
            AsyncImage(
                // Wikimedia refuses the image loader's default User-Agent ("okhttp/…") with 403.
                model = remember(photo) { ImageRequest.Builder(context).data(photo).setHeader("User-Agent", USER_AGENT).build() },
                contentDescription = null,
                contentScale = if (useWikipedia) ContentScale.Crop else ContentScale.Fit,
                onSuccess = { loaded = true },
                onError = {
                    failed = true
                    if (!useWikipedia) mealDbFailed = true
                },
                modifier = if (useWikipedia) Modifier.fillMaxSize() else Modifier.fillMaxSize().padding(size * 0.06f),
            )
        }
    }
}
