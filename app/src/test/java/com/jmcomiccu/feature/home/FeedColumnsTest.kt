package com.jmcomiccu.feature.home

import androidx.compose.ui.unit.dp
import org.junit.Assert.assertEquals
import org.junit.Test

class FeedColumnsTest {
    @Test
    fun wideLandscapeWindowsShowFourColumns() {
        assertEquals(2, feedColumns(400.dp, 800.dp))
        assertEquals(2, feedColumns(700.dp, 900.dp))
        assertEquals(4, feedColumns(900.dp, 600.dp))
        assertEquals(2, feedColumns(500.dp, 300.dp))
    }
}
