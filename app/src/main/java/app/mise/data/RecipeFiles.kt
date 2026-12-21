package app.mise.data

import app.mise.domain.Sections
import app.mise.importer.Durations
import app.mise.importer.JsonLdRecipeParser
import org.json.JSONArray
import org.json.JSONObject
import java.io.InputStream
import java.io.OutputStream

/**
 * Recipe files in the schema.org Recipe format (the same JSON-LD recipe sites publish),
 * plus a full backup that adds notes, ratings, collections, the meal plan, the shopping
 * list and the pantry.
 */
class RecipeFiles(
    private val recipes: RecipeDao,
    private val kitchen: KitchenDao,
    private val repository: RecipeRepository,
) {

    /** One recipe as a schema.org Recipe object. */
    fun toSchemaOrg(details: RecipeWithDetails): JSONObject {
        val r = details.recipe
        return JSONObject().apply {
            put("@context", "https://schema.org")
            put("@type", "Recipe")
            put("name", r.title)
            r.sourceUrl?.let { put("url", it) }
            r.imageUrl?.takeIf { it.startsWith("http") }?.let { put("image", it) }
            // Both, as recipe sites do: the servings to scale by, and what it makes ("12 sliders").
            val yields = listOfNotNull(r.servings?.let { "$it servings" }, r.yieldText?.takeIf { it.isNotBlank() })
            when (yields.size) {
                0 -> {}
                1 -> put("recipeYield", yields.single())
                else -> put("recipeYield", JSONArray(yields))
            }
            Durations.toIso(r.prepMinutes)?.let { put("prepTime", it) }
            Durations.toIso(r.cookMinutes)?.let { put("cookTime", it) }
            Durations.toIso(r.totalMinutes)?.let { put("totalTime", it) }
            if (r.tags.isNotBlank()) put("keywords", r.tags.split(',').joinToString(", "))
            // Groups go in as label lines ("For the sauce:"), which other apps show as they are
            // and Simmer reads back as groups.
            put(
                "recipeIngredient",
                JSONArray(
                    Sections.group(details.orderedIngredients) { it.section }.flatMap { g ->
                        listOfNotNull(g.name?.let { "$it:" }) + g.items.map { it.value.raw }
                    },
                ),
            )
            fun step(s: StepEntity) = JSONObject().put("@type", "HowToStep").put("text", s.text)
            val stepGroups = Sections.group(details.orderedSteps) { it.section }
            put(
                "recipeInstructions",
                JSONArray(
                    if (stepGroups.none { it.name != null }) {
                        details.orderedSteps.map(::step)
                    } else {
                        stepGroups.flatMap { g ->
                            if (g.name == null) {
                                g.items.map { step(it.value) }
                            } else {
                                listOf(
                                    JSONObject().put("@type", "HowToSection").put("name", g.name)
                                        .put("itemListElement", JSONArray(g.items.map { step(it.value) })),
                                )
                            }
                        }
                    },
                ),
            )
            if (r.calories != null || r.proteinGrams != null || r.carbsGrams != null || r.fatGrams != null) {
                put(
                    "nutrition",
                    JSONObject().apply {
                        put("@type", "NutritionInformation")
                        r.calories?.let { put("calories", "$it kcal") }
                        r.proteinGrams?.let { put("proteinContent", "${it.toInt()} g") }
                        r.carbsGrams?.let { put("carbohydrateContent", "${it.toInt()} g") }
                        r.fatGrams?.let { put("fatContent", "${it.toInt()} g") }
                        r.saturatedFatGrams?.let { put("saturatedFatContent", "${oneDecimal(it)} g") }
                        r.fiberGrams?.let { put("fiberContent", "${oneDecimal(it)} g") }
                        r.sugarGrams?.let { put("sugarContent", "${oneDecimal(it)} g") }
                        r.sodiumMg?.let { put("sodiumContent", "${it.toInt()} mg") }
                        r.cholesterolMg?.let { put("cholesterolContent", "${it.toInt()} mg") }
                    },
                )
            }
        }
    }

    /** 2.0 -> "2", 1.25 -> "1.3". */
    private fun oneDecimal(value: Double): String {
        val rounded = Math.round(value * 10) / 10.0
        return if (rounded % 1.0 == 0.0) rounded.toLong().toString() else rounded.toString()
    }

    /** A shareable file of several recipes (a collection, or one recipe). */
    fun recipesFile(list: List<RecipeWithDetails>): String =
        JSONObject()
            .put("@context", "https://schema.org")
            .put("@graph", JSONArray(list.map(::toSchemaOrg)))
            .toString(2)

    suspend fun writeBackup(out: OutputStream) {
        val all = recipes.getAllWithDetails()
        val collections = recipes.getCollections()
        val refs = recipes.getCollectionRefs()
        val log = recipes.getAllCookLogs().groupBy { it.recipeId }
        val backup = JSONObject().apply {
            put("format", "mise-backup")
            put("version", 1)
            put("exportedAt", System.currentTimeMillis())
            put(
                "recipes",
                JSONArray(
                    all.map { d ->
                        toSchemaOrg(d).apply {
                            put("miseId", d.recipe.id)
                            put("miseNotes", d.recipe.notes)
                            d.recipe.sourceNotes?.let { put("miseSourceNotes", it) }
                            d.recipe.rating?.let { put("miseRating", it) }
                            put("miseTimesCooked", d.recipe.timesCooked)
                            d.recipe.lastCookedAt?.let { put("miseLastCookedAt", it) }
                            put("miseNotForUs", d.recipe.skipped)
                            put("miseSource", d.recipe.source)
                            put("miseNutritionEstimated", d.recipe.nutritionEstimated)
                            d.recipe.occasion?.let { put("miseOccasion", it) }
                            d.recipe.category?.let { put("miseCategory", it) }
                            d.recipe.slushiSetting?.let { put("miseSlushiSetting", it) }
                            put(
                                "miseCookLog",
                                JSONArray(
                                    log[d.recipe.id].orEmpty().map {
                                        JSONObject().put("cookedAt", it.cookedAt).put("rating", it.rating ?: JSONObject.NULL)
                                            .put("note", it.note)
                                    },
                                ),
                            )
                            put(
                                "miseCollections",
                                JSONArray(
                                    refs.filter { it.recipeId == d.recipe.id }
                                        .mapNotNull { ref -> collections.firstOrNull { it.id == ref.collectionId }?.name },
                                ),
                            )
                        }
                    },
                ),
            )
            put(
                "mealPlan",
                JSONArray(
                    kitchen.getAllPlan().map {
                        JSONObject().put("epochDay", it.epochDay).put("slot", it.slot)
                            .put("recipeMiseId", it.recipeId ?: JSONObject.NULL).put("note", it.note ?: JSONObject.NULL)
                    },
                ),
            )
            put(
                "shopping",
                JSONArray(
                    kitchen.getShopping().map {
                        JSONObject().put("name", it.name).put("quantity", it.quantity ?: JSONObject.NULL)
                            .put("unit", it.unit ?: JSONObject.NULL).put("checked", it.checked)
                            .put("fromRecipes", it.fromRecipes)
                    },
                ),
            )
            put(
                "pantry",
                JSONArray(kitchen.getPantry().map { JSONObject().put("name", it.name).put("useSoon", it.useSoon) }),
            )
        }
        out.write(backup.toString(2).toByteArray(Charsets.UTF_8))
    }

    /**
     * Restores a backup made by [writeBackup], adding to what's already in the app
     * (nothing is deleted). Returns the number of recipes restored.
     */
    suspend fun restoreBackup(input: InputStream): Int {
        val json = JSONObject(input.readBytes().toString(Charsets.UTF_8))
        require(json.optString("format") == "mise-backup") { "That isn't a Simmer backup file." }

        val idMap = mutableMapOf<Long, Long>()
        val collectionIds = recipes.getCollections().associate { it.name to it.id }.toMutableMap()
        val list = json.optJSONArray("recipes") ?: JSONArray()
        for (i in 0 until list.length()) {
            val obj = list.getJSONObject(i)
            val imported = JsonLdRecipeParser.parseRecipeObject(obj, pageUrl = null)
            val source = runCatching { RecipeSource.valueOf(obj.optString("miseSource")) }.getOrDefault(RecipeSource.FILE)
            val occasion = app.mise.domain.Occasion.fromStored(obj.optString("miseOccasion").ifBlank { null })
            val draft = RecipeDraft.from(imported).copy(sourceNotes = obj.optString("miseSourceNotes"))
            // A saved category wins; older exports fall back to the guess from tags and title.
            val category = app.mise.domain.RecipeCategory.fromStored(obj.optString("miseCategory").ifBlank { null }) ?: draft.category
            val slushiSetting = app.mise.domain.NinjaSlushi.Setting.fromStored(obj.optString("miseSlushiSetting").ifBlank { null })
                ?: draft.slushiSetting
            val newId = repository.saveDraft(
                draft.copy(source = source, occasion = occasion, category = category, slushiSetting = slushiSetting),
            )
            if (obj.has("miseId")) idMap[obj.getLong("miseId")] = newId
            obj.optString("miseNotes").takeIf { it.isNotBlank() }?.let { recipes.setNotes(newId, it) }
            recipes.setCookState(
                id = newId,
                rating = if (obj.has("miseRating")) obj.getInt("miseRating") else null,
                timesCooked = obj.optInt("miseTimesCooked", 0),
                lastCookedAt = if (obj.has("miseLastCookedAt")) obj.getLong("miseLastCookedAt") else null,
                skipped = obj.optBoolean("miseNotForUs", false),
            )
            val cookLog = obj.optJSONArray("miseCookLog")
            if (cookLog == null && obj.has("miseLastCookedAt")) {
                // Older backups had no log; the last time made starts it, as on upgrade.
                recipes.insertCookLog(CookLogEntity(recipeId = newId, cookedAt = obj.getLong("miseLastCookedAt")))
            }
            if (cookLog != null) recipes.insertCookLogs(
                (0 until cookLog.length()).map { j ->
                    val e = cookLog.getJSONObject(j)
                    CookLogEntity(
                        recipeId = newId,
                        cookedAt = e.getLong("cookedAt"),
                        rating = if (e.isNull("rating")) null else e.getInt("rating"),
                        note = e.optString("note"),
                    )
                },
            )
            if (obj.optBoolean("miseNutritionEstimated")) {
                imported.nutrition?.let {
                    recipes.setNutrition(newId, it.calories, it.proteinGrams, it.carbsGrams, it.fatGrams, estimated = true)
                }
            }
            val names = obj.optJSONArray("miseCollections") ?: JSONArray()
            for (j in 0 until names.length()) {
                val name = names.getString(j)
                val cid = collectionIds.getOrPut(name) { recipes.insertCollection(CollectionEntity(name = name)) }
                recipes.addToCollection(CollectionRecipeEntity(cid, newId))
            }
        }

        val plan = json.optJSONArray("mealPlan") ?: JSONArray()
        for (i in 0 until plan.length()) {
            val p = plan.getJSONObject(i)
            val oldRecipe = if (p.isNull("recipeMiseId")) null else p.getLong("recipeMiseId")
            val recipeId = oldRecipe?.let { idMap[it] }
            if (oldRecipe != null && recipeId == null) continue
            kitchen.insertPlan(
                MealPlanEntity(
                    epochDay = p.getLong("epochDay"),
                    slot = p.optString("slot", "Dinner"),
                    recipeId = recipeId,
                    note = if (p.isNull("note")) null else p.getString("note"),
                ),
            )
        }

        val shopping = json.optJSONArray("shopping") ?: JSONArray()
        for (i in 0 until shopping.length()) {
            val s = shopping.getJSONObject(i)
            val name = s.getString("name")
            val key = app.mise.domain.Shopping.key(name)
            kitchen.insertShopping(
                ShoppingItemEntity(
                    name = name,
                    key = key,
                    quantity = if (s.isNull("quantity")) null else s.getDouble("quantity"),
                    unit = if (s.isNull("unit")) null else s.getString("unit"),
                    aisle = app.mise.domain.Shopping.aisle(key),
                    checked = s.optBoolean("checked"),
                    fromRecipes = s.optString("fromRecipes"),
                ),
            )
        }

        val pantry = json.optJSONArray("pantry") ?: JSONArray()
        for (i in 0 until pantry.length()) {
            val p = pantry.getJSONObject(i)
            kitchen.insertPantry(PantryItemEntity(name = p.getString("name"), useSoon = p.optBoolean("useSoon")))
        }
        return list.length()
    }
}
