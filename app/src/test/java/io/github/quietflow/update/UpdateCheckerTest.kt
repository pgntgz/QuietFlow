package io.github.quietflow.update

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class UpdateCheckerTest {

    @Test
    fun `detects newer patch minor and major versions`() {
        assertTrue(UpdateChecker.isRemoteNewer("v0.1.1", "0.1.0"))
        assertTrue(UpdateChecker.isRemoteNewer("0.2.0", "0.1.9"))
        assertTrue(UpdateChecker.isRemoteNewer("V1.0.0", "0.9.9"))
        assertTrue(UpdateChecker.isRemoteNewer("v0.10.0", "0.2.0"))
        assertTrue(UpdateChecker.isRemoteNewer("2-v0.1.2", "0.1.1"))
    }

    @Test
    fun `returns false for same or older versions`() {
        assertFalse(UpdateChecker.isRemoteNewer("v0.1.1", "0.1.1"))
        assertFalse(UpdateChecker.isRemoteNewer("0.1.0", "0.1.1"))
        assertFalse(UpdateChecker.isRemoteNewer("v0.1", "0.1.0"))
        assertFalse(UpdateChecker.isRemoteNewer("v0.1.1-rc1", "0.1.1"))
    }

    @Test
    fun `ignores malformed tags safely`() {
        assertFalse(UpdateChecker.isRemoteNewer("", "0.1.1"))
        assertFalse(UpdateChecker.isRemoteNewer("nightly", "0.1.1"))
        assertFalse(UpdateChecker.isRemoteNewer("release-latest", "0.1.1"))
    }

    @Test
    fun `extracts tag from github redirect location`() {
        assertEquals(
            "v0.1.2",
            UpdateChecker.extractTagFromRedirectUrl("https://github.com/pgntgz/QuietFlow/releases/tag/v0.1.2"),
        )
        assertEquals(
            "v0.1.1",
            UpdateChecker.extractTagFromRedirectUrl("/pgntgz/QuietFlow/releases/tag/v0.1.1?foo=bar"),
        )
    }

    @Test
    fun `parses github atom feed entry cleanly`() {
        val sampleXml = """
            <?xml version="1.0" encoding="UTF-8"?>
            <feed xmlns="http://www.w3.org/2005/Atom">
              <entry>
                <id>tag:github.com,2008:Repository/1482407397/v0.1.2</id>
                <link rel="alternate" type="text/html" href="https://github.com/pgntgz/QuietFlow/releases/tag/v0.1.2"/>
                <title>QuietFlow v0.1.2</title>
                <content type="html">&lt;ul&gt;&lt;li&gt;修复更新检测&lt;/li&gt;&lt;li&gt;支持波浪进度条&lt;/li&gt;&lt;/ul&gt;</content>
              </entry>
            </feed>
        """.trimIndent()

        val parsed = UpdateChecker.parseAtomFeed(sampleXml, localVersionName = "0.1.1")
        assertNotNull(parsed)
        assertEquals("v0.1.2", parsed!!.tagName)
        assertEquals("0.1.2", parsed.remoteVersionName)
        assertTrue(parsed.hasUpdate)
        assertEquals("https://github.com/pgntgz/QuietFlow/releases/tag/v0.1.2", parsed.htmlUrl)
        assertEquals(
            "https://github.com/pgntgz/QuietFlow/releases/download/v0.1.2/QuietFlow-v0.1.2.apk",
            parsed.apkDownloadUrl,
        )
        assertTrue(parsed.releaseNotes.contains("修复更新检测"))
    }
}
