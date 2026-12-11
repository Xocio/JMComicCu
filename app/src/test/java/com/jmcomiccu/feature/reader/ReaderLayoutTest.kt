package com.jmcomiccu.feature.reader

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ReaderLayoutTest {
    @Test
    fun spreadsKeepTheFirstPageAlone() {
        assertEquals(listOf(listOf(0), listOf(1, 2), listOf(3, 4), listOf(5)), buildSpreads(6, spread = true))
        assertEquals(listOf(listOf(0), listOf(1), listOf(2)), buildSpreads(3, spread = false))
        assertTrue(buildSpreads(0, spread = true).isEmpty())
    }

    @Test
    fun spreadIndexFindsThePage() {
        val spreads = buildSpreads(6, spread = true)
        assertEquals(0, spreadIndexOf(spreads, 0))
        assertEquals(1, spreadIndexOf(spreads, 2))
        assertEquals(3, spreadIndexOf(spreads, 5))
        assertEquals(3, spreadIndexOf(spreads, 99))
    }

    @Test
    fun preloadStopsAtTheLastPage() {
        assertEquals(3..5, preloadRange(2, 10, 3))
        assertEquals(9..9, preloadRange(8, 10, 3))
        assertTrue(preloadRange(9, 10, 3).isEmpty())
        assertTrue(preloadRange(2, 10, 0).isEmpty())
    }

    @Test
    fun tapEdgesFollowTheReadingDirection() {
        assertEquals(TapAction.Previous, tapAction(10f, 100f, rightToLeft = false))
        assertEquals(TapAction.Next, tapAction(90f, 100f, rightToLeft = false))
        assertEquals(TapAction.Next, tapAction(10f, 100f, rightToLeft = true))
        assertEquals(TapAction.Previous, tapAction(90f, 100f, rightToLeft = true))
        assertEquals(TapAction.Toggle, tapAction(50f, 100f, rightToLeft = true))
    }

    @Test
    fun stripTapZonesSplitTheHeight() {
        assertEquals(TapAction.Previous, stripTapAction(10f, 100f))
        assertEquals(TapAction.Toggle, stripTapAction(50f, 100f))
        assertEquals(TapAction.Next, stripTapAction(90f, 100f))
        assertEquals(TapAction.Toggle, stripTapAction(10f, 0f))
    }

    @Test
    fun zoomedDecodeIsCapped() {
        assertEquals(1080, decodeWidth(1080, zoomed = false))
        assertEquals(2160, decodeWidth(1080, zoomed = true))
        assertEquals(4096, decodeWidth(2400, zoomed = true))
    }

    @Test
    fun edgeColorAveragesTheBorderAndIsOpaque() {
        assertEquals(0xFFFF0000.toInt(), edgeColor(40, 60) { _, _ -> 0x00FF0000 })
        val white = 0xFFFFFFFF.toInt()
        val black = 0xFF000000.toInt()
        assertEquals(0xFF454545.toInt(), edgeColor(100, 100) { _, y -> if (y == 0) white else black })
        assertEquals(black, edgeColor(0, 10) { _, _ -> white })
    }

    @Test
    fun lightColorsAreDetectedByLuminance() {
        assertTrue(isLightColor(0xFFFFFFFF.toInt()))
        assertTrue(isLightColor(0xFFF2E6C8.toInt()))
        assertFalse(isLightColor(0xFF000000.toInt()))
        assertFalse(isLightColor(0xFF808080.toInt()))
    }

    @Test
    fun statusLineSkipsAnUnknownBattery() {
        assertEquals("12:30  ·  80%  ·  3 / 20", statusLine("12:30", 80, "3 / 20"))
        assertEquals("12:30  ·  3 / 20", statusLine("12:30", null, "3 / 20"))
    }
}
