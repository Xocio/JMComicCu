package com.jmcomiccu.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ReadingHistoryRepositoryTest {
    private var now = 1_000L

    private fun record(albumId: String, page: Int = 0) = ReadingRecord(
        albumId = albumId,
        title = "T$albumId",
        coverUrl = "",
        chapterId = "$albumId-1",
        page = page,
    )

    @Test
    fun newestRecordComesFirstAndReplacesTheSameAlbum() {
        val repository = ReadingHistoryRepository(MemoryTextStore(), clock = { now++ })
        repository.record(record("1"))
        repository.record(record("2"))
        repository.record(record("1", page = 7))

        assertEquals(listOf("1", "2"), repository.records.value.map { it.albumId })
        assertEquals(7, repository.progress("1")?.page)
        assertEquals(1_002L, repository.progress("1")?.updatedAt)
    }

    @Test
    fun recordsSurviveARestartAndRespectTheLimit() {
        val store = MemoryTextStore()
        val repository = ReadingHistoryRepository(store, clock = { now++ }, limit = 2)
        repository.record(record("1"))
        repository.record(record("2"))
        repository.record(record("3", page = 4))

        val reloaded = ReadingHistoryRepository(store)
        assertEquals(listOf("3", "2"), reloaded.records.value.map { it.albumId })
        assertEquals(4, reloaded.progress("3")?.page)
    }

    @Test
    fun removeAndClear() {
        val repository = ReadingHistoryRepository(MemoryTextStore())
        repository.record(record("1"))
        repository.record(record("2"))

        repository.remove("1")
        assertNull(repository.progress("1"))

        repository.clear()
        assertTrue(repository.records.value.isEmpty())
    }

    @Test
    fun unreadableTextGivesAnEmptyHistory() {
        assertTrue(ReadingHistoryRepository(MemoryTextStore("not json")).records.value.isEmpty())
    }

    @Test
    fun mergeKeepsTheNewerRecordOfEachAlbum() {
        val repository = ReadingHistoryRepository(MemoryTextStore(), clock = { now++ })
        repository.record(record("1", page = 3))
        repository.record(record("2", page = 1))

        val added = repository.merge(
            listOf(
                record("1", page = 9).copy(updatedAt = 5_000L),
                record("2", page = 7).copy(updatedAt = 10L),
                record("3").copy(updatedAt = 2_000L),
                record("").copy(updatedAt = 9_000L),
            ),
        )

        assertEquals(1, added)
        assertEquals(listOf("1", "3", "2"), repository.records.value.map { it.albumId })
        assertEquals(9, repository.progress("1")?.page)
        assertEquals(1, repository.progress("2")?.page)
    }
}
