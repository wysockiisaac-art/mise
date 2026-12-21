package app.mise.data

import androidx.room.ColumnInfo
import androidx.room.Embedded
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import androidx.room.Relation

/** Where a recipe came from. Stored as its name. */
enum class RecipeSource { LINK, VIDEO, SCAN, HANDWRITTEN, PDF, FILE, MANUAL, PASTED }

@Entity(tableName = "recipes")
data class RecipeEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    val source: String = RecipeSource.LINK.name,
    val sourceUrl: String? = null,
    /** Web URL or local file path of the cover photo. */
    val imageUrl: String? = null,
    /** Servings as written in the recipe; null when the source didn't say. */
    val servings: Int? = null,
    val prepMinutes: Int? = null,
    val cookMinutes: Int? = null,
    val totalMinutes: Int? = null,
    /** Comma-separated, e.g. "Dinner,Fish". */
    val tags: String = "",
    /** The user's own notes. Kept apart from the imported text so editing the recipe never overwrites them. */
    val notes: String = "",
    /** 1–5 stars, null when not rated. */
    val rating: Int? = null,
    /** Per-serving nutrition. */
    val calories: Int? = null,
    val proteinGrams: Double? = null,
    val carbsGrams: Double? = null,
    val fatGrams: Double? = null,
    val saturatedFatGrams: Double? = null,
    val fiberGrams: Double? = null,
    val sugarGrams: Double? = null,
    val sodiumMg: Double? = null,
    val cholesterolMg: Double? = null,
    /** What the recipe makes when it isn't just servings: "12 sliders", "2 loaves", "1 quart". */
    val yieldText: String? = null,
    /** The recipe author's notes and tips, from the page it came from. Separate from the cook's own [notes]. */
    val sourceNotes: String? = null,
    /** True when nutrition came from an estimate rather than the source. */
    val nutritionEstimated: Boolean = false,
    /** How many times the cook said they made it. A recipe never made or rated is "To try". */
    @ColumnInfo(defaultValue = "0") val timesCooked: Int = 0,
    val lastCookedAt: Long? = null,
    /** "Not for us": made it, didn't like it. Hidden from Keepers and To try. */
    @ColumnInfo(defaultValue = "0") val skipped: Boolean = false,
    /** An [app.mise.domain.Occasion] name such as "CAMPING"; null for everyday recipes. */
    val occasion: String? = null,
    /** A [app.mise.domain.RecipeCategory] name such as "DESSERT"; null when not sorted yet. */
    val category: String? = null,
    /** A [app.mise.domain.NinjaSlushi.Setting] name such as "FRAPPE"; only for Ninja Slushi recipes. */
    val slushiSetting: String? = null,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis(),
)

/**
 * One ingredient line, stored structured (amount, unit, item) so scaling, unit
 * conversion and shopping lists can work on it. [raw] keeps the original text.
 */
