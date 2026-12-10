package com.jmcomiccu.data.stats

import com.jmcomiccu.data.MemoryTextStore
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.ZoneOffset
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ReadingClockTest {
    private var now = 0L
    private val clock = ReadingClock(idleLimitMillis = 1_000L, now = { now })

    @Test
    fun countsOnlyWhileResumed() {
        clock.resume()
        now = 500
        clock.activity()
        now = 900
        clock.pause()
        now = 5_000
        assertEquals(900L, clock.drain())
        assertEquals(0L, clock.drain())
    }

    @Test
    fun idleGapIsLeftOut() {
        clock.resume()
        now = 800
        clock.activity()
        now = 10_000
        assertEquals(1_800L, clock.drain())
        clock.activity()
        now = 10_400
        assertEquals(400L, clock.drain())
    }

    @Test
    fun resumeAfterPauseStartsFresh() {
        clock.resume()
        now = 300
        clock.pause()
        now = 9_000
        clock.resume()
        now = 9_200
        assertEquals(500L, clock.drain())
        assertTrue(clock.running)
    }

    @Test
    fun activityWhilePausedIsIgnored() {
        now = 100
        clock.activity()
        now = 200
        assertEquals(0L, clock.drain())
        assertFalse(clock.running)
    }
}

class ReadingTimeRepositoryTest {
    private val zone: ZoneId = ZoneOffset.UTC
    private var now = at(2026, 12, 9, 10, 0)
    private val album = AlbumRef("1", "Title", "cover", "author")

    private fun at(year: Int, month: Int, day: Int, hour: Int, minute: Int): Long =
        LocalDateTime.of(year, month, day, hour, minute).toInstant(ZoneOffset.UTC).toEpochMilli()

    private fun repository(store: MemoryTextStore = MemoryTextStore()) = ReadingTimeRepository(store, clock = { now }, zone = { zone })

    private fun minutes(value: Long) = value * 60_000L

    @Test
    fun timeIsSplitAcrossHoursAndMidnight() {
        now = at(2026, 12, 10, 0, 10)
        val repository = repository()
        repository.add(album, minutes(30), pages = 4, newSession = true)

        val log = repository.log.value
        val today = repository.today()
        assertEquals(minutes(10), log.day(today).millis)
        assertEquals(minutes(20), log.day(today - 1).millis)
        assertEquals(minutes(20), log.hour(23))
        assertEquals(minutes(10), log.hour(0))
        assertEquals(4, log.day(today).pages)
        assertEquals(minutes(30), log.albums.getValue("1").millis)
        assertEquals(1, log.albums.getValue("1").sessions)
    }

    @Test
    fun reachingTheGoalChecksIn() {
        val repository = repository()
        repository.add(album, minutes(15))
        assertFalse(repository.log.value.checkedIn(repository.today()))
        repository.add(album, minutes(6))
        assertTrue(repository.log.value.checkedIn(repository.today()))
    }

    @Test
    fun loweringTheGoalChecksInToday() {
        val repository = repository()
        repository.add(album, minutes(12))
        repository.setGoal(10)
        assertTrue(repository.log.value.checkedIn(repository.today()))
        assertEquals(10, repository.log.value.goalMinutes)
    }

    @Test
    fun logSurvivesARestart() {
        val store = MemoryTextStore()
        repository(store).add(album, minutes(5), pages = 2)
        val reloaded = repository(store).log.value
        assertEquals(minutes(5), reloaded.albums.getValue("1").millis)
        assertEquals("Title", reloaded.albums.getValue("1").title)
    }

    @Test
    fun mergeKeepsTheLargerValuesWithoutAdding() {
        val repository = repository()
        repository.add(album, minutes(5))
        val backup = repository.log.value
        repository.add(album, minutes(5))

        val added = repository.merge(backup)
        assertEquals(0, added)
        assertEquals(minutes(10), repository.log.value.albums.getValue("1").millis)
        assertEquals(minutes(10), repository.log.value.day(repository.today()).millis)
    }

