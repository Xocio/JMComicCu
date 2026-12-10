package com.jmcomiccu.data.feed

import com.jmcomiccu.comic.ComicCard
import com.jmcomiccu.comic.ComicDetail
import com.jmcomiccu.comic.ComicPage
import com.jmcomiccu.comic.ComicSource
import com.jmcomiccu.comic.HomeSection
import com.jmcomiccu.comic.Outcome
import com.jmcomiccu.comic.ReaderChapter
import com.jmcomiccu.data.MemoryTextStore
import com.jmcomiccu.data.ReadingRecord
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
        val state = TasteModel.showed(TasteState(), listOf(card("5")), "latest", start)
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
        repeat(30) { state = TasteModel.showed(state, listOf(card("w$it")), "rank:week", start) }
        repeat(30) { state = TasteModel.showed(state, listOf(card("l$it")), "latest", start) }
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

    @Test
    fun titleKeywordsComeFromBrackets() {
        val words = TitleKeywords.of("[风油精汉化组] [ホクロ座 (ホクロ流星群)] このお姉さん | 大姐姐 [DL版]")
        assertEquals(listOf("风油精汉化组", "ホクロ座", "ホクロ流星群", "dl版"), words)
        assertEquals("このお姉さん", TitleKeywords.plain("[风油精汉化组] [ホクロ座 (ホクロ流星群)] このお姉さん | 大姐姐 [DL版]"))
        assertTrue(TitleKeywords.of("Plain title").isEmpty())
    }

    @Test
    fun openedKeywordsRaiseSimilarTitlesAndCommonKeywordsCountLess() {
        val features = AlbumFeatures(keywords = TitleKeywords.of("[CircleA (ArtistB)] One [中国翻訳]"))
        var state = TasteModel.record(TasteState(), "1", features, TasteSignal.Read, start)
        val similar = TasteModel.affinity(state, card("2", "[CircleA] Two"), start)
        val other = TasteModel.affinity(state, card("3", "[Someone] Three"), start)
        assertTrue(similar > other)
        assertEquals(0.0, other, 1e-9)

        val common = TasteModel.affinity(state, card("4", "Four [中国翻訳]"), start)
        repeat(200) { state = TasteModel.showed(state, listOf(card("s$it", "S$it [中国翻訳]")), "latest", start) }
        assertTrue(TasteModel.affinity(state, card("4", "Four [中国翻訳]"), start) < common)
    }

    @Test
    fun sessionInterestFadesWithinHoursWhileLongTermStays() {
        val state = TasteModel.record(TasteState(), "1", AlbumFeatures(listOf("A")), TasteSignal.Open, start)
        val now = TasteModel.blended(state, "t:A", start)
        val later = TasteModel.blended(state, "t:A", start + 6 * TasteModel.RecentHalfLifeMillis)
        val longTerm = TasteModel.decayed(state.weights.getValue("t:A"), start + 6 * TasteModel.RecentHalfLifeMillis)
        assertTrue(now > 2 * later)
        assertEquals(longTerm, later, 0.05)
    }

    @Test
    fun mutedAuthorsAndTagsAreBlocked() {
        var state = TasteModel.record(TasteState(), "1", AlbumFeatures(listOf("A"), listOf("X")), TasteSignal.Read, start)
        state = TasteModel.mute(state, "a:X", start)
        state = TasteModel.mute(state, "t:Bad", start)
        assertTrue(TasteModel.blocked(state, ComicCard("2", "Title", "X", "")))
        assertTrue(TasteModel.blocked(state, ComicCard("3", "[Bad] Title", "Y", "")))
        assertFalse(TasteModel.blocked(state, ComicCard("4", "Fine", "Y", "")))
        assertTrue(TasteModel.candidates(state, listOf("Bad"), start).none { it.channel is FeedChannel.Author || it.channel.key == "hot:Bad" })
        state = TasteModel.unmute(state, "a:X")
        assertFalse(TasteModel.blocked(state, ComicCard("2", "Title", "X", "")))
    }

    @Test
    fun skipsLowerOnlyKnownInterests() {
        val state = TasteModel.record(TasteState(), "1", AlbumFeatures(authors = listOf("X")), TasteSignal.Open, start)
        val skipped = TasteModel.skipped(state, listOf(ComicCard("2", "T", "X", ""), ComicCard("3", "T", "New", "")), start)
        assertTrue(skipped.weights.getValue("a:X").value < state.weights.getValue("a:X").value)
        assertFalse("a:New" in skipped.weights)
    }

    @Test
    fun engagedAlbumsAddARelatedChannel() {
        var state = TasteModel.related(TasteState(), "1", "[C] Seed | Alt", listOf(card("7"), card("8")), start)
        assertTrue(TasteModel.candidates(state, emptyList(), start).none { it.channel is FeedChannel.Related })
        state = TasteModel.record(state, "1", AlbumFeatures(listOf("A")), TasteSignal.Read, start)
        val related = TasteModel.candidates(state, emptyList(), start).map { it.channel }.filterIsInstance<FeedChannel.Related>()
        assertEquals(listOf(FeedChannel.Related("1", "Seed")), related)
        assertEquals("related", related.single().statKey)
    }

    @Test
    fun readingEngagementGrowsWithTimeAndCompletion() {
        assertEquals(0.0, readingEngagement(3_000L, 0.02), 1e-9)
        val short = readingEngagement(60_000L, 0.2)
        val long = readingEngagement(10 * 60_000L, 0.2)
        val finished = readingEngagement(10 * 60_000L, 1.0)
        assertTrue(short in 1.0..long)
        assertTrue(finished > long)
        assertTrue(finished < 5.0)
    }

    @Test
    fun relatedSeedCardsReachTheFeedAndRequeuedItemsComeBack() = runBlocking {
        val taste = TasteRepository(MemoryTextStore(), CoroutineScope(Dispatchers.Unconfined), Dispatchers.Unconfined, clock = { start })
        taste.opened("1", "Seed", AlbumFeatures(listOf("A")), listOf(card("901"), card("902"), card("903")))
        taste.engaged("1", 3.0)
        val feed = FeedRepository(FakeComics, FakeExplore, taste, clock = { start }, random = Random(5), worker = Dispatchers.Unconfined)

        val first = (feed.next(12) as Outcome.Ok).value
        assertTrue(first.any { it.channel is FeedChannel.Related && it.card.id.startsWith("90") })

        val tail = first.takeLast(8)
        feed.requeue(tail)
        val again = (feed.next(4) as Outcome.Ok).value.map { it.card.id }
        assertTrue(again.any { id -> tail.any { it.card.id == id } })
    }

    @Test
    fun bootstrapSeedsAuthorsFromHistoryOnce() {
        val taste = TasteRepository(MemoryTextStore(), CoroutineScope(Dispatchers.Unconfined), Dispatchers.Unconfined, clock = { start })
        taste.bootstrap(listOf(ReadingRecord(albumId = "5", title = "[Circle] T", coverUrl = "", author = "Z", chapterId = "5", page = 1, pageCount = 10)))
        assertEquals(listOf("Z"), taste.interests("a:", 5).map { it.first })
        assertTrue(TasteModel.excluded(taste.state.value, "5", start))
        taste.reset()
        taste.bootstrap(listOf(ReadingRecord(albumId = "6", title = "T", coverUrl = "", author = "Q", chapterId = "6", page = 1, pageCount = 10)))
        assertTrue(taste.interests("a:", 5).isEmpty())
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

private fun card(id: String, title: String = "Title $id", author: String = ""): ComicCard = ComicCard(id, title, author, "")
