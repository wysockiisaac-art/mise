package app.mise.update

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.net.URL

class GitHubUpdatesTest {

    @Test
    fun `reads owner and name from what the cook typed or pasted`() {
        assertEquals("me/mise", GitHubUpdates.normalizeRepo(" me/mise "))
        assertEquals("me/mise", GitHubUpdates.normalizeRepo("https://github.com/me/mise"))
        assertEquals("me/mise", GitHubUpdates.normalizeRepo("github.com/me/mise.git"))
        assertEquals("me/mise", GitHubUpdates.normalizeRepo("https://www.github.com/me/mise/releases/tag/updates"))
        assertEquals("my-name/my.repo_2", GitHubUpdates.normalizeRepo("my-name/my.repo_2/"))
    }

    @Test
    fun `rejects what isn't a repo`() {
        assertEquals("", GitHubUpdates.normalizeRepo(""))
        assertEquals("", GitHubUpdates.normalizeRepo("mise"))
        assertEquals("", GitHubUpdates.normalizeRepo("me/mi se"))
    }

    @Test
    fun `sends the token only to GitHub's API over https`() {
        assertTrue(GitHubUpdates.wantsToken(URL("https://api.github.com/repos/me/mise/releases/assets/1")))
        assertFalse(GitHubUpdates.wantsToken(URL("https://objects.githubusercontent.com/github-production-release-asset/1")))
        assertFalse(GitHubUpdates.wantsToken(URL("http://api.github.com/repos/me/mise")))
        assertFalse(GitHubUpdates.wantsToken(URL("http://10.0.0.1:8080/mise.apk")))
    }

    private val release = """
        {"tag_name": "updates", "assets": [
          {"id": 11, "name": "version.json", "size": 80, "url": "https://api.github.com/repos/me/mise/releases/assets/11"},
          {"id": 12, "name": "mise-59184000.apk", "size": 72000000, "url": "https://api.github.com/repos/me/mise/releases/assets/12"}
        ]}
    """.trimIndent()

    @Test
    fun `lists the release's files`() {
        val assets = GitHubUpdates.parseAssets(release)
        assertEquals(setOf("version.json", "mise-59184000.apk"), assets.keys)
        assertEquals(72_000_000L, assets.getValue("mise-59184000.apk").size)
        assertEquals("https://api.github.com/repos/me/mise/releases/assets/11", assets.getValue("version.json").url)
        assertTrue(GitHubUpdates.parseAssets("""{"tag_name": "updates"}""").isEmpty())
    }

    @Test
    fun `points the apk at its asset`() {
        val json = """{"versionCode": 59184000, "versionName": "0.1.0 (Nov 18, 23:10)", "apk": "mise-59184000.apk"}"""
        val manifest = GitHubUpdates.parseManifest(json, GitHubUpdates.parseAssets(release))
        assertEquals(59184000L, manifest.versionCode)
        assertEquals("0.1.0 (Nov 18, 23:10)", manifest.versionName)
        assertEquals("https://api.github.com/repos/me/mise/releases/assets/12", manifest.apkUrl)
        assertEquals(72_000_000L, manifest.apkSize)
    }

    @Test
    fun `says so when the apk isn't in the release`() {
        val e = runCatching {
            GitHubUpdates.parseManifest("""{"versionCode": 7, "apk": "mise-7.apk"}""", GitHubUpdates.parseAssets(release))
        }.exceptionOrNull()
        assertTrue(e is UpdateProblem)
        assertTrue(e!!.message!!.contains("mise-7.apk"))
    }

    @Test
    fun `size is unknown when missing`() {
        val assets = GitHubUpdates.parseAssets("""{"assets": [{"name": "a", "url": "u"}]}""")
        assertNull(assets.getValue("a").size)
    }
}
