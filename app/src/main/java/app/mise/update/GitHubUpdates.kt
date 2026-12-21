package app.mise.update

import org.json.JSONObject
import java.net.URL

/**
 * Reading Simmer's updates from the "updates" release of a private GitHub repo
 * (publish-github-update.ps1 fills it). Private release files can't be fetched from their
 * github.com links, so everything goes through the API with the token, asset by asset.
 */
object GitHubUpdates {
    /** The one release that always holds the newest build. */
    const val TAG = "updates"
    const val VERSION_FILE = "version.json"
    private const val API_HOST = "api.github.com"

    /** A file attached to the release. [url] is its API address, which needs the token. */
    data class Asset(val name: String, val url: String, val size: Long?)

    /**
     * "owner/name" from that, or from a pasted github.com link. Blank or unrecognized gives "".
     */
    fun normalizeRepo(input: String): String {
        val path = input.trim()
            .substringAfter("://")
            .removePrefix("www.")
            .removePrefix("github.com/")
        val parts = path.split('/').filter { it.isNotEmpty() }
        if (parts.size < 2) return ""
        val owner = parts[0]
        val name = parts[1].removeSuffix(".git")
        val ok = Regex("[A-Za-z0-9-]+").matches(owner) && Regex("[A-Za-z0-9._-]+").matches(name)
        return if (ok) "$owner/$name" else ""
    }

    fun releaseUrl(repo: String): String = "https://$API_HOST/repos/$repo/releases/tags/$TAG"

    /** Only GitHub's own API gets the token; the file hosts it redirects to never see it. */
    fun wantsToken(url: URL): Boolean = url.protocol == "https" && url.host.equals(API_HOST, ignoreCase = true)

    /** The release's files by name, from the API's release JSON. */
    fun parseAssets(releaseJson: String): Map<String, Asset> {
        val assets = JSONObject(releaseJson).optJSONArray("assets") ?: return emptyMap()
        return (0 until assets.length()).map { assets.getJSONObject(it) }.associate { a ->
            val name = a.getString("name")
            name to Asset(name, a.getString("url"), a.optLong("size", -1).takeIf { it > 0 })
        }
    }

    /** Reads the release's version.json, pointing the APK at its asset. */
    fun parseManifest(versionJson: String, assets: Map<String, Asset>): UpdateManifest {
        val obj = JSONObject(versionJson)
        val code = obj.getLong("versionCode")
        val apkName = obj.optString("apk").ifBlank { "mise.apk" }
        val apk = assets[apkName] ?: throw UpdateProblem("The updates release is missing $apkName. Publish it again.")
        return UpdateManifest(
            versionCode = code,
            versionName = obj.optString("versionName").ifBlank { code.toString() },
            apkUrl = apk.url,
            apkSize = apk.size,
        )
    }
}
