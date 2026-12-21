package app.mise.importer

import android.net.Uri
import app.mise.data.RecipeSource

/**
 * Every way a recipe comes in: links and videos, photos of pages or handwritten cards,
 * screenshots, PDFs and recipe files. All parsing happens on the phone.
 */
class RecipeImporter(
    private val links: RecipeLinkImporter,
    private val scan: ScanTools,
) {
    /** Usually one recipe; a slideshow of several meals gives one per slide. */
    suspend fun fromLink(url: String): Result<List<ImportedRecipe>> =
        links.fetch(url).map { ingredientsFromPictures(it).map(StepTimes::fill) }

    /** A saved recipe's page read again, for "Rescan all recipes". Null when the page can't be read. */
    suspend fun reread(url: String): ImportedRecipe? = links.fetch(url).getOrNull()?.let(StepTimes::fill)

    /** A page the cook opened in the in-app browser, for sites that turn away apps. */
    suspend fun fromPage(html: String, url: String): Result<List<ImportedRecipe>> =
        links.fromPage(html, url).map { ingredientsFromPictures(it).map(StepTimes::fill) }

    /**
     * A slideshow whose caption has no ingredient list often has an "ingredients" picture with
     * each item labelled. Those labels are read on the phone and added as ingredients (without
     * amounts, which the review screen points out). When every slide is a different meal under a
     * shared heading, each slide becomes its own recipe.
     */
    private suspend fun ingredientsFromPictures(recipe: ImportedRecipe): List<ImportedRecipe> {
        if (recipe.ingredients.isNotEmpty() || recipe.postImages.isEmpty()) return listOf(recipe)
        val slides = recipe.postImages.take(MAX_SLIDES).map { url ->
            runCatching { scan.slideTextFromUrl(url) }.getOrDefault(SlideRecipes.Slide(url, emptyList()))
        }
        SlideRecipes.split(slides, recipe).takeIf { it.isNotEmpty() }?.let { return it }
        val names = SlideIngredients.pick(slides.take(MAX_POST_IMAGES).flatMap { it.blocks })
        return listOf(if (names.isEmpty()) recipe else recipe.copy(ingredients = names.map(IngredientParser::parse)))
    }

    private companion object {
        const val MAX_POST_IMAGES = 6
        /** TikTok slideshows hold up to 35 pictures; a meal plan rarely runs past a dozen. */
        const val MAX_SLIDES = 12
    }

    /**
     * Stills from a TikTok video to choose a cover from (the creator's own cover is often a face,
     * not the food). Downloads the video to the cache, grabs frames, then deletes the video.
     */
    /** Every picture on a saved recipe's web page, fetched again from its link. */
    suspend fun pageImages(pageUrl: String): Result<List<String>> = links.pageImages(pageUrl)

    suspend fun videoFrames(pageUrl: String): Result<List<String>> {
        val dir = scan.freshFrameDir()
        val video = java.io.File(dir, "video.mp4")
        when (val media = links.tiktokMedia(pageUrl, video)) {
            // A photo slideshow: its pictures are the choices.
            is RecipeLinkImporter.TikTokMedia.Slides -> return Result.success(media.urls)
            RecipeLinkImporter.TikTokMedia.Nothing ->
                return Result.failure(ImportException("Couldn't download the video to pick a frame."))
            RecipeLinkImporter.TikTokMedia.Video -> Unit
        }
        val frames = scan.videoFrames(video)
        video.delete()
        return if (frames.isEmpty()) {
            Result.failure(ImportException("Couldn't read frames from that video."))
        } else {
            Result.success(frames)
        }
    }

    /**
     * Photos of cookbook pages, printouts or screenshots (several pages in order), read with
     * on-device text recognition. The photos are kept with the recipe.
     */
    suspend fun fromImages(uris: List<Uri>): Result<ImportedRecipe> {
        val paths = mutableListOf<String>()
        return try {
            uris.forEach { paths += scan.savePhoto(it) }
            val text = buildString { for (path in paths) appendLine(scan.recognizeText(path)) }
            val recipe = TextRecipeParser.parse(text, RecipeSource.SCAN, paths)?.let(StepTimes::fill)
                ?: throw ImportException("Couldn't find a recipe in that photo. Try a flat page in good light.")
            Result.success(recipe)
        } catch (e: Exception) {
            paths.forEach(scan::deletePhoto)
            Result.failure(ImportException(friendly(e)))
        }
    }

    /**
     * A handwritten card. On-device recognition reads neat printing but rarely cursive, so this
     * always succeeds: whatever could be read is filled in, and the card photo is shown above
     * the form so the cook can type the rest while looking at it.
     */
    suspend fun fromHandwrittenCard(uris: List<Uri>): Result<ImportedRecipe> {
        val paths = mutableListOf<String>()
        return try {
            uris.forEach { paths += scan.savePhoto(it) }
            val text = buildString {
                for (path in paths) appendLine(runCatching { scan.recognizeText(path) }.getOrDefault(""))
            }
            val parsed = TextRecipeParser.parse(text, RecipeSource.HANDWRITTEN, paths)?.let(StepTimes::fill)
            Result.success(
                parsed ?: ImportedRecipe(
                    title = "",
                    sourceUrl = null,
                    imageUrl = paths.firstOrNull(),
                    servings = null,
                    prepMinutes = null,
                    cookMinutes = null,
                    totalMinutes = null,
                    ingredients = emptyList(),
                    steps = emptyList(),
                    tags = emptyList(),
                    source = RecipeSource.HANDWRITTEN,
                    originalPhotos = paths,
                ),
            )
        } catch (e: Exception) {
            paths.forEach(scan::deletePhoto)
            Result.failure(ImportException(friendly(e)))
        }
    }

    /** Reads a PDF's text directly; scanned PDFs (pages that are only pictures) go through OCR. */
    suspend fun fromPdf(uri: Uri): Result<ImportedRecipe> = try {
        var text = scan.pdfText(uri)
        if (text.isBlank()) {
            val pages = scan.renderPdfPages(uri)
            val ocr = StringBuilder()
            for (page in pages) {
                try {
                    ocr.appendLine(scan.recognizeText(page))
                } finally {
                    page.recycle()
                }
            }
            text = ocr.toString()
        }
        val recipe = TextRecipeParser.parse(text, RecipeSource.PDF)?.let(StepTimes::fill)
            ?: throw ImportException("Couldn't find a recipe in that PDF.")
        Result.success(recipe)
    } catch (e: Exception) {
        Result.failure(ImportException(friendly(e)))
    }

    /** A recipe file (schema.org JSON-LD), such as one exported from Simmer. */
    suspend fun fromFile(uri: Uri): Result<List<ImportedRecipe>> = try {
        val text = scan.readBytes(uri).toString(Charsets.UTF_8)
        val recipes = JsonLdRecipeParser.allRecipes(text)
            .map { JsonLdRecipeParser.parseRecipeObject(it, pageUrl = null).copy(source = RecipeSource.FILE) }
        if (recipes.isEmpty()) throw ImportException("No recipes found in that file.")
        Result.success(recipes)
    } catch (e: Exception) {
        Result.failure(ImportException(friendly(e)))
    }

    private fun friendly(e: Exception): String = when (e) {
        is ImportException -> e.message.orEmpty()
            .also { android.util.Log.i("Simmer", "Import: ${e.message}") }
        is SecurityException -> "Simmer wasn't allowed to open that file. Try picking it again."
            .also { android.util.Log.w("Simmer", "Import failed", e) }
        is IllegalStateException -> (e.message ?: "Something went wrong reading that.")
            .also { android.util.Log.w("Simmer", "Import failed", e) }
        else -> "Something went wrong reading that. Try again."
            .also { android.util.Log.w("Simmer", "Import failed", e) }
    }
}
