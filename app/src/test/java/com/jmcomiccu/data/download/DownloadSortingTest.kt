package com.jmcomiccu.data.download

import com.jmcomiccu.data.ReadingRecord
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DownloadSortingTest {
    private fun album(id: String, title: String, added: Long, updated: Long, vararg chapters: ChapterDownload) =
        AlbumDownload(albumId = id, title = title, coverUrl = "", addedAt = added, updatedAt = updated, chapters = chapters.toList())

    private fun done(id: String, number: Int) = ChapterDownload(id, number, status = DownloadStatus.Done, total = 10, done = 10)

    @Test
    fun sortsByEachOrder() {
        val albums = listOf(
            album("a", "beta", added = 1, updated = 9),
            album("b", "Alpha", added = 3, updated = 3),
            album("c", "gamma", added = 2, updated = 2),
        )
        val sizes = mapOf("a" to 10L, "b" to 30L, "c" to 20L)
        assertEquals(listOf("a", "b", "c"), sortDownloads(albums, DownloadSort.Recent, sizes).map { it.albumId })
        assertEquals(listOf("b", "c", "a"), sortDownloads(albums, DownloadSort.Added, sizes).map { it.albumId })
        assertEquals(listOf("b", "c", "a"), sortDownloads(albums, DownloadSort.Size, sizes).map { it.albumId })
        assertEquals(listOf("b", "a", "c"), sortDownloads(albums, DownloadSort.Title, sizes).map { it.albumId })
    }

    @Test
    fun finishedNeedsTheLastPageOfTheLastChapterAndAFullDownload() {
        val album = album("a", "t", 0, 0, done("c1", 1), done("c2", 2))
        val record = ReadingRecord(albumId = "a", title = "t", coverUrl = "", chapterId = "c2", page = 9, pageCount = 10)
        assertTrue(isReadToEnd(album, record))
        assertFalse(isReadToEnd(album, record.copy(page = 5)))
        assertFalse(isReadToEnd(album, record.copy(chapterId = "c1")))
        assertFalse(isReadToEnd(album, record.copy(pageCount = 0)))
        assertFalse(isReadToEnd(album, null))
        val partial = album.copy(chapters = listOf(done("c1", 1), ChapterDownload("c2", 2, status = DownloadStatus.Paused)))
        assertFalse(isReadToEnd(partial, record))
    }
}
