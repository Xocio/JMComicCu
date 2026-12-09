package com.jmcomiccu.feature.reader

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ReaderZoomTest {
    private val size = Size(1000f, 2000f)

    private fun screenOf(local: Offset, transform: ZoomTransform): Offset {
        val center = Offset(size.width / 2f, size.height / 2f)
        return (local - center) * transform.scale + center + transform.offset
    }

    @Test
    fun zoomKeepsTheFocusPointInPlace() {
        val focus = Offset(300f, 700f)
        val zoomed = zoomAround(ZoomTransform(), 2f, focus, size)

        assertEquals(2f, zoomed.scale, 0.001f)
        val moved = screenOf(focus, zoomed)
        assertEquals(focus.x, moved.x, 0.01f)
        assertEquals(focus.y, moved.y, 0.01f)
    }

    @Test
    fun zoomIsLimitedToTheRange() {
        assertEquals(MaxZoom, zoomAround(ZoomTransform(3f), 5f, Offset(500f, 1000f), size).scale, 0.001f)
        assertEquals(MinZoom, zoomAround(ZoomTransform(1.5f), 0.1f, Offset(500f, 1000f), size).scale, 0.001f)
    }

    @Test
    fun offsetStaysInsideTheContent() {
        val clamped = clampTransform(ZoomTransform(2f, Offset(5000f, -5000f)), size)

        assertEquals(500f, clamped.offset.x, 0.001f)
        assertEquals(-1000f, clamped.offset.y, 0.001f)
    }

    @Test
    fun fullWidthHasNoOffset() {
        val reset = zoomAround(ZoomTransform(2f, Offset(200f, 300f)), 0.5f, Offset(100f, 100f), size)

        assertEquals(Offset.Zero, reset.offset)
        assertFalse(reset.zoomed)
        assertTrue(ZoomTransform(1.5f).zoomed)
    }
}
