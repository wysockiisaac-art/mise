package app.mise.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import app.mise.domain.NinjaSlushi
import app.mise.domain.RecipeCategory

@Database(
    entities = [
        RecipeEntity::class,
        IngredientEntity::class,
        StepEntity::class,
        RecipePhotoEntity::class,
        CollectionEntity::class,
        CollectionRecipeEntity::class,
        ShoppingItemEntity::class,
        MealPlanEntity::class,
        PantryItemEntity::class,
        CookLogEntity::class,
    ],
    version = 7,
    exportSchema = true,
)
abstract class MiseDatabase : RoomDatabase() {
    abstract fun recipeDao(): RecipeDao
    abstract fun kitchenDao(): KitchenDao

    companion object {
        /** 2.0: Keepers and To try — how often a recipe was made, and "not for us". */
        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE recipes ADD COLUMN timesCooked INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE recipes ADD COLUMN lastCookedAt INTEGER")
                db.execSQL("ALTER TABLE recipes ADD COLUMN skipped INTEGER NOT NULL DEFAULT 0")
            }
        }

        /** Occasions: recipes and ideas kept for camping trips rather than everyday meals. */
        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE recipes ADD COLUMN occasion TEXT")
            }
        }

        /** Categories: meal, dessert, drink, Ninja Slushi, appetizer. Saved recipes get a first guess. */
        val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE recipes ADD COLUMN category TEXT")
                val guesses = mutableListOf<Pair<Long, String>>()
                db.query("SELECT id, title, tags FROM recipes").use { c ->
                    while (c.moveToNext()) {
                        val tags = c.getString(2).orEmpty().split(',').map { it.trim() }.filter { it.isNotEmpty() }
                        RecipeCategory.detect(c.getString(1).orEmpty(), tags)?.let { guesses += c.getLong(0) to it.name }
                    }
                }
                guesses.forEach { (id, name) ->
                    db.execSQL("UPDATE recipes SET category = ? WHERE id = ?", arrayOf<Any>(name, id))
                }
            }
        }

        /** Ninja Slushi: which program a slushi recipe runs on. */
        val MIGRATION_4_5 = object : Migration(4, 5) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE recipes ADD COLUMN slushiSetting TEXT")
                // Saved slushi recipes get a first guess, like new imports do.
                val guesses = mutableListOf<Pair<Long, String>>()
                db.query(
                    "SELECT r.id, r.title, r.tags, group_concat(i.raw, char(10)) FROM recipes r " +
                        "LEFT JOIN ingredients i ON i.recipeId = r.id WHERE r.category = 'NINJA_SLUSHI' GROUP BY r.id",
                ).use { c ->
                    while (c.moveToNext()) {
                        val tags = c.getString(2).orEmpty().split(',').map { it.trim() }.filter { it.isNotEmpty() }
                        val ingredients = c.getString(3).orEmpty().lines()
                        guesses += c.getLong(0) to NinjaSlushi.detectSetting(c.getString(1).orEmpty(), tags, ingredients).name
                    }
                }
                guesses.forEach { (id, name) ->
                    db.execSQL("UPDATE recipes SET slushiSetting = ? WHERE id = ?", arrayOf<Any>(name, id))
                }
            }
        }

        /** Groups within ingredients and steps, and a dated log of each time a recipe was made. */
        val MIGRATION_5_6 = object : Migration(5, 6) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE ingredients ADD COLUMN section TEXT")
                db.execSQL("ALTER TABLE steps ADD COLUMN section TEXT")
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `cook_log` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                        "`recipeId` INTEGER NOT NULL, `cookedAt` INTEGER NOT NULL, `rating` INTEGER, `note` TEXT NOT NULL, " +
                        "FOREIGN KEY(`recipeId`) REFERENCES `recipes`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE )",
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_cook_log_recipeId` ON `cook_log` (`recipeId`)")
                // The last time each recipe was made starts the log, so "last made" isn't lost.
                db.execSQL(
                    "INSERT INTO cook_log (recipeId, cookedAt, rating, note) " +
                        "SELECT id, lastCookedAt, NULL, '' FROM recipes WHERE lastCookedAt IS NOT NULL",
                )
            }
        }

        /** What imports used to drop: fuller nutrition, the yield as written, and the author's recipe notes. */
        val MIGRATION_6_7 = object : Migration(6, 7) {
            override fun migrate(db: SupportSQLiteDatabase) {
                for (column in listOf("saturatedFatGrams", "fiberGrams", "sugarGrams", "sodiumMg", "cholesterolMg")) {
                    db.execSQL("ALTER TABLE recipes ADD COLUMN $column REAL")
                }
                db.execSQL("ALTER TABLE recipes ADD COLUMN yieldText TEXT")
                db.execSQL("ALTER TABLE recipes ADD COLUMN sourceNotes TEXT")
            }
        }

        fun create(context: Context): MiseDatabase =
            Room.databaseBuilder(context, MiseDatabase::class.java, "mise.db")
                .addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5, MIGRATION_5_6, MIGRATION_6_7)
                .build()
    }
}