@Entity(
    tableName = "ingredients",
    foreignKeys = [
        ForeignKey(
            entity = RecipeEntity::class,
            parentColumns = ["id"],
            childColumns = ["recipeId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [Index("recipeId")],
)
data class IngredientEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val recipeId: Long = 0,
    val position: Int,
    val quantity: Double?,
    /** Upper end of a range such as "2–3 cloves"; null otherwise. */
    val quantityMax: Double?,
    val unit: String?,
    val name: String,
    val raw: String,
    /** The group it's in, e.g. "For the sauce"; null when the recipe has no groups. */
    val section: String? = null,
)

@Entity(
    tableName = "steps",
    foreignKeys = [
        ForeignKey(
            entity = RecipeEntity::class,
            parentColumns = ["id"],
            childColumns = ["recipeId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [Index("recipeId")],
)
data class StepEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val recipeId: Long = 0,
    val position: Int,
    val text: String,
    /** The group it's in, e.g. "Frosting"; null when the recipe has no groups. */
    val section: String? = null,
)

/** A photo stored in the app's own files: a scanned original, or the cook's "how mine turned out" shot. */
@Entity(
    tableName = "recipe_photos",
    foreignKeys = [
        ForeignKey(
            entity = RecipeEntity::class,
            parentColumns = ["id"],
            childColumns = ["recipeId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [Index("recipeId")],
)
data class RecipePhotoEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val recipeId: Long,
    val path: String,
    /** True for the scanned page or card the recipe was read from. */
    val isOriginal: Boolean = false,
    val createdAt: Long = System.currentTimeMillis(),
)

/** One time the cook made a recipe: when, the stars given then, and a note about how it went. */
@Entity(
    tableName = "cook_log",
    foreignKeys = [
        ForeignKey(
            entity = RecipeEntity::class,
            parentColumns = ["id"],
            childColumns = ["recipeId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [Index("recipeId")],
)
data class CookLogEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val recipeId: Long,
    val cookedAt: Long = System.currentTimeMillis(),
    /** Stars given that time; null when the cook skipped rating. */
    val rating: Int? = null,
    val note: String = "",
)

@Entity(tableName = "collections")
data class CollectionEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val createdAt: Long = System.currentTimeMillis(),
)

@Entity(
    tableName = "collection_recipes",
    primaryKeys = ["collectionId", "recipeId"],
    foreignKeys = [
        ForeignKey(
            entity = CollectionEntity::class,
            parentColumns = ["id"],
            childColumns = ["collectionId"],
            onDelete = ForeignKey.CASCADE,
        ),
        ForeignKey(
            entity = RecipeEntity::class,
            parentColumns = ["id"],
            childColumns = ["recipeId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [Index("recipeId")],
)
data class CollectionRecipeEntity(
    val collectionId: Long,
    val recipeId: Long,
)

@Entity(tableName = "shopping_items", indices = [Index("key")])
data class ShoppingItemEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    /** What's shown, e.g. "Yellow onions". */
    val name: String,
    /** Normalized name used to merge duplicates, e.g. "yellow onion". */
    val key: String,
    val quantity: Double?,
    val unit: String?,
    val aisle: String,
    val checked: Boolean = false,
    /** Titles of the recipes this item came from, separated by " · ". */
    val fromRecipes: String = "",
    val createdAt: Long = System.currentTimeMillis(),
)

@Entity(
    tableName = "meal_plan",
    foreignKeys = [
        ForeignKey(
            entity = RecipeEntity::class,
            parentColumns = ["id"],
            childColumns = ["recipeId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [Index("epochDay"), Index("recipeId")],
)
data class MealPlanEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    /** Days since 1970-01-01 (LocalDate.toEpochDay()). */
    val epochDay: Long,
    /** "Breakfast", "Lunch" or "Dinner". */
    val slot: String,
    val recipeId: Long?,
    /** Free text for meals without a recipe, e.g. "Leftovers" or "Pizza night". */
    val note: String? = null,
)

@Entity(tableName = "pantry_items")
data class PantryItemEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    /** Should be used up soon; recipes that use it are shown first. */
    val useSoon: Boolean = false,
    val createdAt: Long = System.currentTimeMillis(),
)

data class RecipeWithDetails(
    @Embedded val recipe: RecipeEntity,
    @Relation(parentColumn = "id", entityColumn = "recipeId")
    val ingredients: List<IngredientEntity>,
    @Relation(parentColumn = "id", entityColumn = "recipeId")
    val steps: List<StepEntity>,
    @Relation(parentColumn = "id", entityColumn = "recipeId")
    val photos: List<RecipePhotoEntity>,
) {
    val orderedIngredients: List<IngredientEntity> get() = ingredients.sortedBy { it.position }
    val orderedSteps: List<StepEntity> get() = steps.sortedBy { it.position }
}

data class PlanEntryWithRecipe(
    @Embedded val entry: MealPlanEntity,
    @Relation(parentColumn = "recipeId", entityColumn = "id")
    val recipe: RecipeEntity?,
)
