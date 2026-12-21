package app.mise.data

import app.mise.domain.NinjaSlushi
import app.mise.domain.Occasion
import app.mise.domain.RecipeCategory
import app.mise.domain.Sections
import app.mise.importer.ImportedRecipe
import app.mise.importer.Nutrition

/**
 * A recipe being reviewed or edited. Fields are plain text so the editor can bind to them
 * directly; ingredient lines are parsed into amount / unit / item when saved.
 */
data class RecipeDraft(
    /** Set when editing a saved recipe. */
    val existingId: Long? = null,
    val title: String = "",
    val servings: String = "",
    val prepMinutes: String = "",
    val cookMinutes: String = "",
    val totalMinutes: String = "",
    /** What it makes when that isn't just servings ("12 sliders"); blank otherwise. */
    val yieldText: String = "",
    /** The recipe author's notes from the page it came from. */
    val sourceNotes: String = "",
    /** Comma-separated. */
    val tags: String = "",
    /** One line each; a line made by [Sections.header] starts a group ("For the sauce"). */
    val ingredients: List<String> = listOf(""),
    /** One step each; a line made by [Sections.header] starts a group. */
    val steps: List<String> = listOf(""),
    val source: RecipeSource = RecipeSource.MANUAL,
    val sourceUrl: String? = null,
    val imageUrl: String? = null,
    val nutrition: Nutrition? = null,
    /** Scanned pages or cards to keep with the recipe (new recipes only). */
    val originalPhotos: List<String> = emptyList(),
    /** Kept for a kind of day (e.g. camping) instead of everyday planning; null for everyday. */
    val occasion: Occasion? = null,
    /** Meal, dessert, drink…; null when not sorted yet. */
    val category: RecipeCategory? = null,
    /** The Ninja Slushi program; only kept when [category] is Ninja Slushi. */
    val slushiSetting: NinjaSlushi.Setting? = null,
    /** The cook's own notes, saved with a new recipe or idea (existing recipes edit notes on the recipe page). */
    val notes: String = "",
    /** The short "idea" form: title, a note and a photo. The cook can open the full form at any time. */
    val quick: Boolean = false,
) {
    companion object {
        fun from(imported: ImportedRecipe) = RecipeDraft(
            title = imported.title,
            servings = imported.servings?.toString().orEmpty(),
            prepMinutes = imported.prepMinutes?.toString().orEmpty(),
            cookMinutes = imported.cookMinutes?.toString().orEmpty(),
            totalMinutes = imported.totalMinutes?.toString().orEmpty(),
            yieldText = imported.yieldText.orEmpty(),
            sourceNotes = imported.notes.orEmpty(),
            tags = imported.tags.joinToString(", "),
            // Groups named on the recipe card, then "For the sauce:" lines, start a group instead of
            // being ingredients without an amount.
            ingredients = Sections.markHeaders(
                imported.ingredients.flatMapIndexed { i, ingredient ->
                    imported.ingredientSections[i]?.let { listOf(Sections.header(it), ingredient.raw) } ?: listOf(ingredient.raw)
                },
            ).ifEmpty { listOf("") },
            steps = imported.steps.flatMapIndexed { i, step ->
                imported.stepSections[i]?.let { listOf(Sections.header(it), step) } ?: listOf(step)
            }.ifEmpty { listOf("") },
            source = imported.source,
            sourceUrl = imported.sourceUrl,
            imageUrl = imported.imageUrl,
            nutrition = imported.nutrition,
            originalPhotos = imported.originalPhotos,
            category = RecipeCategory.detect(imported.title, imported.tags),
        ).let { draft ->
            if (draft.category != RecipeCategory.NINJA_SLUSHI) draft
            else draft.copy(slushiSetting = NinjaSlushi.detectSetting(imported.title, imported.tags, imported.ingredients.map { it.raw }))
        }

        fun from(details: RecipeWithDetails): RecipeDraft {
            val r = details.recipe
            return RecipeDraft(
                existingId = r.id,
                title = r.title,
                servings = r.servings?.toString().orEmpty(),
                prepMinutes = r.prepMinutes?.toString().orEmpty(),
                cookMinutes = r.cookMinutes?.toString().orEmpty(),
                totalMinutes = r.totalMinutes?.toString().orEmpty(),
                yieldText = r.yieldText.orEmpty(),
                sourceNotes = r.sourceNotes.orEmpty(),
                tags = r.tags.split(',').filter { it.isNotBlank() }.joinToString(", "),
                ingredients = Sections.lines(details.orderedIngredients, { it.raw }, { it.section }).ifEmpty { listOf("") },
                steps = Sections.lines(details.orderedSteps, { it.text }, { it.section }).ifEmpty { listOf("") },
                source = runCatching { RecipeSource.valueOf(r.source) }.getOrDefault(RecipeSource.MANUAL),
                sourceUrl = r.sourceUrl,
                imageUrl = r.imageUrl,
                occasion = Occasion.fromStored(r.occasion),
                category = RecipeCategory.fromStored(r.category),
                slushiSetting = NinjaSlushi.Setting.fromStored(r.slushiSetting),
                nutrition = Nutrition(
                    calories = r.calories,
                    proteinGrams = r.proteinGrams,
                    carbsGrams = r.carbsGrams,
                    fatGrams = r.fatGrams,
                    saturatedFatGrams = r.saturatedFatGrams,
                    fiberGrams = r.fiberGrams,
                    sugarGrams = r.sugarGrams,
                    sodiumMg = r.sodiumMg,
                    cholesterolMg = r.cholesterolMg,
                ).takeUnless { it.isEmpty },
            )
        }
    }
}
