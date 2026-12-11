package com.echoes.app.core.update

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class UpdateCheckerTest {
    @Test
    fun newerVersionDetected() {
        assertTrue(isNewer("1.2.0", "1.1.0"))
        assertTrue(isNewer("1.10.0", "1.9.9"))
        assertTrue(isNewer("2.0", "1.9.9"))
    }

    @Test
    fun sameOrOlderVersionIgnored() {
        assertFalse(isNewer("1.1.0", "1.1.0"))
        assertFalse(isNewer("1.0.9", "1.1.0"))
        assertFalse(isNewer("1.2.0-beta", "1.2.0"))
    }
}
