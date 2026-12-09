package com.jmcomiccu.comic

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class EventSectionTest {
    @Test
    fun conventionGroupsMatch() {
        assertTrue(isEventSection("C108推荐本本"))
        assertTrue(isEventSection(" c107 新刊"))
        assertTrue(isEventSection("C99"))
    }

    @Test
    fun otherGroupsDoNotMatch() {
        assertFalse(isEventSection("最新上架"))
        assertFalse(isEventSection("Cosplay"))
        assertFalse(isEventSection("C1080P 合集"))
        assertFalse(isEventSection("本周 C108"))
    }
}
