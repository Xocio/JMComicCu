package com.jmcomiccu.comic

import io.kazusa.jmcomic.core.api.DailyCheckInfo
import io.kazusa.jmcomic.core.api.DailyRecord
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CheckInMappingTest {
    private fun info(dailyId: Int?, records: List<DailyRecord>) = DailyCheckInfo(
        dailyId = dailyId,
        eventName = " 活动 ",
        currentProgress = "30%",
        records = records,
        raw = emptyMap(),
    )

    @Test
    fun todayIsFoundByDayOfMonth() {
        val mapped = info(5, listOf(DailyRecord("06", true, false), DailyRecord("07", false, true)))
            .toCheckIn(today = 6)!!

        assertEquals("5", mapped.dailyId)
        assertEquals("活动", mapped.eventName)
        assertTrue(mapped.signedToday)
        assertTrue(mapped.days[1].bonus)
        assertFalse(info(5, listOf(DailyRecord("7", false, false))).toCheckIn(today = 7)!!.signedToday)
    }

    @Test
    fun eventWithoutIdIsIgnored() {
        assertNull(info(null, emptyList()).toCheckIn(today = 1))
    }

    @Test
    fun avatarUrlSkipsPlaceholders() {
        assertNull(avatarUrl("cdn.example", "nopic-Male.gif"))
        assertEquals("https://cdn.example/media/users/a.jpg", avatarUrl("cdn.example/", "/a.jpg"))
        assertEquals("https://x/y.png", avatarUrl("cdn.example", "https://x/y.png"))
    }
}
