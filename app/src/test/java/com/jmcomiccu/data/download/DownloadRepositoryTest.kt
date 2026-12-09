package com.jmcomiccu.data.download

import com.jmcomiccu.comic.ComicCard
import com.jmcomiccu.comic.ComicChapter
import com.jmcomiccu.comic.ComicDetail
import com.jmcomiccu.comic.ComicPage
import com.jmcomiccu.comic.ComicSource
import com.jmcomiccu.comic.HomeSection
import com.jmcomiccu.comic.Outcome
import com.jmcomiccu.comic.ReaderChapter
import com.jmcomiccu.comic.ReaderPage
import com.jmcomiccu.data.MemoryTextStore
import io.kazusa.jmcomic.core.image.ImagePlan
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.IOException
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger

class DownloadRepositoryTest {
    @get:Rule
    val folder = TemporaryFolder()

    private class FakeSource(private val pageCount: Int = 4) : ComicSource {
        var failChapter = false

        override suspend fun homeSections(): Outcome<List<HomeSection>> = Outcome.Ok(emptyList())
        override suspend fun sectionPage(section: HomeSection, page: Int) = Outcome.Ok(ComicPage(emptyList(), 0))
        override suspend fun browse(category: String, order: String, time: String, page: Int) = Outcome.Ok(ComicPage(emptyList(), 0))
        override suspend fun search(query: String, order: String, page: Int) = Outcome.Ok(ComicPage(emptyList(), 0))
        override suspend fun detail(albumId: String): Outcome<ComicDetail> = Outcome.Err("unused")

        override suspend fun chapter(chapterId: String): Outcome<ReaderChapter> {
            if (failChapter) return Outcome.Err("offline")
            val pages = (0 until pageCount).map { index ->
                val url = "https://img.test/$chapterId/$index.webp"
                ReaderPage(index, url, plan(url, index), headers = mapOf("Referer" to "x"))
            }
            return Outcome.Ok(ReaderChapter(chapterId, pages))
        }

        private fun plan(url: String, index: Int) = ImagePlan(
            sourceUrl = url,
            albumId = 100,
            scrambleId = 220980,
            filename = "$index",
            extension = ".webp",
            displayFilename = "$index.webp",
            isGif = false,
            segmentCount = 10,
            cacheKey = "key$index",
        )
    }

    private class FakeFetcher : PageFetcher {
        val calls = AtomicInteger()
        val failures = ConcurrentHashMap<String, Int>()
        var gate: CompletableDeferred<Unit>? = null

        override suspend fun fetch(url: String, headers: Map<String, String>): ByteArray {
            gate?.await()
            calls.incrementAndGet()
            val left = failures[url] ?: 0
            if (left > 0) {
                failures[url] = left - 1
                throw IOException("boom")
            }
            return url.toByteArray()
        }
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val source = FakeSource()
    private val fetcher = FakeFetcher()
    private val index = MemoryTextStore()

    private fun repository() = DownloadRepository(
        source = source,
        fetcher = fetcher,
        root = folder.root,
        index = index,
        scope = scope,
        io = Dispatchers.Default,
        clock = { 1_000L },
    )

    private val chapters = listOf(ComicChapter("c1", 1, "one"), ComicChapter("c2", 2, null))

    private val detail = ComicDetail(
        id = "100",
        title = "Album",
        authors = listOf("Author"),
        description = "",
        coverUrl = "https://img.test/cover.jpg",
        pageCount = null,
        views = null,
        likes = null,
        commentCount = null,
        tags = emptyList(),
        works = emptyList(),
        actors = emptyList(),
        chapters = chapters,
        related = emptyList<ComicCard>(),
        favorite = false,
        liked = false,
    )

    @After
    fun tearDown() {
        scope.cancel()
    }

    private fun DownloadRepository.await(condition: (List<AlbumDownload>) -> Boolean) {
        runBlocking { withTimeout(5_000) { albums.first(condition) } }
    }

    @Test
    fun downloadsEveryPageAndReadsTheChapterOffline() = runBlocking {
        val repository = repository()
        repository.enqueue(detail, chapters)
        repository.await { albums -> albums.single().chapters.all { it.status == DownloadStatus.Done } }

        val offline = requireNotNull(repository.offlineChapter("c1"))
        assertEquals(4, offline.pages.size)
        assertTrue(offline.pages.first().url.startsWith("file:"))
        assertEquals(10, offline.pages.first().plan.segmentCount)
        assertEquals("key0", offline.pages.first().plan.cacheKey)
        assertEquals(4, repository.album("100")!!.chapter("c2")!!.done)
        assertNotNull(repository.coverFile("100"))
    }

