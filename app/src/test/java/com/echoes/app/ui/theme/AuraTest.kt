package com.echoes.app.ui.theme

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

class AuraTest {
    @Test
    fun auraBuckets_followRecordingLength() {
        assertEquals(AuraKind.MINT, auraForDuration(0))
        assertEquals(AuraKind.MINT, auraForDuration(59_999))
        assertEquals(AuraKind.BLUE, auraForDuration(60_000))
        assertEquals(AuraKind.BLUE, auraForDuration(299_999))
        assertEquals(AuraKind.VIOLET, auraForDuration(300_000))
        assertEquals(AuraKind.VIOLET, auraForDuration(899_999))
        assertEquals(AuraKind.ROSE, auraForDuration(900_000))
        assertEquals(AuraKind.ROSE, auraForDuration(1_799_999))
        assertEquals(AuraKind.EMBER, auraForDuration(1_800_000))
    }

    @Test
    fun auraStyles_haveDarkAndLightVariants() {
        val dark = auraStyle(AuraKind.VIOLET, dark = true)
        val light = auraStyle(AuraKind.VIOLET, dark = false)
        assertEquals(5, dark.stops.size)
        assertEquals(5, light.stops.size)
        assertNotEquals(dark.stops.first(), light.stops.first())
        assertNotEquals(dark.ink, light.ink)
    }
}
