package com.jmcomiccu.feature

import com.jmcomiccu.feature.detail.fullCoverUrl
import org.junit.Assert.assertEquals
import org.junit.Test

class CoverUrlTest {
    @Test
    fun cropSuffixIsRemovedFromAlbumCovers() {
        assertEquals("https://cdn.test/media/albums/12.jpg?v=1", fullCoverUrl("https://cdn.test/media/albums/12_3x4.jpg?v=1"))
        assertEquals("https://cdn.test/media/albums/cover.jpg", fullCoverUrl("https://cdn.test/media/albums/cover.jpg"))
        assertEquals("demo://cover/3", fullCoverUrl("demo://cover/3"))
    }
}
