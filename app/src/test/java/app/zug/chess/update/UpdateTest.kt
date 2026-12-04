package app.zug.chess.update

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class UpdateTest {
    private fun v(s: String) = SemVer.parseOrNull(s)!!

    @Test fun parsesVersions() {
        assertEquals(SemVer(1, 2, 3), v("v1.2.3"))
        assertEquals(SemVer(0, 1, 0, "dev"), v("0.1.0-dev"))
        assertNull(SemVer.parseOrNull("1.2"))
        assertNull(SemVer.parseOrNull("latest"))
    }

    @Test fun comparesNumerically() {
        assertTrue(SemVer.isNewer(v("1.10.0"), v("1.9.9")))
        assertTrue(SemVer.isNewer(v("2.0.0"), v("1.99.99")))
        assertTrue(SemVer.isNewer(v("1.0.1"), v("1.0.0")))
        assertFalse(SemVer.isNewer(v("1.0.0"), v("1.0.0")))
        assertFalse(SemVer.isNewer(v("1.0.0"), v("1.0.1")))
    }

    @Test fun devIsOlderThanAnyRelease() {
        assertTrue(SemVer.isNewer(v("0.1.0"), v("0.1.0-dev")))
        assertTrue(SemVer.isNewer(v("0.0.1"), v("0.1.0-dev")))
        assertFalse(SemVer.isNewer(v("0.1.0-dev"), v("0.1.0")))
        assertFalse(SemVer.isNewer(v("0.1.0-dev"), v("0.1.0-dev")))
    }

    @Test fun preReleaseBelowRelease() {
        assertTrue(SemVer.isNewer(v("1.2.0"), v("1.2.0-rc1")))
        assertFalse(SemVer.isNewer(v("1.2.0-rc1"), v("1.2.0")))
    }

    private val releaseJson = """
        {
          "tag_name": "v1.4.0",
          "name": "Zug 1.4.0",
          "body": "## Changes\n- **New** lesson\n* Fix `bug`",
          "assets": [
            {"name": "notes.txt", "browser_download_url": "https://x/notes.txt", "size": 5},
            {"name": "zug-1.4.0.apk", "browser_download_url": "https://x/zug-1.4.0.apk", "size": 12345, "id": 9}
          ]
        }
    """.trimIndent()

    @Test fun parsesReleaseJson() {
        val info = ReleaseParser.parse(releaseJson)!!
        assertEquals(SemVer(1, 4, 0), info.version)
        assertEquals("https://x/zug-1.4.0.apk", info.apkUrl)
        assertEquals(12345L, info.apkSize)
        assertEquals("zug-1.4.0.apk", info.apkFileName)
    }

    @Test fun selectsOnlyZugApkAsset() {
        val json = """{"tag_name":"v1.0.0","assets":[
            {"name":"other.apk","browser_download_url":"https://x/other.apk","size":1},
            {"name":"zug-1.0.0.apk.sha256","browser_download_url":"https://x/s","size":1},
            {"name":"zug-1.0.0.apk","browser_download_url":"https://x/a","size":2}]}"""
        assertEquals("https://x/a", ReleaseParser.parse(json)!!.apkUrl)
    }

    @Test fun rejectsBadReleases() {
        assertNull(ReleaseParser.parse("not json"))
        assertNull(ReleaseParser.parse("""{"tag_name":"v1.0.0","assets":[]}"""))
        assertNull(ReleaseParser.parse("""{"tag_name":"nightly","assets":[{"name":"zug-x.apk","browser_download_url":"u"}]}"""))
        assertNotNull(ReleaseParser.parse("""{"tag_name":"v1.0.0","body":null,"assets":[{"name":"zug-1.0.0.apk","browser_download_url":"u"}]}"""))
    }

    @Test fun rendersMarkdownBulletsAsPlainLines() {
        val text = ReleaseParser.toPlainText("## Changes\n- **New** lesson\n* Fix `bug`\nplain")
        assertEquals("Changes\n• New lesson\n• Fix bug\nplain", text)
    }

    @Test fun throttlesAutoChecks() {
        val h = 60L * 60 * 1000
        assertTrue(UpdateRepository.shouldAutoCheck(null, 1000))
        assertFalse(UpdateRepository.shouldAutoCheck(0, 5 * h))
        assertTrue(UpdateRepository.shouldAutoCheck(0, 6 * h))
    }
}
