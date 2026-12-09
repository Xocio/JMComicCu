package com.jmcomiccu.data.shelf

import com.jmcomiccu.comic.ComicChapter
import com.jmcomiccu.comic.ComicDetail
import com.jmcomiccu.comic.ComicPage
import com.jmcomiccu.comic.ComicSource
import com.jmcomiccu.comic.HomeSection
import com.jmcomiccu.comic.Outcome
import com.jmcomiccu.comic.ReaderChapter
import com.jmcomiccu.data.MemoryTextStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BookshelfRepositoryTest {
    private class FakeSource : ComicSource {
        val chapters = mutableMapOf("1" to 3, "2" to 1)
        val failing = mutableSetOf<String>()

        override suspend fun homeSections(): Outcome<List<HomeSection>> = Outcome.Ok(emptyList())
        override suspend fun sectionPage(section: HomeSection, page: Int) = Outcome.Ok(ComicPage(emptyList(), 0))
        override suspend fun browse(category: String, order: String, time: String, page: Int) = Outcome.Ok(ComicPage(emptyList(), 0))
        override suspend fun search(query: String, order: String, page: Int) = Outcome.Ok(ComicPage(emptyList(), 0))
        override suspend fun chapter(chapterId: String): Outcome<ReaderChapter> = Outcome.Err("unused")

        override suspend fun detail(albumId: String): Outcome<ComicDetail> =
            if (albumId in failing) Outcome.Err("offline") else Outcome.Ok(detailOf(albumId, chapters.getValue(albumId)))
    }

    private val source = FakeSource()
    private val store = MemoryTextStore()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var now = 1_000L
    private val repository = BookshelfRepository(source, store, scope, clock = { now }, requestGapMillis = 0L)

    @After
    fun tearDown() {
        scope.cancel()
    }

    private fun awaitCheck() = runBlocking {
        withTimeout(5_000) { repository.check.first { !it.running && it.total > 0 } }
    }

    @Test
    fun findsNewChaptersAndClearsThemWhenOpened() {
        repository.add(detailOf("1", 3))
        repository.add(detailOf("2", 1))
        source.chapters["1"] = 5

        repository.checkUpdates()
        val check = awaitCheck()

        assertEquals(1, check.found)
        val album = repository.shelf.value.album("1")!!
        assertEquals(2, album.newChapters)
        assertEquals(1, repository.shelf.value.updateCount)
        assertEquals("1", repository.shelf.value.albumsIn(null).first().albumId)

        repository.seen(detailOf("1", 5))
        assertEquals(0, repository.shelf.value.album("1")!!.newChapters)
    }

    @Test
    fun failedAlbumsAreCountedAndKept() {
        repository.add(detailOf("1", 3))
        source.failing += "1"

        repository.checkUpdates()
        val check = awaitCheck()

        assertEquals(1, check.failed)
        assertEquals(3, repository.shelf.value.album("1")!!.chapterCount)
    }

    @Test
    fun foregroundChecksOnlyAfterTheInterval() {
        repository.add(detailOf("1", 3))
        repository.checkUpdates()
        awaitCheck()
        source.chapters["1"] = 4

        now += BookshelfRepository.CheckIntervalMillis - 1
        repository.onForeground()
        runBlocking { delay(100) }
        assertEquals(3, repository.shelf.value.album("1")!!.chapterCount)

        now += 1
        repository.onForeground()
        runBlocking { withTimeout(5_000) { repository.shelf.first { it.album("1")!!.chapterCount == 4 } } }
    }

    @Test
    fun groupsRenameDeleteAndReorder() {
        assertTrue(repository.addGroup("A"))
        assertTrue(repository.addGroup("B"))
        assertFalse(repository.addGroup(" A "))
        assertFalse(repository.addGroup(" "))
        repository.add(detailOf("1", 3), group = "A")
        repository.add(detailOf("2", 1), group = "Missing")
        assertEquals("", repository.shelf.value.album("2")!!.group)

        assertTrue(repository.renameGroup("A", "C"))
        assertEquals("C", repository.shelf.value.album("1")!!.group)
        repository.moveGroup("B", -1)
        assertEquals(listOf("B", "C"), repository.shelf.value.groups)

        repository.deleteGroup("C")
        assertEquals(listOf("B"), repository.shelf.value.groups)
        assertEquals("", repository.shelf.value.album("1")!!.group)
    }

    @Test
    fun shelfIsRestoredFromTheStore() {
        repository.addGroup("A")
        repository.add(detailOf("1", 3), group = "A")

        val restored = BookshelfRepository(source, store, scope)
        assertEquals(listOf("A"), restored.shelf.value.groups)
        assertTrue(restored.contains("1"))
        repository.remove("1")
        assertFalse(repository.contains("1"))
    }

    @Test
    fun backupMergesGroupsAndNewAlbums() {
        repository.addGroup("A")
        repository.add(detailOf("1", 3), group = "A")
        repository.add(detailOf("2", 1))
        val backup = repository.exportJson()

        val other = BookshelfRepository(source, MemoryTextStore(), scope)
        other.add(detailOf("2", 4))
        assertEquals(1, other.importJson(backup))
        assertEquals(listOf("A"), other.shelf.value.groups)
        assertEquals("A", other.shelf.value.album("1")!!.group)
        assertEquals(4, other.shelf.value.album("2")!!.chapterCount)
        assertEquals(0, other.importJson(backup))
        assertEquals(null, other.importJson("{\"albums\":[]}"))
        assertEquals(null, other.importJson("not json"))
    }

    @Test
    fun movesRemovesAndMarksSeveralAlbumsAtOnce() {
        repository.addGroup("Later")
        repository.add(detailOf("1", 3))
        repository.add(detailOf("2", 1))
        repository.moveAll(setOf("1", "2"), "Later")
        assertEquals(listOf("Later", "Later"), repository.shelf.value.albums.map { it.group })

        source.chapters["1"] = 4
        repository.checkUpdates()
        awaitCheck()
        repository.markSeen(setOf("1"))
        assertEquals(0, repository.shelf.value.updateCount)

        repository.removeAll(setOf("1", "2"))
        assertTrue(repository.shelf.value.albums.isEmpty())
    }

    @Test
    fun sortsByUpdatesAddedReadAndTitle() {
        val albums = listOf(
            ShelfAlbum("a", "beta", "", addedAt = 1, chapterCount = 2, seenChapterCount = 2),
            ShelfAlbum("b", "Alpha", "", addedAt = 3, chapterCount = 2, seenChapterCount = 2),
            ShelfAlbum("c", "gamma", "", addedAt = 2, chapterCount = 3, seenChapterCount = 2, updatedAt = 5),
        )
        val lastRead = mapOf("a" to 50L, "b" to 10L)
        assertEquals(listOf("c", "b", "a"), sortShelf(albums, ShelfSort.Updates, lastRead).map { it.albumId })
        assertEquals(listOf("b", "c", "a"), sortShelf(albums, ShelfSort.Added, lastRead).map { it.albumId })
        assertEquals(listOf("a", "b", "c"), sortShelf(albums, ShelfSort.Read, lastRead).map { it.albumId })
        assertEquals(listOf("b", "a", "c"), sortShelf(albums, ShelfSort.Title, lastRead).map { it.albumId })
    }

    private companion object {
        fun detailOf(id: String, chapterCount: Int) = ComicDetail(
            id = id,
            title = "Album $id",
            authors = listOf("Author"),
            description = "",
            coverUrl = "cover$id",
            pageCount = null,
            views = null,
            likes = null,
            commentCount = null,
            tags = emptyList(),
            works = emptyList(),
            actors = emptyList(),
            chapters = (1..chapterCount).map { ComicChapter("$id-$it", it, null) },
            related = emptyList(),
            favorite = false,
            liked = false,
        )
    }
}
