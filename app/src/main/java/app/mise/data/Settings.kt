package app.mise.data

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import app.mise.BuildConfig
import app.mise.domain.NinjaSlushi
import app.mise.domain.RecipeStatus

/**
 * App settings, stored in private SharedPreferences and exposed as Compose state so
 * screens update when they change.
 */
class Settings(context: Context) {
    private val prefs = context.getSharedPreferences("mise_settings", Context.MODE_PRIVATE)
    private val secrets = context.getSharedPreferences(SECRETS_FILE, Context.MODE_PRIVATE)

    /** Show amounts in metric by default. */
    var metric: Boolean by mutableStateOf(prefs.getBoolean(KEY_METRIC, false))
        private set

    /** Read each step aloud in cook mode. */
    var readStepsAloud: Boolean by mutableStateOf(prefs.getBoolean(KEY_READ_ALOUD, false))
        private set

    init {
        // Left over from the home-PC update server, which is gone.
        if (prefs.contains(KEY_OLD_UPDATE_SERVER) || prefs.contains(KEY_OLD_UPDATE_FROM_GITHUB)) {
            prefs.edit().remove(KEY_OLD_UPDATE_SERVER).remove(KEY_OLD_UPDATE_FROM_GITHUB).apply()
        }
    }

    /** The GitHub repo ("owner/name") holding the updates release. */
    var githubRepo: String by mutableStateOf(prefs.getString(KEY_GITHUB_REPO, null) ?: BuildConfig.GITHUB_REPO)
        private set

    fun updateGithubRepo(value: String) {
        githubRepo = value.trim()
        prefs.edit().putString(KEY_GITHUB_REPO, githubRepo).apply()
    }

    /**
     * Read-only token for the private repo. Kept in its own file, which device backups leave
     * out (see res/xml/backup_rules.xml), so it never leaves this phone.
     */
    var githubToken: String by mutableStateOf(secrets.getString(KEY_GITHUB_TOKEN, null).orEmpty())
        private set

    fun updateGithubToken(value: String) {
        githubToken = value.trim()
        secrets.edit().putString(KEY_GITHUB_TOKEN, githubToken).apply()
    }

    /** Stars a recipe needs to count as a Keeper (3, 4 or 5). Lower ratings count as "made it". */
    var keeperStars: Int by mutableStateOf(prefs.getInt(KEY_KEEPER_STARS, RecipeStatus.DEFAULT_KEEPER_STARS))
        private set

    /** Finishing cook mode asks how it went. */
    var askAfterCooking: Boolean by mutableStateOf(prefs.getBoolean(KEY_ASK_AFTER_COOKING, true))
        private set

    /** Empty nights in the plan offer a recipe from the To try list. */
    var suggestToTry: Boolean by mutableStateOf(prefs.getBoolean(KEY_SUGGEST_TO_TRY, true))
        private set

    /** When the last backup file was saved; null if never. */
    var lastBackupAt: Long? by mutableStateOf(prefs.getLong(KEY_LAST_BACKUP, 0L).takeIf { it > 0 })
        private set

    /** The MIN and MAX fill lines on the cook's Ninja Slushi vessel, in fl oz. */
    var slushiMinOz: Int by mutableStateOf(prefs.getInt(KEY_SLUSHI_MIN, NinjaSlushi.DEFAULT_MIN_OZ))
        private set
    var slushiMaxOz: Int by mutableStateOf(prefs.getInt(KEY_SLUSHI_MAX, NinjaSlushi.DEFAULT_MAX_OZ))
        private set

    /** Keeps MIN below MAX: moving one past the other pushes it along. */
    fun updateSlushiLines(minOz: Int, maxOz: Int) {
        val min = minOz.coerceIn(4, 196)
        val max = maxOz.coerceIn(min + 4, 200)
        slushiMinOz = min
        slushiMaxOz = max
        prefs.edit().putInt(KEY_SLUSHI_MIN, min).putInt(KEY_SLUSHI_MAX, max).apply()
    }

    fun updateKeeperStars(value: Int) {
        keeperStars = value.coerceIn(3, 5)
        prefs.edit().putInt(KEY_KEEPER_STARS, keeperStars).apply()
    }

    fun updateAskAfterCooking(value: Boolean) {
        askAfterCooking = value
        prefs.edit().putBoolean(KEY_ASK_AFTER_COOKING, value).apply()
    }

    fun updateSuggestToTry(value: Boolean) {
        suggestToTry = value
        prefs.edit().putBoolean(KEY_SUGGEST_TO_TRY, value).apply()
    }

    fun markBackedUp(at: Long = System.currentTimeMillis()) {
        lastBackupAt = at
        prefs.edit().putLong(KEY_LAST_BACKUP, at).apply()
    }

    fun updateMetric(value: Boolean) {
        metric = value
        prefs.edit().putBoolean(KEY_METRIC, value).apply()
    }

    /** Light, dark, or the phone's setting. */
    var themeMode: app.mise.ui.theme.ThemeMode by mutableStateOf(app.mise.ui.theme.ThemeMode.fromStored(prefs.getString(KEY_THEME, null)))
        private set

    fun updateThemeMode(value: app.mise.ui.theme.ThemeMode) {
        themeMode = value
        prefs.edit().putString(KEY_THEME, value.name).apply()
    }

    fun updateReadStepsAloud(value: Boolean) {
        readStepsAloud = value
        prefs.edit().putBoolean(KEY_READ_ALOUD, value).apply()
    }

    private companion object {
        /** Must match the exclusions in res/xml/backup_rules.xml and data_extraction_rules.xml. */
        const val SECRETS_FILE = "mise_secrets"
        const val KEY_OLD_UPDATE_SERVER = "update_server"
        const val KEY_OLD_UPDATE_FROM_GITHUB = "update_from_github"
        const val KEY_GITHUB_REPO = "github_repo"
        const val KEY_GITHUB_TOKEN = "github_token"
        const val KEY_METRIC = "metric"
        const val KEY_READ_ALOUD = "read_steps_aloud"
        const val KEY_KEEPER_STARS = "keeper_stars"
        const val KEY_ASK_AFTER_COOKING = "ask_after_cooking"
        const val KEY_SUGGEST_TO_TRY = "suggest_to_try"
        const val KEY_LAST_BACKUP = "last_backup_at"
        const val KEY_SLUSHI_MIN = "slushi_min_oz"
        const val KEY_SLUSHI_MAX = "slushi_max_oz"
        const val KEY_THEME = "theme_mode"
    }
}
