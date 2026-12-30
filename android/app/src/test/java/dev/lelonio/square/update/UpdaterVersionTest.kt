package dev.lelonio.square.update

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class UpdaterVersionTest {
    private fun newer(candidate: String, installed: String) = Updater.isNewer(candidate, installed)

    @Test
    fun findsCompatibleAndroidUpdateAlongsideWindowsReleases() {
        fun release(tag: String, name: String, prerelease: Boolean = false, repo: String = Updater.REPO) =
            """{"tag_name":"$tag","draft":false,"prerelease":$prerelease,"assets":[
                {"name":"$name","size":100,"browser_download_url":"https://github.com/$repo/releases/download/$tag/$name"}
            ]}"""
        val feed = Json.parseToJsonElement(
            listOf(
                release("v6.1.0-pc.1", "Lume-Desktop-Windows-x64.exe"),
                release("v5.0.4", "Lume-5.0.4-arm64.apk", prerelease = true),
                release("v5.0.3", "Lume-5.0.3-armeabi-v7a.apk"),
                release("v5.0.2", "Lume-5.0.2-arm64.apk", repo = "Lelonio/Square"),
                release("v5.0.1", "Lume-5.0.1-arm64.apk"),
                release("v5.0.0", "Lume-5.0.0-arm64.apk"),
            ).joinToString(prefix = "[", postfix = "]")
        ).jsonArray

        val update = Updater.selectAndroidRelease(feed, listOf("arm64-v8a"))
        assertEquals("5.0.1", update?.version)
        assertEquals("5.0.3", Updater.selectAndroidRelease(feed, listOf("armeabi-v7a"))?.version)
    }

    @Test fun releaseIsNewerThanItsBeta() = assertTrue(newer("2.11.0", "2.11.0-beta1"))
    @Test fun betaIsOlderThanItsRelease() = assertFalse(newer("2.11.0-beta1", "2.11.0"))
    @Test fun laterBetaIsNewer() = assertTrue(newer("2.11.0-beta2", "2.11.0-beta1"))
    @Test fun betaTenAfterBetaNine() = assertTrue(newer("2.11.0-beta10", "2.11.0-beta9"))
    @Test fun sameVersionIsNotNewer() = assertFalse(newer("2.11.0", "2.11.0"))
    @Test fun nextPatchIsNewerThanBeta() = assertTrue(newer("2.11.1", "2.11.0-beta1"))
    @Test fun numericNotString() = assertTrue(newer("2.10.0", "2.9.4"))
    @Test fun olderReleaseIsNotNewer() = assertFalse(newer("2.10.4", "2.11.0-beta1"))
    @Test fun tagPrefixIgnored() = assertTrue(newer("v2.11.0", "2.11.0-beta1"))
}
