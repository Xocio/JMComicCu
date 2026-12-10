package com.jmcomiccu.data.backup

import com.jmcomiccu.comic.ComicChapter
import com.jmcomiccu.comic.ComicDetail
import com.jmcomiccu.comic.ComicPage
import com.jmcomiccu.comic.ComicSource
import com.jmcomiccu.comic.HomeSection
import com.jmcomiccu.comic.Outcome
import com.jmcomiccu.comic.ReaderChapter
import com.jmcomiccu.data.MemoryTextStore
import com.jmcomiccu.data.ReadingHistoryRepository
import com.jmcomiccu.data.ReadingRecord
import com.jmcomiccu.data.SettingsRepository
import com.jmcomiccu.data.SettingsStorage
import com.jmcomiccu.data.feed.TasteRepository
import com.jmcomiccu.data.feed.TasteState
import com.jmcomiccu.data.feed.Weighted
import com.jmcomiccu.data.shelf.BookshelfRepository
import com.jmcomiccu.data.stats.AlbumRef
import com.jmcomiccu.data.stats.ReadingTimeRepository
import java.time.ZoneOffset
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BackupManagerTest {
    private class Storage : SettingsStorage {
        var value: String? = null
        override fun read(): String? = value
        override fun write(value: String) {
            this.value = value
        }
    }

    private object NoSource : ComicSource {
        override suspend fun homeSections(): Outcome<List<HomeSection>> = Outcome.Ok(emptyList())
        override suspend fun sectionPage(section: HomeSection, page: Int) = Outcome.Ok(ComicPage(emptyList(), 0))
        override suspend fun browse(category: String, order: String, time: String, page: Int) = Outcome.Ok(ComicPage(emptyList(), 0))
        override suspend fun search(query: String, order: String, page: Int) = Outcome.Ok(ComicPage(emptyList(), 0))
        override suspend fun chapter(chapterId: String): Outcome<ReaderChapter> = Outcome.Err("unused")
        override suspend fun detail(albumId: String): Outcome<ComicDetail> = Outcome.Err("unused")
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)

    private inner class Device {
        val settings = SettingsRepository(Storage())
        val shelf = BookshelfRepository(NoSource, MemoryTextStore(), scope, clock = { 1_000L }, requestGapMillis = 0L)
        val history = ReadingHistoryRepository(MemoryTextStore(), clock = { 2_000L })
        val taste = TasteRepository(MemoryTextStore(), scope, Dispatchers.Unconfined)
        val readingTime = ReadingTimeRepository(MemoryTextStore(), clock = { 86_400_000L * 20_000 + 43_200_000L }, zone = { ZoneOffset.UTC })
        val backup = BackupManager(settings, shelf, history, taste, appVersion = "1.0", clock = { 3_000L }, readingTime = readingTime)
    }

    @Test
    fun readingTimeIsMergedOnRestore() {
        val source = Device()
        source.readingTime.add(AlbumRef("7", "T7", ""), millis = 25 * 60_000L, pages = 3)
        val text = source.backup.export()
        assertTrue(source.backup.preview(text)!!.hasReadingTime)

        val target = Device()
        val result = target.backup.restore(text)!!
        assertEquals(1, result.readingDaysAdded)
        assertEquals(25 * 60_000L, target.readingTime.log.value.albums.getValue("7").millis)
        assertTrue(target.readingTime.log.value.checkedIn(20_000L))

        assertEquals(0, target.backup.restore(text)!!.readingDaysAdded)
        assertEquals(25 * 60_000L, target.readingTime.log.value.day(20_000L).millis)
    }

    @After
    fun tearDown() {
        scope.cancel()
    }

    private fun detail(id: String) = ComicDetail(
        id = id,
        title = "T$id",
        authors = emptyList(),
        description = "",
        coverUrl = "",
        pageCount = null,
        views = null,
        likes = null,
        commentCount = null,
        tags = emptyList(),
        works = emptyList(),
        actors = emptyList(),
        chapters = listOf(ComicChapter("$id-1", 1, null)),
        related = emptyList(),
        favorite = false,
        liked = false,
    )

    @Test
    fun backupRestoresOnAnotherDeviceAndKeepsDeviceValues() {
        val source = Device()
        source.settings.update { it.copy(pureBlack = true, agreementVersion = 9, homeBackground = "content://a") }
        source.shelf.add(detail("1"))
        source.history.record(ReadingRecord(albumId = "1", title = "T1", coverUrl = "", chapterId = "1-1", page = 4))
        source.taste.restore(TasteState(weights = mapOf("tag:x" to Weighted(2.0, 10L))))
        val text = source.backup.export()

        val target = Device()
        target.settings.update { it.copy(agreementVersion = 1, homeBackground = "content://b") }
        val preview = target.backup.preview(text)
        assertNotNull(preview)
        assertEquals(3_000L, preview!!.createdAt)
        assertEquals(1, preview.shelfAlbums)
        assertEquals(1, preview.historyRecords)
        assertTrue(preview.hasSettings && preview.hasTaste)

        val result = target.backup.restore(text)!!
        assertEquals(1, result.shelfAdded)
        assertEquals(1, result.historyAdded)
        assertTrue(result.settingsRestored)
        assertTrue(target.settings.settings.value.pureBlack)
        assertEquals(1, target.settings.settings.value.agreementVersion)
        assertEquals("content://b", target.settings.settings.value.homeBackground)
        assertEquals(4, target.history.progress("1")?.page)
        assertEquals(2.0, target.taste.state.value.weights.getValue("tag:x").value, 0.0)
        assertFalse("agreementVersion" in text)
    }

    @Test
    fun foreignTextIsNotABackup() {
        val device = Device()
        assertNull(device.backup.preview("{\"albums\":[]}"))
        assertNull(device.backup.restore("not json"))
    }
}
