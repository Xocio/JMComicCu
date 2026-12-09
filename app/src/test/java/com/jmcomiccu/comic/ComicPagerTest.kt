package com.jmcomiccu.comic

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class ComicPagerTest {
    private fun card(id: Int) = ComicCard(id = "$id", title = "t$id", author = "", coverUrl = "")

    @Test
    fun pagesAreMergedByIdAndStopAtTotal() = runTest(UnconfinedTestDispatcher()) {
        val pages = mapOf(
            1 to listOf(card(1), card(2)),
            2 to listOf(card(2), card(3)),
        )
        val pager = ComicPager(this) { page -> Outcome.Ok(ComicPage(pages[page].orEmpty(), total = 3)) }

        pager.refresh()
        assertEquals(listOf("1", "2"), pager.state.value.items.map { it.id })
        assertFalse(pager.state.value.endReached)

        pager.loadMore()
        assertEquals(listOf("1", "2", "3"), pager.state.value.items.map { it.id })
        assertTrue(pager.state.value.endReached)
        assertEquals(3, pager.state.value.nextPage)
    }

    @Test
    fun emptyPageEndsTheList() = runTest(UnconfinedTestDispatcher()) {
        val pager = ComicPager(this) { page ->
            Outcome.Ok(ComicPage(if (page == 1) listOf(card(1)) else emptyList(), total = null))
        }

        pager.refresh()
        pager.loadMore()

        assertTrue(pager.state.value.endReached)
        assertEquals(1, pager.state.value.items.size)
    }

    @Test
    fun errorKeepsItemsAndBlocksLoadMoreUntilRetry() = runTest(UnconfinedTestDispatcher()) {
        var fail = false
        var calls = 0
        val pager = ComicPager(this) { page ->
            calls++
            if (fail) Outcome.Err("boom") else Outcome.Ok(ComicPage(listOf(card(page)), total = null))
        }

        pager.refresh()
        fail = true
        pager.loadMore()
        assertEquals("boom", pager.state.value.error)
        assertEquals(1, pager.state.value.items.size)

        pager.loadMore()
        assertEquals(2, calls)

        fail = false
        pager.retry()
        assertEquals(listOf("1", "2"), pager.state.value.items.map { it.id })
        assertEquals(null, pager.state.value.error)
    }

    @Test
    fun clearingRefreshDropsOldItemsImmediately() = runTest(UnconfinedTestDispatcher()) {
        var source = 1
        val pager = ComicPager(this) { Outcome.Ok(ComicPage(listOf(card(source)), total = 1)) }

        pager.refresh()
        source = 9
        pager.refresh(clear = true)

        assertEquals(listOf("9"), pager.state.value.items.map { it.id })
    }
}
