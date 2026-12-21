package app.mise.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
abstract class RecipeDao {

    @Query("SELECT * FROM recipes ORDER BY createdAt DESC")
    abstract fun observeAll(): Flow<List<RecipeEntity>>

    /** Matches the title, tags or any ingredient. */
    @Query(
        """
        SELECT DISTINCT r.* FROM recipes r
        LEFT JOIN ingredients i ON i.recipeId = r.id
        WHERE r.title LIKE '%' || :query || '%'
           OR r.tags LIKE '%' || :query || '%'
           OR i.name LIKE '%' || :query || '%'
        ORDER BY r.createdAt DESC
        """,
    )
    abstract fun search(query: String): Flow<List<RecipeEntity>>

    @Transaction
    @Query("SELECT * FROM recipes WHERE id = :id")
    abstract fun observeRecipe(id: Long): Flow<RecipeWithDetails?>

    @Transaction
    @Query("SELECT * FROM recipes WHERE id = :id")
    abstract suspend fun getRecipe(id: Long): RecipeWithDetails?

    @Transaction
    @Query("SELECT * FROM recipes ORDER BY title COLLATE NOCASE")
    abstract fun observeAllWithDetails(): Flow<List<RecipeWithDetails>>

    @Transaction
    @Query("SELECT * FROM recipes ORDER BY createdAt")
    abstract suspend fun getAllWithDetails(): List<RecipeWithDetails>

    @Insert
    abstract suspend fun insertRecipe(recipe: RecipeEntity): Long

    @Update
    abstract suspend fun updateRecipe(recipe: RecipeEntity)

    @Insert
    abstract suspend fun insertIngredients(ingredients: List<IngredientEntity>)

    @Insert
    abstract suspend fun insertSteps(steps: List<StepEntity>)

    @Query("DELETE FROM ingredients WHERE recipeId = :recipeId")
    abstract suspend fun deleteIngredients(recipeId: Long)

    @Query("DELETE FROM steps WHERE recipeId = :recipeId")
    abstract suspend fun deleteSteps(recipeId: Long)

    /** Saves a recipe with its ingredients and steps in one transaction; returns the new recipe id. */
    @Transaction
    open suspend fun insertFull(
        recipe: RecipeEntity,
        ingredients: List<IngredientEntity>,
        steps: List<StepEntity>,
    ): Long {
        val id = insertRecipe(recipe)
        insertIngredients(ingredients.map { it.copy(id = 0, recipeId = id) })
        insertSteps(steps.map { it.copy(id = 0, recipeId = id) })
        return id
    }

    /** Replaces a recipe's row, ingredients and steps (used when the cook edits it). */
    @Transaction
    open suspend fun replaceFull(
        recipe: RecipeEntity,
        ingredients: List<IngredientEntity>,
        steps: List<StepEntity>,
    ) {
        updateRecipe(recipe)
        deleteIngredients(recipe.id)
        deleteSteps(recipe.id)
        insertIngredients(ingredients.map { it.copy(id = 0, recipeId = recipe.id) })
        insertSteps(steps.map { it.copy(id = 0, recipeId = recipe.id) })
    }

    @Query("DELETE FROM recipes WHERE id = :id")
    abstract suspend fun delete(id: Long)

    @Query("UPDATE recipes SET rating = :rating WHERE id = :id")
    abstract suspend fun setRating(id: Long, rating: Int?)

    /** Sets everything that decides Keeper / To try at once, so "Undo" can put it back exactly. */
    @Query(
        """
        UPDATE recipes SET rating = :rating, timesCooked = :timesCooked, lastCookedAt = :lastCookedAt,
        skipped = :skipped WHERE id = :id
        """,
    )
    abstract suspend fun setCookState(id: Long, rating: Int?, timesCooked: Int, lastCookedAt: Long?, skipped: Boolean)

    @Query("UPDATE recipes SET notes = :notes WHERE id = :id")
    abstract suspend fun setNotes(id: Long, notes: String)

    @Query("UPDATE ingredients SET section = :section WHERE id = :id")
    abstract suspend fun setIngredientSection(id: Long, section: String?)

    @Query("UPDATE recipes SET imageUrl = :imageUrl WHERE id = :id")
    abstract suspend fun setCover(id: Long, imageUrl: String?)

