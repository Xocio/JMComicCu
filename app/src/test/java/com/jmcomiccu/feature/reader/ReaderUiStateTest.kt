package com.jmcomiccu.feature.reader

import com.jmcomiccu.comic.ComicChapter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ReaderUiStateTest {
    private val chapters = listOf(
        ComicChapter("1", 1, "A"),
        ComicChapter("2", 2, null),
        ComicChapter("3", 3, "C"),
    )

    @Test
    fun neighboursFollowTheChapterOrder() {
        val middle = ReaderUiState(chapters = chapters, chapterId = "2")
        assertEquals("1", middle.previous?.id)
        assertEquals("3", middle.next?.id)
        assertEquals(2, middle.chapter?.number)
        assertEquals(1, middle.chapterIndex)
    }

    @Test
    fun edgesHaveNoNeighbour() {
        assertNull(ReaderUiState(chapters = chapters, chapterId = "1").previous)
        assertNull(ReaderUiState(chapters = chapters, chapterId = "3").next)
    }

    @Test
    fun unknownChapterOrSingleChapterHasNoNavigation() {
        val unknown = ReaderUiState(chapters = chapters, chapterId = "9")
        assertNull(unknown.previous)
        assertNull(unknown.next)
        assertNull(ReaderUiState(chapters = listOf(ComicChapter("1", 1, "A")), chapterId = "1").chapter)
    }
}
