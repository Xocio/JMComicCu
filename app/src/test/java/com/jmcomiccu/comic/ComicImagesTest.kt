package com.jmcomiccu.comic

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ComicImagesTest {
    @Test
    fun segmentsCoverTheWholeImageWithoutOverlap() {
        val height = 1003
        val rects = segmentRects(height, 10)

        assertEquals(10, rects.size)
        assertEquals(0, rects.first().targetTop)
        assertEquals(height, rects.last().targetBottom)
        rects.zipWithNext().forEach { (a, b) -> assertEquals(a.targetBottom, b.targetTop) }
        rects.forEach { assertEquals(it.sourceBottom - it.sourceTop, it.targetBottom - it.targetTop) }
        assertEquals(height, rects.sumOf { it.sourceBottom - it.sourceTop })
    }

    @Test
    fun singleSegmentNeedsNoRestore() {
        assertTrue(segmentRects(1000, 1).isEmpty())
        assertTrue(segmentRects(0, 10).isEmpty())
    }

    @Test
    fun sampleSizeNeverDecodesNarrowerThanTarget() {
        assertEquals(1, sampleSize(1080, 1080))
        assertEquals(2, sampleSize(2400, 1080))
        assertEquals(4, sampleSize(5000, 1080))
        assertEquals(1, sampleSize(0, 1080))
    }

    @Test
    fun scrambledSampleSizeKeepsSegmentBoundariesAligned() {
        assertEquals(2, scrambledSampleSize(2400, 4000, 1080, 10))
        assertEquals(1, scrambledSampleSize(2400, 4011, 1080, 4))
        assertEquals(4, scrambledSampleSize(5000, 8000, 1080, 1))
    }
}
