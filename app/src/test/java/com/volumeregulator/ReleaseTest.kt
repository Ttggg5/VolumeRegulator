package com.volumeregulator

import com.volumeregulator.update.Release
import com.volumeregulator.update.Versions
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ReleaseTest {
    @Test fun comparesNumerically() {
        assertTrue(Versions.isNewer("0.10.0", "0.9.3"))
        assertTrue(Versions.isNewer("v0.6.0", "0.5.2"))
        assertFalse(Versions.isNewer("0.5.2", "0.5.2"))
        assertFalse(Versions.isNewer("0.5.1", "0.5.2"))
        assertTrue(Versions.isNewer("0.6", "0.5.9"))
    }

    @Test fun devBuildsAreOlderThanReleases() {
        assertTrue(Versions.isNewer("0.6.0", "0.6.0-dev.12"))
        assertTrue(Versions.isNewer("0.1.0", "0.0.0-dev.40"))
    }

    @Test fun parsesGitHubRelease() {
        val json = """
            {"tag_name":"v0.6.0","body":"Notes","html_url":"https://github.com/o/r/releases/tag/v0.6.0",
             "assets":[{"name":"notes.txt","browser_download_url":"x","size":1},
                       {"name":"VolumeRegulator-0.6.0.apk","browser_download_url":"https://example.com/a.apk","size":1234}]}
        """.trimIndent()
        val r = Release.fromGitHubJson(json)!!
        assertEquals("0.6.0", r.version)
        assertEquals("https://example.com/a.apk", r.apkUrl)
        assertEquals(1234L, r.apkSize)
        assertEquals("Notes", r.notes)
    }

    @Test fun releaseWithoutApkIsIgnored() {
        assertNull(Release.fromGitHubJson("""{"tag_name":"v1.0.0","assets":[]}"""))
    }
}