    @Test
    fun retriesAFailedPage() {
        fetcher.failures["https://img.test/c1/2.webp"] = 2
        val repository = repository()
        repository.enqueue(detail, chapters.take(1))
        repository.await { it.single().chapters.single().status == DownloadStatus.Done }
    }

    @Test
    fun failedChapterCanBeResumed() = runBlocking {
        source.failChapter = true
        val repository = repository()
        repository.enqueue(detail, chapters.take(1))
        repository.await { it.single().chapters.single().status == DownloadStatus.Failed }
        assertEquals("offline", repository.album("100")!!.chapters.single().error)
        assertNull(repository.offlineChapter("c1"))

        source.failChapter = false
        repository.resume("100")
        repository.await { it.single().chapters.single().status == DownloadStatus.Done }
    }

    @Test
    fun pausingStopsTheQueueAndWaitingChaptersAreRestoredAsPaused() {
        fetcher.gate = CompletableDeferred()
        val repository = repository()
        repository.enqueue(detail, chapters)
        repository.await { it.single().chapters.first().status == DownloadStatus.Running }
        repository.pause("100")
        repository.await { albums -> albums.single().chapters.all { it.status == DownloadStatus.Paused } }

        val restored = repository()
        assertTrue(restored.albums.value.single().chapters.all { it.status == DownloadStatus.Paused })
        assertFalse(restored.albums.value.single().waiting)
    }

    @Test
    fun enqueueKeepsDownloadedChapters() {
        val repository = repository()
        repository.enqueue(detail, chapters.take(1))
        repository.await { it.single().chapters.single().status == DownloadStatus.Done }
        val calls = fetcher.calls.get()

        repository.enqueue(detail, chapters)
        repository.await { albums -> albums.single().chapters.all { it.status == DownloadStatus.Done } }
        assertEquals(calls + 4, fetcher.calls.get())
        assertEquals(listOf("c1", "c2"), repository.album("100")!!.chapters.map { it.chapterId })
    }

    @Test
    fun deleteRemovesTheFiles() = runBlocking {
        val repository = repository()
        repository.enqueue(detail, chapters)
        repository.await { albums -> albums.single().chapters.all { it.status == DownloadStatus.Done } }

        repository.delete("100", setOf("c1"))
        assertEquals(listOf("c2"), repository.album("100")!!.chapters.map { it.chapterId })
        assertNull(repository.offlineChapter("c1"))

        repository.delete("100")
        assertTrue(repository.albums.value.isEmpty())
        withTimeout(5_000) {
            while (folder.root.resolve("100").exists()) delay(20)
        }
    }

    @Test
    fun waitsWhileTheNetworkIsNotAllowed() = runBlocking {
        val allowed = MutableStateFlow(false)
        val repository = DownloadRepository(
            source = source,
            fetcher = fetcher,
            root = folder.root,
            index = index,
            scope = scope,
            io = Dispatchers.Default,
            clock = { 1_000L },
            networkAllowed = allowed,
        )
        repository.enqueue(detail, chapters.take(1))
        withTimeout(5_000) { repository.waitingForNetwork.first { it } }
        delay(200)
        assertEquals(0, fetcher.calls.get())

        allowed.value = true
        repository.await { albums -> albums.single().chapters.all { it.status == DownloadStatus.Done } }
        assertFalse(repository.waitingForNetwork.value)
    }

    @Test
    fun exportEntriesFollowChapterOrder() = runBlocking {
        val repository = repository()
        repository.enqueue(detail, chapters)
        repository.await { albums -> albums.single().chapters.all { it.status == DownloadStatus.Done } }

        val entries = repository.exportEntries("100")
        assertEquals(8, entries.size)
        assertEquals(listOf("Album", "001 one"), entries.first().folder)
        assertEquals(listOf("Album", "002"), entries.last().folder)
        assertEquals(listOf("0001", "0002", "0003", "0004"), entries.take(4).map { it.name })
        assertTrue(entries.all { it.file.isFile })
        assertTrue(repository.exportEntries("missing").isEmpty())
    }

    @Test
    fun exportNameReplacesReservedCharacters() {
        assertEquals("a_b_c_d", DownloadRepository.exportName("a/b:c*d"))
        assertEquals("_", DownloadRepository.exportName("  ...  "))
        assertEquals("Title", DownloadRepository.exportName(" Title. "))
    }
}