    @Query(
        """
        UPDATE recipes SET calories = :calories, proteinGrams = :protein, carbsGrams = :carbs,
        fatGrams = :fat, nutritionEstimated = :estimated,
        saturatedFatGrams = NULL, fiberGrams = NULL, sugarGrams = NULL, sodiumMg = NULL, cholesterolMg = NULL
        WHERE id = :id
        """,
    )
    abstract suspend fun setNutrition(
        id: Long,
        calories: Int?,
        protein: Double?,
        carbs: Double?,
        fat: Double?,
        estimated: Boolean,
    )

    // Cooking log

    @Insert
    abstract suspend fun insertCookLog(entry: CookLogEntity): Long

    @Insert
    abstract suspend fun insertCookLogs(entries: List<CookLogEntity>)

    @Query("SELECT * FROM cook_log WHERE id = :id")
    abstract suspend fun getCookLogEntry(id: Long): CookLogEntity?

    @Query("DELETE FROM cook_log WHERE id = :id")
    abstract suspend fun deleteCookLog(id: Long)

    @Query("UPDATE cook_log SET note = :note WHERE id = :id")
    abstract suspend fun setCookLogNote(id: Long, note: String)

    @Query("SELECT * FROM cook_log WHERE recipeId = :recipeId ORDER BY cookedAt DESC")
    abstract fun observeCookLog(recipeId: Long): Flow<List<CookLogEntity>>

    @Query("SELECT * FROM cook_log ORDER BY cookedAt")
    abstract suspend fun getAllCookLogs(): List<CookLogEntity>

    @Query("SELECT MAX(cookedAt) FROM cook_log WHERE recipeId = :recipeId")
    abstract suspend fun latestCookedAt(recipeId: Long): Long?

    // Photos

    @Insert
    abstract suspend fun insertPhoto(photo: RecipePhotoEntity): Long

    @Insert
    abstract suspend fun insertPhotos(photos: List<RecipePhotoEntity>)

    @Query("SELECT * FROM recipe_photos WHERE id = :id")
    abstract suspend fun getPhoto(id: Long): RecipePhotoEntity?

    @Query("DELETE FROM recipe_photos WHERE id = :id")
    abstract suspend fun deletePhoto(id: Long)

    // Collections

    @Query("SELECT * FROM collections ORDER BY name COLLATE NOCASE")
    abstract fun observeCollections(): Flow<List<CollectionEntity>>

    @Query("SELECT * FROM collections ORDER BY name COLLATE NOCASE")
    abstract suspend fun getCollections(): List<CollectionEntity>

    @Insert
    abstract suspend fun insertCollection(collection: CollectionEntity): Long

    @Query("DELETE FROM collections WHERE id = :id")
    abstract suspend fun deleteCollection(id: Long)

    @Query("SELECT * FROM collection_recipes WHERE collectionId = :collectionId")
    abstract suspend fun getCollectionRefs(collectionId: Long): List<CollectionRecipeEntity>

    /** Puts a deleted collection back with the same id and recipes, for Undo. */
    @Transaction
    open suspend fun restoreCollection(collection: CollectionEntity, refs: List<CollectionRecipeEntity>) {
        insertCollection(collection)
        refs.forEach { addToCollection(it) }
    }

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    abstract suspend fun addToCollection(ref: CollectionRecipeEntity)

    @Query("DELETE FROM collection_recipes WHERE collectionId = :collectionId AND recipeId = :recipeId")
    abstract suspend fun removeFromCollection(collectionId: Long, recipeId: Long)

    @Query("SELECT collectionId FROM collection_recipes WHERE recipeId = :recipeId")
    abstract fun observeCollectionIds(recipeId: Long): Flow<List<Long>>

    @Query("SELECT * FROM collection_recipes")
    abstract suspend fun getCollectionRefs(): List<CollectionRecipeEntity>

    @Query(
        """
        SELECT r.* FROM recipes r
        JOIN collection_recipes c ON c.recipeId = r.id
        WHERE c.collectionId = :collectionId
        ORDER BY r.createdAt DESC
        """,
    )
    abstract fun observeInCollection(collectionId: Long): Flow<List<RecipeEntity>>

    @Transaction
    @Query(
        """
        SELECT r.* FROM recipes r
        JOIN collection_recipes c ON c.recipeId = r.id
        WHERE c.collectionId = :collectionId
        """,
    )
    abstract suspend fun getInCollectionWithDetails(collectionId: Long): List<RecipeWithDetails>
}
