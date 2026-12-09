package com.jmcomiccu.data.feed

import com.jmcomiccu.comic.ComicCard
import com.jmcomiccu.comic.ComicPage
import com.jmcomiccu.comic.ComicService
import com.jmcomiccu.comic.DemoComicSource
import com.jmcomiccu.comic.Outcome
import com.jmcomiccu.data.MemoryTextStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class FeedRepositoryTest {
    /** Source whose every list page holds [PageCards] cards with distinct ids. */
    private class LargePages(private val demo: DemoComicSource = DemoComicSource()) : ComicService by demo {
        private var next = 0

        private fun page(): Outcome<ComicPage> =
            Outcome.Ok(ComicPage(List(PageCards) { val id = next++; ComicCard("$id", "T$id", "A${id % 7}", "") }, null))

        override suspend fun hotTags(): Outcome<List<String>> = Outcome.Ok(listOf("x", "y"))
        override suspend fun browse(category: String, order: String, time: String, page: Int) = page()
        override suspend fun search(query: String, order: String, page: Int) = page()
        override suspend fun latest(page: Int) = page()
        override suspend fun randomRecommend() = page()
    }

    @Test
    fun largePagesAreRankedWithoutBreakingTheSort() = runBlocking {
        val source = LargePages()
        val taste = TasteRepository(MemoryTextStore(), CoroutineScope(Dispatchers.Unconfined), Dispatchers.Unconfined)
        repeat(40) { seed ->
            val feed = FeedRepository(source, source, taste, clock = { 1_000L }, random = Random(seed))
            repeat(6) {
                val batch = feed.next(4)
                assertTrue(batch is Outcome.Ok && batch.value.isNotEmpty())
            }
        }
    }

    private companion object {
        const val PageCards = 80
    }
}
