package io.github.quietflow.update

import org.junit.Assert.assertFalse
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
}