    @Test
    fun clearKeepsTheGoalAndForgetRemovesOneAlbum() {
        val repository = repository()
        repository.setGoal(45)
        repository.add(album, minutes(5))
        repository.add(AlbumRef("2", "Other", ""), minutes(3))

        repository.forget("1")
        assertNull(repository.log.value.albums["1"])
        assertEquals(setOf("2"), repository.log.value.day(repository.today()).albums.keys)

        repository.clear()
        assertTrue(repository.log.value.empty)
        assertEquals(45, repository.log.value.goalMinutes)
    }

    @Test
    fun unreadableTextGivesAnEmptyLog() {
        assertTrue(repository(MemoryTextStore("not json")).log.value.empty)
    }
}

class ReadingStatsTest {
    private val today = 20_000L

    private fun log(checkIns: List<Long>) = ReadingLog(checkIns = checkIns)

    @Test
    fun streakStaysOpenUntilTodayEnds() {
        val streak = ReadingStats.streak(log(listOf(today - 9, today - 8, today - 3, today - 2, today - 1)), today)
        assertEquals(3, streak.current)
        assertEquals(3, streak.longest)
        assertEquals(5, streak.total)
        assertEquals(0, ReadingStats.streak(log(listOf(today - 2)), today).current)
        assertEquals(1, ReadingStats.streak(log(listOf(today)), today).current)
    }

    @Test
    fun rangesSumDaysAndAlbums() {
        val log = ReadingLog(
            days = mapOf(
                today to DayTime(millis = 600_000, pages = 10, albums = mapOf("a" to 400_000L, "b" to 200_000L)),
                today - 10 to DayTime(millis = 300_000, pages = 3, albums = mapOf("b" to 300_000L)),
            ),
            albums = mapOf("a" to AlbumTime(millis = 400_000), "b" to AlbumTime(millis = 500_000)),
        )
        val week = ReadingStats.summary(log, StatsRange.Week, today)
        assertEquals(600_000L, week.millis)
        assertEquals(2, week.albums)
        assertEquals(10, week.pages)
        assertEquals(600_000L / 7, week.dailyAverage)

        assertEquals(listOf("a", "b"), ReadingStats.albums(log, StatsRange.Week, today).map { it.albumId })
        assertEquals(listOf("b", "a"), ReadingStats.albums(log, StatsRange.All, today).map { it.albumId })
        assertEquals(900_000L, ReadingStats.summary(log, StatsRange.All, today).millis)
        assertEquals(7, ReadingStats.bars(log, StatsRange.Week, today).size)
        assertEquals(12, ReadingStats.bars(log, StatsRange.All, today).size)
        assertEquals(900_000L, ReadingStats.bars(log, StatsRange.All, today).sumOf { it.millis })
    }

    @Test
    fun heatmapEndsWithTheWeekOfToday() {
        val columns = ReadingStats.heatmap(ReadingLog(), today, weeks = 4)
        assertEquals(4, columns.size)
        assertTrue(columns.all { it.size == 7 })
        assertTrue(columns.last().any { it.day == today })
        assertTrue(columns.flatten().filter { it.future }.all { it.day > today })
    }

    @Test
    fun badgeTiersAndProgress() {
        val badge = Badge(BadgeKind.Streak, 5)
        assertEquals(1, badge.tier)
        assertEquals(7L, badge.next)
        assertEquals(0.5f, badge.fraction, 0.001f)
        assertTrue(Badge(BadgeKind.Streak, 100).maxed)
        assertEquals(0, Badge(BadgeKind.Albums, 0).tier)
    }

    @Test
    fun levelsFollowTheGoal() {
        val goal = 1_000L
        assertEquals(listOf(0, 1, 2, 3, 4), listOf(0L, 400L, 900L, 1_000L, 2_000L).map { ReadingStats.level(it, goal) })
        assertEquals(22, ReadingStats.peakHour(ReadingLog(hours = List(24) { if (it == 22) 5L else 1L })))
        assertNull(ReadingStats.peakHour(ReadingLog()))
    }
}
