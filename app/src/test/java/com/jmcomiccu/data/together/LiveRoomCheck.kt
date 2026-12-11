package com.jmcomiccu.data.together

import com.jmcomiccu.data.MemoryTextStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import kotlin.math.roundToInt

/** Two devices reading together through the relay at [url]. */
internal class LiveRoomCheck(private val url: String) {
    private val scopes = mutableListOf<CoroutineScope>()

    private fun device(name: String): TogetherRepository {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default.limitedParallelism(1)).also(scopes::add)
        return TogetherRepository(WebSocketRoomTransport(url), MemoryTextStore(), MemoryTextStore(name), scope)
    }

    private suspend fun TogetherRepository.until(what: String, condition: (TogetherRoom) -> Boolean): TogetherRoom =
        withTimeout(15_000) { room.filterNotNull().first(condition) }.also { println("ok   $what") }

    fun run() = runBlocking {
        val host = device("甲")
        val guest = device("乙")
        val book = RoomBook("100", "书名", "11")
        assertTrue(host.create(book, ReadingSpot("11", 4)) is EnterResult.Entered)
        host.until("host online") { it.link == RoomLink.Online }
        val entered = guest.join(host.room.value!!.code)
        assertTrue("$entered", entered is EnterResult.Entered && entered.book == book)
        val hostId = host.room.value!!.selfId
        val guestId = guest.room.value!!.selfId
        guest.until("guest sees the page of the host") { it.member(hostId)?.spot == ReadingSpot("11", 4) }
        host.report("100", ReadingSpot("11", 9))
        guest.until("guest sees the next page") { it.member(hostId)?.spot?.page == 9 }
        guest.comment("你好 👋", ReadingSpot("11", 9))
        host.until("host reads the comment") { it.comments.singleOrNull()?.text == "你好 👋" }
        guest.until("comment is confirmed") { it.comments.singleOrNull()?.pending == false }
        host.setLocked(true)
        guest.until("room is locked") { it.locked }
        assertEquals(EnterResult.Failed(RoomEnd.Locked), device("丙").join(host.room.value!!.code))
        guest.follow(hostId)
        host.until("host sees the follower") { it.member(guestId)?.following == hostId }
        val sentAt = LongArray(60)
        val delays = mutableListOf<Long>()
        val arrivals = scopes[1].launch {
            guest.lead.collect { place ->
                val step = place?.share?.let { (it * 100).roundToInt() } ?: return@collect
                delays += (System.nanoTime() - sentAt[step]) / 1_000_000
            }
        }
        repeat(sentAt.size) { step ->
            sentAt[step] = System.nanoTime()
            host.report("100", ReadingSpot("11", 10), step / 100f)
            delay(70)
        }
        withTimeout(15_000) { guest.lead.first { it?.share == 0.59f } }
        arrivals.cancel()
        println("ok   ${delays.size} of ${sentAt.size} places, delay median ${delays.sorted()[delays.size / 2]} ms, max ${delays.max()} ms")
        host.leave()
        withTimeout(15_000) { guest.room.first { it == null } }
        println("ok   room ended for the guest")
        scopes.forEach { it.cancel() }
    }
}
