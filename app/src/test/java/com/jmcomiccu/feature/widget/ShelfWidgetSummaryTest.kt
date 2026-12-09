package com.jmcomiccu.feature.widget

import com.jmcomiccu.data.shelf.Bookshelf
import com.jmcomiccu.data.shelf.ShelfAlbum
import org.junit.Assert.assertEquals
import org.junit.Test

class ShelfWidgetSummaryTest {
    @Test
    fun listsUpdatedAlbumsNewestFirst() {
        val shelf = Bookshelf(
            albums = listOf(
                ShelfAlbum("1", "A", "", chapterCount = 3, seenChapterCount = 1, updatedAt = 10),
                ShelfAlbum("2", "B", "", chapterCount = 2, seenChapterCount = 2),
                ShelfAlbum("3", "C", "", chapterCount = 5, seenChapterCount = 4, updatedAt = 30),
                ShelfAlbum("4", "D", "", chapterCount = 9, seenChapterCount = 1, updatedAt = 20),
            ),
            checkedAt = 99,
        )
        val summary = shelfWidgetSummary(shelf, limit = 2)
        assertEquals(3, summary.updated)
        assertEquals(4, summary.total)
        assertEquals(listOf("C" to 1, "D" to 8), summary.lines)
        assertEquals(99L, summary.checkedAt)
    }
}
