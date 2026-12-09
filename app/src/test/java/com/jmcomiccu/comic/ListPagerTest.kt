package com.jmcomiccu.comic

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class ListPagerTest {
    @Test
    fun pagesMergeByKeyAndEndOnAnEmptyPage() = runTest(UnconfinedTestDispatcher()) {
        val pages = mapOf(1 to listOf("a", "b"), 2 to listOf("b", "c"))
        val pager = ListPager(this, { it }) { page -> Outcome.Ok(Paged(pages[page].orEmpty(), null)) }

        pager.refresh()
        pager.loadMore()
        assertEquals(listOf("a", "b", "c"), pager.state.value.items)
        assertFalse(pager.state.value.endReached)

        pager.loadMore()
        assertTrue(pager.state.value.endReached)
    }

    @Test
    fun failureKeepsItemsAndRetryContinues() = runTest(UnconfinedTestDispatcher()) {
        var fail = true
        val pager = ListPager(this, { it }) { page ->
            if (page == 2 && fail) Outcome.Err("down") else Outcome.Ok(Paged(listOf("p$page"), total = 2))
        }

        pager.refresh()
        pager.loadMore()
        assertEquals("down", pager.state.value.error)
        assertEquals(listOf("p1"), pager.state.value.items)

        fail = false
        pager.retry()
        assertNull(pager.state.value.error)
        assertEquals(listOf("p1", "p2"), pager.state.value.items)
        assertTrue(pager.state.value.endReached)
    }

    @Test
    fun removeDropsMatchingItems() = runTest(UnconfinedTestDispatcher()) {
        val pager = ListPager(this, { it }) { Outcome.Ok(Paged(listOf("x", "y"), total = 2)) }

        pager.refresh()
        pager.remove { it == "x" }
        assertEquals(listOf("y"), pager.state.value.items)
    }
}
