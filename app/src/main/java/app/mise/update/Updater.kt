package app.mise.update

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.FileProvider
import app.mise.BuildConfig
import app.mise.data.Settings
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import kotlin.coroutines.cancellation.CancellationException
import android.provider.Settings as AndroidSettings

sealed interface UpdateState {
    data object Idle : UpdateState
    data object Checking : UpdateState
    data object UpToDate : UpdateState
    data class Available(val update: UpdateManifest) : UpdateState
    /** [progress] is 0..1, or null when the size isn't known. */
    data class Downloading(val update: UpdateManifest, val progress: Float?) : UpdateState
    /** Android's installer was opened; shown again if the cook backed out of it. */
    data class ReadyToInstall(val update: UpdateManifest, val file: File) : UpdateState
    /** Waiting for the cook to allow Simmer to install apps. */
    data class NeedsPermission(val update: UpdateManifest, val file: File) : UpdateState
    data class Failed(val message: String) : UpdateState
}

/** Where new versions come from, as set in Settings. */
private sealed interface UpdateSource {
    /** The "updates" release of a private GitHub repo, read with the cook's token. */
    data class GitHub(val repo: String, val token: String) : UpdateSource
    /** Settings are missing something; [message] says what. */
    data class NotReady(val message: String) : UpdateSource
}

/** An HTTP answer other than 200, kept so failures can say what went wrong. */
private class HttpStatusException(val code: Int) : IOException("HTTP $code")

/** A failure whose message is written for the cook and shown as it is. */
internal class UpdateProblem(message: String) : IOException(message)

/**
 * Updates Simmer from the private GitHub repo's "updates" release: reads its
 * version.json, downloads the APK when it's newer, and hands it to Android's installer,
 * which installs it over this one and keeps the recipes. Debug builds only.
 */
class Updater(context: Context, private val settings: Settings) {
    private val app = context.applicationContext
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var job: Job? = null

    val enabled: Boolean get() = BuildConfig.SELF_UPDATE

    var state: UpdateState by mutableStateOf(UpdateState.Idle)
        private set

    /** Whether to show the "new version" dialog. Set when the launch check finds one. */
    var prompt: Boolean by mutableStateOf(false)
        private set

    private val busy: Boolean
        get() = job?.isActive == true

    private val updatesDir: File get() = File(app.cacheDir, "updates")

    /** Quietly looks for an update when the app opens; says nothing when GitHub isn't reachable. */
    fun checkOnLaunch() {
        if (!enabled) return
        scope.launch(Dispatchers.IO) { updatesDir.deleteRecursively() } // leftovers from the last update
        if (source() !is UpdateSource.NotReady) check(quiet = true)
    }

