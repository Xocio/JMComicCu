package com.jmcomiccu.data.feed

import com.jmcomiccu.comic.ComicCard
import com.jmcomiccu.comic.ComicDetail
import com.jmcomiccu.comic.ComicPage
import com.jmcomiccu.comic.ComicSource
import com.jmcomiccu.comic.HomeSection
import com.jmcomiccu.comic.Outcome
import com.jmcomiccu.comic.ReaderChapter
import com.jmcomiccu.data.MemoryTextStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class TasteModelTest {
    private val day = 24L * 60 * 60 * 1000
    private val start = 1_000L * day

    @Test
    fun signalsRaiseTagsAndAuthorsAndDecay() {
        val features = AlbumFeatures(tags = listOf("A", "B"), authors = listOf("X"))
        var state = TasteModel.record(TasteState(), "1", features, TasteSignal.Open, start)
        state = TasteModel.record(state, "1", null, TasteSignal.Favorite, start)

        val tags = TasteModel.top(state, "t:", start, 5)
        assertEquals(setOf("A", "B"), tags.map { it.first }.toSet())
        assertEquals(listOf("X"), TasteModel.top(state, "a:", start, 5).map { it.first })
        val now = tags.first().second
        val later = TasteModel.top(state, "t:", start + TasteModel.WeightHalfLifeMillis, 5).first().second
        assertEquals(now / 2, later, 1e-6)
        assertTrue(TasteModel.excluded(state, "1", start))
    }

    @Test
    fun dislikeHidesTheAlbumAndLowersTheTagChannel() {
        var state = TasteModel.record(TasteState(), "1", AlbumFeatures(listOf("A")), TasteSignal.Open, start)
        state = TasteModel.disliked(state, "2", "tag:A", start)

        assertTrue("2" in state.hidden)
        assertTrue(TasteModel.top(state, "t:", start, 5).isEmpty())
        assertEquals(3.0, state.channels.getValue("tag:A").shows, 1e-9)
    }

    @Test
    fun seenAlbumsComeBackAfterTheWindow() {
        val state = TasteModel.showed(TasteState(), listOf("5"), "latest", start)
        assertTrue(TasteModel.excluded(state, "5", start + day))
        assertFalse(TasteModel.excluded(state, "5", start + TasteModel.SeenWindowMillis + 1))
        assertEquals(1.0, state.channels.getValue("latest").shows, 1e-9)
    }

    @Test
    fun coldStartUsesHotTagsAndWarmProfileLeadsWithInterests() {
        val cold = TasteModel.candidates(TasteState(), listOf("H1", "H2"), start)
        assertEquals(listOf("hot:H1", "hot:H2"), cold.map { it.channel.key }.filter { it.startsWith("hot:") })
        assertTrue(cold.none { it.channel is FeedChannel.Tag })

        val warmState = TasteModel.record(TasteState(), "1", AlbumFeatures(listOf("H1", "Z"), listOf("X")), TasteSignal.Read, start)
        val warm = TasteModel.candidates(warmState, listOf("H1", "H2"), start)
        assertTrue(warm.first().channel is FeedChannel.Tag)
        assertTrue(warm.none { it.channel.key == "hot:H1" })
        assertTrue(warm.any { it.channel == FeedChannel.Author("X") })
    }

    @Test
    fun planSpreadsSlotsAndFollowsClicks() {
        val candidates = listOf(ChannelCandidate(FeedChannel.Latest, 0.5), ChannelCandidate(FeedChannel.Weekly, 0.5))
        val random = Random(7)
        val single = TasteModel.plan(TasteState(), candidates, 4, start, random)
        assertEquals(2, single.distinct().size)

        var state = TasteState()
        repeat(30) { state = TasteModel.showed(state, listOf("w$it"), "rank:week", start) }
        repeat(30) { state = TasteModel.showed(state, listOf("l$it"), "latest", start) }
        repeat(20) { state = TasteModel.clicked(state, "rank:week", start) }
        var weekly = 0
        repeat(200) { if (TasteModel.plan(state, candidates, 1, start, random).single() == FeedChannel.Weekly) weekly++ }
        assertTrue("weekly picked $weekly times", weekly > 150)
    }

    @Test
    fun feedReturnsFreshItemsFromSeveralChannels() = runBlocking {
        val taste = TasteRepository(MemoryTextStore(), CoroutineScope(Dispatchers.Unconfined), Dispatchers.Unconfined, clock = { start })
        taste.record("10", TasteSignal.Read, AlbumFeatures(listOf("A")))
        val feed = FeedRepository(FakeComics, FakeExplore, taste, clock = { start }, random = Random(3))

        val first = (feed.next(8) as Outcome.Ok).value
        val second = (feed.next(8) as Outcome.Ok).value
        val ids = (first + second).map { it.card.id }

        assertEquals(16, ids.size)
        assertEquals(ids.size, ids.distinct().size)
        assertFalse("10" in ids)
        assertTrue((first + second).map { it.channel.key }.distinct().size >= 3)
        assertTrue(first.zipWithNext().count { (a, b) -> a.channel.key == b.channel.key } <= 2)
    }

    private object FakeComics : ComicSource {
        override suspend fun homeSections(): Outcome<List<HomeSection>> = Outcome.Ok(emptyList())
        override suspend fun sectionPage(section: HomeSection, page: Int) = Outcome.Ok(ComicPage(emptyList(), 0))
        override suspend fun browse(category: String, order: String, time: String, page: Int) = cards("b$time", page)
        override suspend fun search(query: String, order: String, page: Int) = cards("s$query$order", page)
        override suspend fun detail(albumId: String): Outcome<ComicDetail> = Outcome.Err("unused")
        override suspend fun chapter(chapterId: String): Outcome<ReaderChapter> = Outcome.Err("unused")
    }

    private object FakeExplore : com.jmcomiccu.comic.ExploreSource by unusedExplore() {
        override suspend fun hotTags(): Outcome<List<String>> = Outcome.Ok(listOf("H"))
        override suspend fun latest(page: Int): Outcome<ComicPage> = cards("latest", page)
        override suspend fun randomRecommend(): Outcome<ComicPage> = cards("random${Random.nextInt()}", 1)
    }
}

private fun cards(prefix: String, page: Int): Outcome<ComicPage> {
    val base = (prefix.hashCode() and 0xFFFF) * 100 + page * 10
    val list = (0 until 10).map { ComicCard((base + it).toString(), "Title ${base + it}", "", "") } +
        ComicCard("10", "Read before", "", "")
    return Outcome.Ok(ComicPage(list, null))
}

private fun unusedExplore(): com.jmcomiccu.comic.ExploreSource =
    java.lang.reflect.Proxy.newProxyInstance(
        com.jmcomiccu.comic.ExploreSource::class.java.classLoader,
        arrayOf(com.jmcomiccu.comic.ExploreSource::class.java),
    ) { _, _, _ -> throw UnsupportedOperationException() } as com.jmcomiccu.comic.ExploreSource
