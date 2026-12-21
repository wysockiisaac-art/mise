package app.mise.data

import android.net.Uri
import app.mise.domain.NutritionCalculator
import app.mise.domain.Sections
import app.mise.importer.IngredientParser
import app.mise.importer.ScanTools
import kotlinx.coroutines.flow.Flow

class RecipeRepository(
    private val dao: RecipeDao,
    private val scan: ScanTools,
) {
    fun observeRecipes(query: String): Flow<List<RecipeEntity>> =
        if (query.isBlank()) dao.observeAll() else dao.search(query.trim())

    fun observeRecipe(id: Long): Flow<RecipeWithDetails?> = dao.observeRecipe(id)

    fun observeAllWithDetails(): Flow<List<RecipeWithDetails>> = dao.observeAllWithDetails()

    suspend fun getRecipe(id: Long): RecipeWithDetails? = dao.getRecipe(id)

    /** Saves a reviewed or edited recipe; returns its id. Notes, rating and photos of an existing recipe are kept. */
    suspend fun saveDraft(draft: RecipeDraft): Long {
        val ingredients = Sections.assign(draft.ingredients) { line, section -> line to section }
            .mapIndexed { index, (line, section) ->
                val p = IngredientParser.parse(line)
                IngredientEntity(
                    position = index,
                    quantity = p.quantity,
                    quantityMax = p.quantityMax,
                    unit = p.unit,
                    name = p.name,
                    raw = p.raw,
                    section = section,
                )
            }
        val steps = Sections.assign(draft.steps) { text, section -> text to section }
            .mapIndexed { index, (text, section) -> StepEntity(position = index, text = text, section = section) }
        val title = draft.title.trim().ifEmpty { "Untitled recipe" }
        val tags = draft.tags.split(',').map { it.trim() }.filter { it.isNotEmpty() }.distinctBy { it.lowercase() }
            .joinToString(",")
        val sourceUrl = draft.sourceUrl?.trim()?.ifEmpty { null }

        val existingId = draft.existingId
        if (existingId != null) {
            val details = dao.getRecipe(existingId) ?: error("Recipe $existingId no longer exists")
            val current = details.recipe
            // A new cover (a picked photo, one of the recipe's photos, or none) replaces the old one,
            // whose file is removed unless it's also one of the recipe's photos.
            val imageUrl = if (draft.imageUrl == current.imageUrl) current.imageUrl else keepImage(draft.imageUrl)
            dao.replaceFull(
                current.copy(
                    title = title,
                    imageUrl = imageUrl,
                    sourceUrl = sourceUrl,
                    servings = draft.servings.toPositiveIntOrNull(),
                    prepMinutes = draft.prepMinutes.toPositiveIntOrNull(),
                    cookMinutes = draft.cookMinutes.toPositiveIntOrNull(),
                    totalMinutes = draft.totalMinutes.toPositiveIntOrNull(),
                    yieldText = draft.yieldText.trim().ifEmpty { null },
                    sourceNotes = draft.sourceNotes.trim().ifEmpty { null },
                    tags = tags,
                    occasion = draft.occasion?.name,
                    category = draft.category?.name,
                    slushiSetting = draft.slushiSettingToSave(),
                    calories = draft.nutrition?.calories,
                    proteinGrams = draft.nutrition?.proteinGrams,
                    carbsGrams = draft.nutrition?.carbsGrams,
                    fatGrams = draft.nutrition?.fatGrams,
                    saturatedFatGrams = draft.nutrition?.saturatedFatGrams,
                    fiberGrams = draft.nutrition?.fiberGrams,
                    sugarGrams = draft.nutrition?.sugarGrams,
                    sodiumMg = draft.nutrition?.sodiumMg,
                    cholesterolMg = draft.nutrition?.cholesterolMg,
                    updatedAt = System.currentTimeMillis(),
                ),
                ingredients,
                steps,
            )
            val oldCover = current.imageUrl
            if (oldCover != null && oldCover != imageUrl && details.photos.none { it.path == oldCover }) {
                scan.deletePhoto(oldCover)
            }
            return existingId
        }

        val nutrition = draft.nutrition
        val id = dao.insertFull(
            RecipeEntity(
                title = title,
                source = draft.source.name,
                sourceUrl = sourceUrl,
                imageUrl = keepImage(draft.imageUrl),
                servings = draft.servings.toPositiveIntOrNull(),
                prepMinutes = draft.prepMinutes.toPositiveIntOrNull(),
                cookMinutes = draft.cookMinutes.toPositiveIntOrNull(),
                totalMinutes = draft.totalMinutes.toPositiveIntOrNull(),
                yieldText = draft.yieldText.trim().ifEmpty { null },
                sourceNotes = draft.sourceNotes.trim().ifEmpty { null },
                tags = tags,
                notes = draft.notes.trim(),
                occasion = draft.occasion?.name,
                category = draft.category?.name,
                slushiSetting = draft.slushiSettingToSave(),
                calories = nutrition?.calories,
                proteinGrams = nutrition?.proteinGrams,
                carbsGrams = nutrition?.carbsGrams,
                fatGrams = nutrition?.fatGrams,
                saturatedFatGrams = nutrition?.saturatedFatGrams,
                fiberGrams = nutrition?.fiberGrams,
                sugarGrams = nutrition?.sugarGrams,
                sodiumMg = nutrition?.sodiumMg,
                cholesterolMg = nutrition?.cholesterolMg,
            ),
            ingredients,
            steps,
        )
        if (draft.originalPhotos.isNotEmpty()) {
            dao.insertPhotos(draft.originalPhotos.map { RecipePhotoEntity(recipeId = id, path = it, isOriginal = true) })
        }
        return id
    }

    /**
     * Social video sites sign their image links so they stop working after a few days; those
     * covers are downloaded onto the phone. Other links are kept as they are. If the download
     * fails, the link is kept so the photo shows for as long as it lasts.
     */
    /** The program only means something on a Ninja Slushi recipe. */
    private fun RecipeDraft.slushiSettingToSave(): String? =
        slushiSetting?.takeIf { category == app.mise.domain.RecipeCategory.NINJA_SLUSHI }?.name

    private suspend fun keepImage(url: String?): String? {
        if (url == null) return null
        // A cover chosen during review (a picked photo or a video frame) is copied into the photo folder.
        if (!url.startsWith("http")) return runCatching { scan.keepPhoto(url) }.getOrNull()
        val host = runCatching { java.net.URI(url).host.orEmpty().lowercase() }.getOrDefault("")
        if (EXPIRING_IMAGE_HOSTS.none { host.contains(it) }) return url
        return scan.saveRemotePhoto(url) ?: url
    }

    suspend fun delete(id: Long) {
        val recipe = dao.getRecipe(id)
        recipe?.photos?.forEach { scan.deletePhoto(it.path) }
        // A downloaded cover isn't one of the recipe's photos; deletePhoto ignores anything outside the photo folder.
        recipe?.recipe?.imageUrl?.let(scan::deletePhoto)
        dao.delete(id)
    }

    suspend fun setRating(id: Long, rating: Int?) = dao.setRating(id, rating)

    /** What [undoCook] needs to put a recipe back: its row as it was, and the log entry to remove. */
    class CookUndo(val before: RecipeEntity, val logId: Long? = null)

    /**
     * Records that the cook made this recipe, with their stars (null to skip rating) or as
     * "not for us", and adds it to the cooking log. Returns what Undo needs.
     */
    suspend fun recordMade(id: Long, rating: Int?, notForUs: Boolean = false): CookUndo? {
        val before = dao.getRecipe(id)?.recipe ?: return null
        val now = System.currentTimeMillis()
        dao.setCookState(
            id = id,
            rating = rating ?: before.rating,
            timesCooked = before.timesCooked + 1,
            lastCookedAt = now,
            skipped = notForUs,
        )
        val logId = dao.insertCookLog(CookLogEntity(recipeId = id, cookedAt = now, rating = rating))
        return CookUndo(before, logId)
    }

    /** Puts back the rating and cook history saved by [recordMade] or [moveToTry]. */
    suspend fun undoCook(undo: CookUndo) {
        val b = undo.before
        dao.setCookState(b.id, b.rating, b.timesCooked, b.lastCookedAt, b.skipped)
        undo.logId?.let { dao.deleteCookLog(it) }
    }

    /**
     * Clears the count and rating, so the recipe is on the To try list again. The cooking log
     * is kept: it's a diary, not the status.
     */
    suspend fun moveToTry(id: Long): CookUndo? {
        val before = dao.getRecipe(id)?.recipe ?: return null
        dao.setCookState(id, rating = null, timesCooked = 0, lastCookedAt = null, skipped = false)
        return CookUndo(before)
    }

    fun observeCookLog(recipeId: Long): Flow<List<CookLogEntity>> = dao.observeCookLog(recipeId)

    suspend fun setCookLogNote(entryId: Long, note: String) = dao.setCookLogNote(entryId, note.trim())

    /**
     * Removes one time from the log. The recipe counts one fewer cook, and "last made" moves
     * to the latest time still logged.
     */
    suspend fun deleteCookLogEntry(entryId: Long) {
        val entry = dao.getCookLogEntry(entryId) ?: return
        dao.deleteCookLog(entryId)
        val recipe = dao.getRecipe(entry.recipeId)?.recipe ?: return
        val times = (recipe.timesCooked - 1).coerceAtLeast(0)
        val last = if (times == 0) null else dao.latestCookedAt(recipe.id) ?: recipe.lastCookedAt
        dao.setCookState(recipe.id, recipe.rating, times, last, recipe.skipped)
    }

    suspend fun setNotes(id: Long, notes: String) = dao.setNotes(id, notes.trim())

    suspend fun setCover(id: Long, imageUrl: String?) {
        val recipe = dao.getRecipe(id)
        dao.setCover(id, imageUrl)
        // A downloaded cover that is replaced, and isn't also one of the recipe's photos, is no longer used.
        val old = recipe?.recipe?.imageUrl
        if (old != null && old != imageUrl && recipe.photos.none { it.path == old }) scan.deletePhoto(old)
    }

    suspend fun addPhoto(recipeId: Long, uri: Uri) {
        val path = scan.savePhoto(uri)
        dao.insertPhoto(RecipePhotoEntity(recipeId = recipeId, path = path))
    }

    suspend fun deletePhoto(photoId: Long) {
        val photo = dao.getPhoto(photoId) ?: return
        dao.deletePhoto(photoId)
        scan.deletePhoto(photo.path)
    }

    /**
     * Works out a per-serving estimate from the ingredients with the built-in food table and
     * stores it, marked as estimated. Returns the estimate so the screen can say what wasn't counted.
     */
    suspend fun estimateNutrition(id: Long): NutritionCalculator.Estimate? {
        val details = dao.getRecipe(id) ?: return null
        val estimate = NutritionCalculator.estimate(details.orderedIngredients, details.recipe.servings)
        val n = estimate.perServing
        dao.setNutrition(id, n.calories, n.proteinGrams, n.carbsGrams, n.fatGrams, estimated = true)
        return estimate
    }

    // Collections

    fun observeCollections(): Flow<List<CollectionEntity>> = dao.observeCollections()

    fun observeCollectionIds(recipeId: Long): Flow<List<Long>> = dao.observeCollectionIds(recipeId)

    fun observeInCollection(collectionId: Long): Flow<List<RecipeEntity>> = dao.observeInCollection(collectionId)

    suspend fun createCollection(name: String): Long = dao.insertCollection(CollectionEntity(name = name.trim()))

    /** Deletes a collection (its recipes are kept) and returns what [restoreCollection] needs to undo it. */
    suspend fun deleteCollection(collection: CollectionEntity): DeletedCollection {
        val refs = dao.getCollectionRefs(collection.id)
        dao.deleteCollection(collection.id)
        return DeletedCollection(collection, refs)
    }

    suspend fun restoreCollection(deleted: DeletedCollection) {
        // A recipe deleted in the meantime can't go back in.
        val stillThere = deleted.refs.filter { dao.getRecipe(it.recipeId) != null }
        dao.restoreCollection(deleted.collection, stillThere)
    }

    class DeletedCollection(val collection: CollectionEntity, val refs: List<CollectionRecipeEntity>)

    suspend fun setInCollection(collectionId: Long, recipeId: Long, inCollection: Boolean) {
        if (inCollection) {
            dao.addToCollection(CollectionRecipeEntity(collectionId, recipeId))
        } else {
            dao.removeFromCollection(collectionId, recipeId)
        }
    }

    suspend fun recipesInCollection(collectionId: Long): List<RecipeWithDetails> =
        dao.getInCollectionWithDetails(collectionId)

    private fun String.toPositiveIntOrNull(): Int? = trim().toIntOrNull()?.takeIf { it > 0 }

    private companion object {
        /** Image hosts whose links carry an expiry (TikTok, Instagram and Facebook CDNs). */
        val EXPIRING_IMAGE_HOSTS = listOf("tiktokcdn", "cdninstagram.com", "fbcdn.net")
    }
}