    fun check(quiet: Boolean = false) {
        if (!enabled || busy) return
        val source = source()
        if (source is UpdateSource.NotReady) {
            if (!quiet) state = UpdateState.Failed(source.message)
            return
        }
        job = scope.launch {
            if (!quiet) state = UpdateState.Checking
            state = try {
                val update = withContext(Dispatchers.IO) { fetchManifest(source) }
                if (update.versionCode > BuildConfig.VERSION_CODE) {
                    if (quiet) prompt = true
                    UpdateState.Available(update)
                } else {
                    UpdateState.UpToDate
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (quiet) UpdateState.Idle else UpdateState.Failed(checkFailure(source, e))
            }
        }
    }

    /** The repo or token was edited in Settings: forget what the old ones said. */
    fun sourceChanged() {
        if (busy) return
        if (state !is UpdateState.Idle) state = UpdateState.Idle
    }

    /** The main button: download, install, or retry the install, depending on where things are. */
    fun proceed() {
        when (val s = state) {
            is UpdateState.Available -> download(s.update)
            is UpdateState.ReadyToInstall -> install(s.update, s.file)
            is UpdateState.NeedsPermission -> install(s.update, s.file)
            else -> check()
        }
    }

    fun cancelDownload() {
        val s = state as? UpdateState.Downloading ?: return
        job?.cancel()
        state = UpdateState.Available(s.update)
    }

    fun dismissPrompt() {
        prompt = false
    }

    /** Back from Android's "install unknown apps" screen: carry on if it was allowed. */
    fun onResume() {
        val s = state as? UpdateState.NeedsPermission ?: return
        if (app.packageManager.canRequestPackageInstalls()) install(s.update, s.file)
    }

    /** Where to look, from Settings. */
    private fun source(): UpdateSource {
        val repo = GitHubUpdates.normalizeRepo(settings.githubRepo)
        return when {
            repo.isEmpty() -> UpdateSource.NotReady("Enter the GitHub repo as owner/name.")
            settings.githubToken.isBlank() -> UpdateSource.NotReady("Paste a GitHub token that can read $repo first.")
            else -> UpdateSource.GitHub(repo, settings.githubToken)
        }
    }

    private fun checkFailure(source: UpdateSource, e: Exception): String {
        if (e is UpdateProblem) return e.message.orEmpty()
        val repo = (source as? UpdateSource.GitHub)?.repo ?: settings.githubRepo
        return when (val code = (e as? HttpStatusException)?.code) {
            null -> "Couldn't reach GitHub. Check that this phone is online."
            401 -> "GitHub didn't accept the token. It may have expired: make a new one and paste it in."
            403 -> "GitHub turned the request down (HTTP 403). Check the token's permissions, or try again in an hour."
            404 -> "Couldn't find the \"${GitHubUpdates.TAG}\" release in $repo. Check the repo name, and that " +
                "the token can read its contents."
            else -> "GitHub had a problem (HTTP $code). Try again in a bit."
        }
    }

    private fun download(update: UpdateManifest) {
        if (busy) return
        job = scope.launch {
            state = UpdateState.Downloading(update, 0f)
            try {
                val file = withContext(Dispatchers.IO) {
                    downloadApk(update) { progress -> state = UpdateState.Downloading(update, progress) }
                        .also(::checkApk)
                }
                install(update, file)
            } catch (e: CancellationException) {
                throw e
            } catch (e: HttpStatusException) {
                state = UpdateState.Failed("Couldn't download the app (HTTP ${e.code}). Try again.")
            } catch (e: Exception) {
                state = UpdateState.Failed(e.message ?: "The download didn't finish. Try again.")
            }
        }
    }

    private fun install(update: UpdateManifest, file: File) {
        if (!app.packageManager.canRequestPackageInstalls()) {
            state = UpdateState.NeedsPermission(update, file)
            app.startActivity(
                Intent(AndroidSettings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${app.packageName}"))
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            )
            return
        }
        state = UpdateState.ReadyToInstall(update, file)
        val uri = FileProvider.getUriForFile(app, "${app.packageName}.files", file)
        app.startActivity(
            Intent(Intent.ACTION_VIEW)
                .setDataAndType(uri, "application/vnd.android.package-archive")
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK),
        )
    }

    private fun fetchManifest(source: UpdateSource): UpdateManifest = when (source) {
        is UpdateSource.GitHub -> {
            val release = readText(GitHubUpdates.releaseUrl(source.repo), source.token, ACCEPT_JSON)
            val assets = GitHubUpdates.parseAssets(release)
            val version = assets[GitHubUpdates.VERSION_FILE]
                ?: throw UpdateProblem("The updates release has no ${GitHubUpdates.VERSION_FILE} yet. Publish a build first.")
            GitHubUpdates.parseManifest(readText(version.url, source.token, ACCEPT_FILE), assets)
        }
        is UpdateSource.NotReady -> throw UpdateProblem(source.message)
    }

    private fun readText(url: String, token: String? = null, accept: String? = null): String {
        val connection = request(url, token, accept, connectMs = 5_000, readMs = 10_000)
        try {
            return connection.inputStream.bufferedReader().use { it.readText() }
        } finally {
            connection.disconnect()
        }
    }

    private suspend fun downloadApk(update: UpdateManifest, onProgress: suspend (Float?) -> Unit): File {
        val dir = updatesDir.apply { deleteRecursively(); mkdirs() }
        val part = File(dir, "mise-update.apk.part")
        // The token only goes to GitHub's API (see request), never to the file host it redirects to.
        val token = settings.githubToken.ifBlank { null }
        val connection = request(update.apkUrl, token, ACCEPT_FILE, connectMs = 5_000, readMs = 20_000)
        try {
            val total = connection.contentLengthLong.takeIf { it > 0 } ?: update.apkSize
            var done = 0L
            var lastPercent = -1
            connection.inputStream.use { input ->
                part.outputStream().use { output ->
                    val buffer = ByteArray(64 * 1024)
                    while (true) {
                        val read = input.read(buffer)
                        if (read < 0) break
                        output.write(buffer, 0, read)
                        done += read
                        val percent = total?.let { (done * 100 / it).toInt() } ?: -1
                        if (percent != lastPercent) {
                            lastPercent = percent
                            withContext(Dispatchers.Main) { onProgress(total?.let { done.toFloat() / it }) }
                        }
                        kotlin.coroutines.coroutineContext.ensureActive()
                    }
                }
            }
            if (total != null && done != total) throw IOException("The download was cut off. Try again.")
        } finally {
            connection.disconnect()
        }
        val apk = File(dir, "mise-update.apk")
        if (!part.renameTo(apk)) throw IOException("Couldn't save the update.")
        return apk
    }

    /** Catches a wrong or broken file before Android's installer shows a vaguer error. */
    private fun checkApk(file: File) {
        @Suppress("DEPRECATION")
        val info = app.packageManager.getPackageArchiveInfo(file.path, 0)
            ?: error("The downloaded file isn't a working app. Try again.")
        check(info.packageName == app.packageName) { "The download was a different app (${info.packageName})." }
    }

    /**
     * Opens [url] and returns the connection once it answers 200. Redirects are followed here
     * rather than by HttpURLConnection, so the token is sent to GitHub's API and never to the
     * file host a release download redirects to.
     */
    private fun request(url: String, token: String?, accept: String?, connectMs: Int, readMs: Int): HttpURLConnection {
        var current = URL(url)
        repeat(MAX_REDIRECTS + 1) {
            val connection = (current.openConnection() as HttpURLConnection).apply {
                connectTimeout = connectMs
                readTimeout = readMs
                useCaches = false
                instanceFollowRedirects = false
                setRequestProperty("Cache-Control", "no-cache")
                if (accept != null) setRequestProperty("Accept", accept)
                if (token != null && GitHubUpdates.wantsToken(current)) {
                    setRequestProperty("Authorization", "Bearer $token")
                    setRequestProperty("X-GitHub-Api-Version", "2022-11-28")
                }
            }
            val code = connection.responseCode
            if (code in REDIRECT_CODES) {
                val location = connection.getHeaderField("Location")
                connection.disconnect()
                current = URL(current, location ?: throw IOException("A redirect didn't say where to."))
            } else if (code != HttpURLConnection.HTTP_OK) {
                connection.disconnect()
                throw HttpStatusException(code)
            } else {
                return connection
            }
        }
        throw IOException("Too many redirects.")
    }

    private companion object {
        const val MAX_REDIRECTS = 5
        val REDIRECT_CODES = setOf(301, 302, 303, 307, 308)
        const val ACCEPT_JSON = "application/vnd.github+json"
        const val ACCEPT_FILE = "application/octet-stream"
    }
}
