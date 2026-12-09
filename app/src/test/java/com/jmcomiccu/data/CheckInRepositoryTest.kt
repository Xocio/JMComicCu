package com.jmcomiccu.data

import com.jmcomiccu.comic.DailyCheckIn
import com.jmcomiccu.comic.DailyDay
import com.jmcomiccu.comic.Outcome
import com.jmcomiccu.comic.UserAccount
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class CheckInRepositoryTest {
    private class FakeSource : StubAccountSource() {
        var signedToday = false
        var failLoad = false
        var noEvent = false
        var checkIns = 0
        var days = emptyList<DailyDay>()
        val madeUp = mutableListOf<LocalDate>()

        override suspend fun login(username: String, password: String): Outcome<UserAccount> =
            Outcome.Ok(UserAccount(id = "7", username = username))

        override fun logout() = Unit

        override suspend fun dailyCheckIn(userId: String): Outcome<DailyCheckIn?> = when {
            failLoad -> Outcome.Err("offline")
            noEvent -> Outcome.Ok(null)
            else -> Outcome.Ok(DailyCheckIn("d1", "event", null, days, signedToday))
        }

        override suspend fun checkIn(userId: String, dailyId: String): Outcome<String> {
            checkIns++
            signedToday = true
            return Outcome.Ok("ok")
        }

        override suspend fun makeUpCheckIn(userId: String, dailyId: String, date: LocalDate): Outcome<String> {
            madeUp += date
            days = days.map { if (it.dayOfMonth == date.dayOfMonth) it.copy(signed = true) else it }
            return Outcome.Ok("made up")
        }
    }

    private val source = FakeSource()
    private val account = AccountRepository(source, MemoryTextStore())
    private val enabled = MutableStateFlow(true)
    private val store = MemoryTextStore()
    private var day = LocalDate.of(2026, 12, 7)
    private val repository = CheckInRepository(
        source = source,
        account = account,
        autoEnabled = enabled,
        autoStore = store,
        scope = CoroutineScope(Dispatchers.Unconfined),
        today = { day },
    )

    private fun signIn() = runBlocking { account.login("demo", "pw") }

    @Test
    fun checksInOnSignInAndOnlyOncePerDay() {
        signIn()
        repository.onForeground()
        repository.onForeground()

        assertEquals(1, source.checkIns)
        assertEquals("7|2026-12-07", store.read())
        assertTrue(repository.checkIn.value.automatic)
    }

    @Test
    fun checksInAgainOnTheNextDay() {
        signIn()
        day = day.plusDays(1)
        source.signedToday = false
        repository.onForeground()

        assertEquals(2, source.checkIns)
        assertEquals("7|2026-12-08", store.read())
    }

    @Test
    fun turningTheOptionOnChecksIn() {
        enabled.value = false
        signIn()
        repository.onForeground()
        assertEquals(0, source.checkIns)

        enabled.value = true
        assertEquals(1, source.checkIns)
    }

    @Test
    fun alreadySignedOrNoEventMarksTheDayWithoutARequest() {
        source.signedToday = true
        signIn()
        assertEquals(0, source.checkIns)
        assertEquals("7|2026-12-07", store.read())

        day = day.plusDays(1)
        source.noEvent = true
        repository.onForeground()
        assertEquals(0, source.checkIns)
        assertEquals("7|2026-12-08", store.read())
    }

    @Test
    fun failedLoadIsRetriedOnTheNextForeground() {
        source.failLoad = true
        signIn()
        assertEquals(0, source.checkIns)
        assertEquals(null, store.read())

        source.failLoad = false
        repository.onForeground()
        assertEquals(1, source.checkIns)
    }

    @Test
    fun makesUpOnlyUnsignedPastDays() {
        enabled.value = false
        source.days = listOf(DailyDay("5", false, false), DailyDay("6", true, false), DailyDay("7", false, false), DailyDay("8", false, false))
        signIn()

        assertNull(repository.makeUpDate(source.days[1]))
        assertNull(repository.makeUpDate(source.days[2]))
        assertNull(repository.makeUpDate(source.days[3]))
        assertEquals(LocalDate.of(2026, 12, 5), repository.makeUpDate(source.days[0]))

        repository.makeUp(source.days[0])

        assertEquals(listOf(LocalDate.of(2026, 12, 5)), source.madeUp)
        assertEquals("made up", repository.checkIn.value.message)
        assertTrue(repository.checkIn.value.info!!.days[0].signed)
    }
}
