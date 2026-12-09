package com.jmcomiccu.data

import com.jmcomiccu.comic.ComicCard
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

class BlockedWordsTest {
    @Test
    fun wordsAreCleanedStoredAndRemoved() {
        val store = MemoryTextStore()
        val blocked = BlockedWords(store)

        assertFalse(blocked.add("  # "))
        blocked.add(" #Tag One ")
        blocked.add("tagone")
        blocked.add("two")

        assertEquals(listOf("TagOne", "two"), BlockedWords(store).words.value)
        blocked.remove("TagOne")
        assertEquals(listOf("two"), blocked.words.value)
    }

    @Test
    fun listsDropMatchingTitlesAndAuthors() {
        val comics = listOf(ComicCard("1", "A red story", "x", ""), ComicCard("2", "Blue", "Redman", ""), ComicCard("3", "Blue", "y", ""))

        assertEquals(listOf("3"), comics.withoutBlocked(listOf("red")).map { it.id })
    }

    @Test
    fun searchExcludesTagsExceptForNumbersAndTheSearchedWord() {
        assertEquals("cat -dog", searchExcluding("cat", listOf("dog")))
        assertEquals("dog", searchExcluding("dog", listOf("dog")))
        assertEquals("JM123", searchExcluding("JM123", listOf("dog")))
        assertEquals("", searchExcluding("", listOf("dog")))
    }
}
