package app.mise

import android.app.Application
import app.mise.data.KitchenRepository
import app.mise.data.MiseDatabase
import app.mise.data.RecipeFiles
import app.mise.data.RecipeRepository
import app.mise.data.Settings
import app.mise.importer.RecipeImporter
import app.mise.importer.RecipeLinkImporter
import app.mise.importer.ScanTools
import app.mise.update.Updater
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader

/**
 * Holds the app-wide objects. Everything runs on the phone: no accounts, no AI service.
 * The only network use is fetching recipe pages the cook asks for and, in debug builds,
 * checking the private GitHub repo's release for a newer version of Simmer.
 */
class MiseApp : Application() {
    private val database by lazy { MiseDatabase.create(this) }

    val settings by lazy { Settings(this) }
    val scanTools by lazy { ScanTools(this) }

    val recipes by lazy { RecipeRepository(database.recipeDao(), scanTools) }
    val kitchen by lazy { KitchenRepository(database.kitchenDao(), database.recipeDao()) }
    val importer by lazy { RecipeImporter(RecipeLinkImporter(), scanTools) }
    val files by lazy { RecipeFiles(database.recipeDao(), database.kitchenDao(), recipes) }
    val updates by lazy { Updater(this, settings) }
    val rescanner by lazy { app.mise.data.RecipeRescanner(database.recipeDao(), importer::reread) }

    /** Set by MainActivity when something is shared in; consumed by the Add screen. */
    var pendingShare: SharedContent? = null

    override fun onCreate() {
        super.onCreate()
        PDFBoxResourceLoader.init(applicationContext)
    }
}
