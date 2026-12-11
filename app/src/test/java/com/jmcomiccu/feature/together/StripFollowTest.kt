package com.jmcomiccu.feature.together

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class StripFollowTest {
    @Test
    fun sharesAreMeasuredAtTheMiddleOfTheScreen() {
        assertEquals(0.5f, shareAbove(middle = 1000, offset = 0, size = 2000), 0f)
        assertEquals(0f, shareAbove(middle = 1000, offset = 1200, size = 2000), 0f)
        assertEquals(1f, shareAbove(middle = 1000, offset = -3000, size = 2000), 0f)
        assertEquals(0f, shareAbove(middle = 1000, offset = 0, size = 0), 0f)
    }

    @Test
    fun glidingCoversTheSameDistanceAtAnyFrameRate() {
        fun after(frames: Int, nanos: Long) = (1..frames).fold(1000f) { left, _ -> left * (1f - glideStep(nanos)) }

        assertEquals(after(15, 16_000_000), after(30, 8_000_000), 1f)
        assertTrue(after(30, 8_000_000) < 60f)
    }
}
