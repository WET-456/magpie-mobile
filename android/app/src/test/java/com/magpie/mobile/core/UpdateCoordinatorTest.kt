package com.magpie.mobile.core

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class UpdateCoordinatorTest {

    @Test
    fun coalescingToggleDispatcherCancelsRapidFlipOffAndRunsOnceOnSettledOn() = runTest {
        val dispatcher = CoalescingToggleDispatcher(scope = this, debounceMs = 350L)
        var runs = 0

        // Rapid ON -> OFF within debounce window never triggers background sync
        dispatcher.submit(enabled = true) { runs++ }
        advanceTimeBy(150L)
        dispatcher.submit(enabled = false) { runs++ }
        advanceUntilIdle()
        assertEquals(0, runs)

        // Rapid ON -> ON coalesces into a single sync after debounce settles
        dispatcher.submit(enabled = true) { runs++ }
        advanceTimeBy(200L)
        dispatcher.submit(enabled = true) { runs++ }
        advanceTimeBy(300L)
        assertEquals(0, runs)
        advanceTimeBy(60L)
        assertEquals(1, runs)
    }

    @Test
    fun semverComparisonHandlesVPrefixAndPrerelease() {
        assertTrue(UpdateCoordinator.isNewerVersion("v0.3.1", "0.3.0"))
        assertTrue(UpdateCoordinator.isNewerVersion("0.4.0", "0.3.9"))
        assertTrue(UpdateCoordinator.isNewerVersion("1.0.0", "0.99.99"))
        assertTrue(UpdateCoordinator.isNewerVersion("0.3.0", "0.3.0-beta.1"))
        assertFalse(UpdateCoordinator.isNewerVersion("0.3.0", "0.3.0"))
        assertFalse(UpdateCoordinator.isNewerVersion("0.2.9", "0.3.0"))
        assertFalse(UpdateCoordinator.isNewerVersion("0.3.0-rc.1", "0.3.0"))
    }

    @Test
    fun parsesGithubLatestReleaseWithFullApkAndSha256() {
        val payload = """
            {
              "tag_name": "v0.4.0",
              "name": "Magpie Mobile v0.4.0",
              "body": "New theme & auto-update",
              "html_url": "https://github.com/WET-456/magpie-mobile/releases/tag/v0.4.0",
              "published_at": "2026-12-31T12:00:00Z",
              "prerelease": false,
              "draft": false,
              "assets": [
                {
                  "name": "Magpie-Mobile-v0.4.0-release.apk",
                  "size": 280000000,
                  "browser_download_url": "https://example.com/Magpie-Mobile-v0.4.0-release.apk"
                },
                {
                  "name": "SHA256SUMS.txt",
                  "size": 100,
                  "browser_download_url": "https://example.com/SHA256SUMS.txt"
                }
              ]
            }
        """.trimIndent()

        val offer = UpdateCoordinator.parseLatestRelease(payload, "0.3.0")
        assertNotNull(offer)
        assertEquals("0.4.0", offer!!.version)
        assertEquals("Magpie-Mobile-v0.4.0-release.apk", offer.apkName)
        assertEquals("https://example.com/Magpie-Mobile-v0.4.0-release.apk", offer.apkUrl)
        assertEquals("https://example.com/SHA256SUMS.txt", offer.sha256Url)

        assertNull(UpdateCoordinator.parseLatestRelease(payload, "0.4.0"))
    }

    @Test
    fun parsesSha256SumsText() {
        val hash = "73ca1099bbf7c61a30dc0642a19ab628673f84d93ea3fb3b9fba98eb3c1b4e69"
        val text = "$hash  Magpie-Mobile-v0.4.0-release.apk\n"
        assertEquals(hash, UpdateCoordinator.parseSha256ForFile(text, "Magpie-Mobile-v0.4.0-release.apk"))
        assertNull(UpdateCoordinator.parseSha256ForFile(text, "other.apk"))
    }
}
