package app.mise.data

import app.mise.importer.ImportedRecipe
import app.mise.importer.StepTimes
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * "Rescan all recipes": reads each saved recipe's web page again and fills in what the
 * importer used to miss — times, the author's notes, ingredient groups, what it makes,
 * nutrition and a missing photo. Recipes without a page (videos, scans, typed in) get
 * times worked out from their steps. Only blanks are filled: nothing the cook typed or
 * changed is overwritten.
 */
object RecipeRescan {

    /** What a rescan filled in on one recipe. */
    enum class Filled(val label: String) {
        TIMES("times"), NOTES("notes"), GROUPS("ingredient groups"), YIELD("yield"), NUTRITION("nutrition"), PHOTO("photo"),
    }

    data class Result(
        val recipe: RecipeEntity,
        /** Ingredient id to its new group name. */
        val sections: Map<Long, String>,
        val filled: Set<Filled>,
    )

    /**
     * The saved recipe with its blanks filled from [fresh] (the page read again), or from its
     * own steps when there's no page.
     */
    fun merge(saved: RecipeWithDetails, fresh: ImportedRecipe?): Result {
        var r = saved.recipe
        val filled = mutableSetOf<Filled>()

        // Times: the page's own, else what the steps say.
        val stepTimes = StepTimes.fill(
            ImportedRecipe(
                title = r.title, sourceUrl = null, imageUrl = null, servings = null,
                prepMinutes = r.prepMinutes ?: fresh?.prepMinutes, cookMinutes = r.cookMinutes ?: fresh?.cookMinutes,
                totalMinutes = r.totalMinutes ?: fresh?.totalMinutes,
                ingredients = emptyList(), steps = saved.orderedSteps.map { it.text }, tags = emptyList(),
            ),
        )
        val prep = r.prepMinutes ?: stepTimes.prepMinutes
        val cook = r.cookMinutes ?: stepTimes.cookMinutes
        val total = r.totalMinutes ?: stepTimes.totalMinutes
        if (prep != r.prepMinutes || cook != r.cookMinutes || total != r.totalMinutes) {
            r = r.copy(prepMinutes = prep, cookMinutes = cook, totalMinutes = total)
            filled += Filled.TIMES
        }
        if (fresh == null) return Result(r, emptyMap(), filled)

        if (r.sourceNotes.isNullOrBlank() && !fresh.notes.isNullOrBlank()) {
            r = r.copy(sourceNotes = fresh.notes)
            filled += Filled.NOTES
        }
        if (r.yieldText.isNullOrBlank() && !fresh.yieldText.isNullOrBlank()) {
            r = r.copy(yieldText = fresh.yieldText)
            filled += Filled.YIELD
        }
        if (r.servings == null && fresh.servings != null) {
            r = r.copy(servings = fresh.servings)
            filled += Filled.YIELD
        }
        if (r.imageUrl == null && fresh.imageUrl?.startsWith("http") == true) {
            r = r.copy(imageUrl = fresh.imageUrl)
            filled += Filled.PHOTO
        }

        val n = fresh.nutrition
        if (n != null && !n.isEmpty) {
            val hasAny = r.calories != null || r.proteinGrams != null || r.carbsGrams != null || r.fatGrams != null
            if (!hasAny || r.nutritionEstimated) {
                // The recipe's own figures beat an estimate.
                r = r.copy(
                    calories = n.calories, proteinGrams = n.proteinGrams, carbsGrams = n.carbsGrams, fatGrams = n.fatGrams,
                    saturatedFatGrams = n.saturatedFatGrams, fiberGrams = n.fiberGrams, sugarGrams = n.sugarGrams,
                    sodiumMg = n.sodiumMg, cholesterolMg = n.cholesterolMg, nutritionEstimated = false,
                )
                filled += Filled.NUTRITION
            } else {
                val before = r
                r = r.copy(
                    saturatedFatGrams = r.saturatedFatGrams ?: n.saturatedFatGrams,
                    fiberGrams = r.fiberGrams ?: n.fiberGrams,
                    sugarGrams = r.sugarGrams ?: n.sugarGrams,
                    sodiumMg = r.sodiumMg ?: n.sodiumMg,
                    cholesterolMg = r.cholesterolMg ?: n.cholesterolMg,
                )
                if (r != before) filled += Filled.NUTRITION
            }
        }

        // Groups only when the list is still exactly as imported, so a group never lands on the wrong lines.
        val ingredients = saved.orderedIngredients
        val sections = mutableMapOf<Long, String>()
        if (fresh.ingredientSections.isNotEmpty() && ingredients.none { !it.section.isNullOrBlank() } &&
            ingredients.map { normalize(it.raw) } == fresh.ingredients.map { normalize(it.raw) }
        ) {
            var current: String? = null
            ingredients.forEachIndexed { i, ingredient ->
                fresh.ingredientSections[i]?.let { current = it }
                current?.let { sections[ingredient.id] = it }
            }
            if (sections.isNotEmpty()) filled += Filled.GROUPS
        }
        return Result(r, sections, filled)
    }

    private fun normalize(line: String) = line.lowercase().replace(Regex("""\s+"""), " ").trim()

    /** A saved recipe whose page can be read again. */
    fun hasPage(recipe: RecipeEntity): Boolean =
        recipe.source == RecipeSource.LINK.name && recipe.sourceUrl?.startsWith("http") == true
}

/** Runs [RecipeRescan] over the whole library in the background, so it carries on if the cook leaves Settings. */
class RecipeRescanner(
    private val dao: RecipeDao,
    /** Reads a recipe page again; null when it can't be read. */
    private val fetch: suspend (String) -> ImportedRecipe?,
) {
    sealed interface State {
        data object Idle : State
        data class Running(val done: Int, val total: Int, val current: String) : State
        data class Finished(val updated: Int, val checked: Int, val unreadable: List<String>, val counts: Map<RecipeRescan.Filled, Int>) : State
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var job: Job? = null
    private val _state = MutableStateFlow<State>(State.Idle)
    val state: StateFlow<State> = _state

    fun start() {
        if (job?.isActive == true) return
        job = scope.launch {
            val all = dao.getAllWithDetails()
            val counts = mutableMapOf<RecipeRescan.Filled, Int>()
            val unreadable = mutableListOf<String>()
            var updated = 0
            var checked = 0
            for ((i, saved) in all.withIndex()) {
                if (!isActive) break
                val recipe = saved.recipe
                _state.value = State.Running(i, all.size, recipe.title)
                val fresh = if (RecipeRescan.hasPage(recipe)) {
                    runCatching { fetch(recipe.sourceUrl!!) }.getOrNull().also {
                        if (it == null) unreadable += recipe.title
                        // Go easy on recipe sites.
                        delay(PAUSE_MS)
                    }
                } else {
                    null
                }
                val result = RecipeRescan.merge(saved, fresh)
                checked++
                if (result.filled.isEmpty()) continue
                dao.updateRecipe(result.recipe)
                result.sections.forEach { (id, name) -> dao.setIngredientSection(id, name) }
                result.filled.forEach { counts[it] = (counts[it] ?: 0) + 1 }
                updated++
            }
            if (isActive) _state.value = State.Finished(updated, checked, unreadable, counts)
        }
    }

    fun cancel() {
        job?.cancel()
        _state.value = State.Idle
    }

    fun dismiss() {
        if (_state.value is State.Finished) _state.value = State.Idle
    }

    private companion object {
        const val PAUSE_MS = 400L
    }
}
