package com.jmcomiccu.data.together

import com.jmcomiccu.data.MemoryTextStore
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class TogetherRepositoryTest {
    private val relay = FakeRelay()
    private val book = RoomBook("100", "书名", "11")

    private fun TestScope.device(
        name: String,
        saved: MemoryTextStore = MemoryTextStore(),
        transport: RoomTransport = relay,
        peers: PeerNetwork? = null,
        route: RoomRoute = RoomRoute.Auto,
    ) = TogetherRepository(transport, saved, MemoryTextStore(name), backgroundScope, peers, MemoryTextStore(route.name)) {
        testScheduler.currentTime
    }

    private suspend fun TestScope.pair(peers: PeerNetwork? = null): Pair<TogetherRepository, TogetherRepository> {
        val host = device("甲", peers = peers)
        val guest = device("乙", peers = peers)
        host.create(book, ReadingSpot("11", 4))
        guest.join(host.room.value!!.code)
        runCurrent()
        return host to guest
    }

    private val TogetherRepository.state get() = room.value!!

    @Test
    fun guestLandsOnThePageOfTheHost() = runTest {
        val host = device("甲")
        assertTrue(host.create(book, ReadingSpot("11", 4)) is EnterResult.Entered)
        runCurrent()

        val entered = device("乙").let { guest -> guest.join("邀请码 ${host.state.code}").also { runCurrent() } }

        assertEquals(EnterResult.Entered(book, ReadingSpot("11", 4)), entered)
        assertEquals(listOf("甲", "乙"), host.state.members.map { it.name })
        assertTrue(host.state.isHost)
    }

    @Test
    fun nothingReadableReachesTheRelay() = runTest {
        val (host, guest) = pair()
        guest.comment("悄悄话", ReadingSpot("11", 4))
        runCurrent()

        val sent = relay.connections.flatMap { it.received }.joinToString { it.toString() } + relay.info
        listOf("悄悄话", "书名", "甲", "乙", "albumId").forEach { assertFalse(it, it in sent) }
        assertEquals("悄悄话", host.state.comments.single().text)
    }

    @Test
    fun pageTurnsAreSharedAtALimitedRate() = runTest {
        val (host, guest) = pair()
        advanceTimeBy(1_000)
        val before = relay.connection(host.state.selfId).received.count { it.t == "state" }

        (5..20).forEach { page ->
            host.report("100", ReadingSpot("11", page))
            advanceTimeBy(50)
        }
        advanceTimeBy(1_000)

        val sent = relay.connection(host.state.selfId).received.count { it.t == "state" } - before
        assertTrue("$sent states", sent in 2..4)
        assertEquals(ReadingSpot("11", 20), guest.state.member(host.state.selfId)?.spot)
    }

    @Test
    fun aFollowerGetsThePlaceInsideThePage() = runTest {
        val (host, guest) = pair()
        assertNull(guest.lead.value)
        guest.follow(host.state.selfId)
        advanceTimeBy(1_000)
        assertEquals(ReadingPlace(ReadingSpot("11", 4)), guest.lead.value)
        val before = relay.connection(host.state.selfId).received.count { it.t == "state" }

        (0..99).forEach { step ->
            host.report("100", ReadingSpot("11", 5), step / 100f)
            advanceTimeBy(10)
            if (step == 50) assertTrue("${guest.lead.value}", guest.lead.value!!.share!! >= 0.4f)
        }
        advanceTimeBy(100)

        val sent = relay.connection(host.state.selfId).received.count { it.t == "state" } - before
        assertTrue("$sent states", sent in 12..18)
        assertEquals(ReadingPlace(ReadingSpot("11", 5), 0.99f), guest.lead.value)
        guest.follow(null)
        runCurrent()
        assertNull(guest.lead.value)
    }

    @Test
    fun aPendingPageDoesNotHoldBackTheFastUpdates() = runTest {
        val (host, guest) = pair()
        guest.follow(host.state.selfId)
        advanceTimeBy(1_000)
        host.report("100", ReadingSpot("11", 5))
        advanceTimeBy(10)
        host.report("100", ReadingSpot("11", 6))
        host.report("100", ReadingSpot("11", 6), 0.5f)
        advanceTimeBy(70)

        assertEquals(ReadingPlace(ReadingSpot("11", 6), 0.5f), guest.lead.value)
    }

    @Test
    fun directLinksCarryTheFastUpdatesAndTheRelayGetsTheLastOne() = runTest {
        val peers = FakePeers()
        val (host, guest) = pair(peers)
        guest.follow(host.state.selfId)
        advanceTimeBy(1_000)
        val hostId = host.state.selfId
        assertTrue(host.state.member(guest.state.selfId)!!.direct)
        assertTrue(guest.state.member(hostId)!!.direct)
        val relayed = relay.connection(hostId).received.count { it.t == "state" }
        val direct = peers.channel(hostId).sent

        (0..99).forEach { step ->
            host.report("100", ReadingSpot("11", 5), step / 100f)
            advanceTimeBy(10)
        }
        assertEquals(ReadingPlace(ReadingSpot("11", 5), 0.99f), guest.lead.value)
        advanceTimeBy(1_000)

        val viaRelay = relay.connection(hostId).received.count { it.t == "state" } - relayed
        val viaPeers = peers.channel(hostId).sent - direct
        assertTrue("$viaRelay relayed", viaRelay in 2..5)
        assertTrue("$viaPeers direct", viaPeers in 12..20)
        val third = device("丙")
        third.join(host.state.code)
        runCurrent()
        assertEquals(ReadingSpot("11", 5), third.state.member(hostId)?.spot)
    }

    @Test
    fun withoutADirectLinkTheRelayCarriesEverything() = runTest {
        val peers = FakePeers()
        val (host, guest) = pair(peers)
        guest.follow(host.state.selfId)
        advanceTimeBy(1_000)
        peers.linked = false
        runCurrent()
        assertFalse(guest.state.member(host.state.selfId)!!.direct)
        val before = relay.connection(host.state.selfId).received.count { it.t == "state" }

        (0..99).forEach { step ->
            host.report("100", ReadingSpot("11", 5), step / 100f)
            advanceTimeBy(10)
        }
        advanceTimeBy(100)

        val sent = relay.connection(host.state.selfId).received.count { it.t == "state" } - before
        assertTrue("$sent states", sent in 12..18)
        assertEquals(ReadingPlace(ReadingSpot("11", 5), 0.99f), guest.lead.value)
    }

    @Test
    fun theCloudRouteOpensNoDirectLinks() = runTest {
        val peers = FakePeers()
        val host = device("甲", peers = peers, route = RoomRoute.Cloud)
        val guest = device("乙", peers = peers)
        host.create(book, ReadingSpot("11", 4))
        guest.join(host.state.code)
        advanceTimeBy(1_000)
        val hostId = host.state.selfId
        val guestId = guest.state.selfId
        assertEquals(RoomRoute.Cloud, host.route.value)
        assertEquals(listOf(guestId), peers.channels.map { it.member })
        assertFalse(guest.state.member(hostId)!!.direct)

        host.setRoute(RoomRoute.Auto)
        advanceTimeBy(1_000)
        assertTrue(guest.state.member(hostId)!!.direct)
        assertTrue(host.state.member(guestId)!!.direct)

        host.setRoute(RoomRoute.Cloud)
        advanceTimeBy(1_000)
        assertEquals(listOf(guestId), peers.channels.map { it.member })
        assertFalse(guest.state.member(hostId)!!.direct)
        assertFalse(host.state.member(guestId)!!.direct)
        assertFalse(hostId in peers.channel(guestId).offered)
    }

    @Test
    fun autoLeavesASlowDirectLinkAndDirectKeepsIt() = runTest {
        val peers = FakePeers()
        val (host, guest) = pair(peers)
        guest.follow(host.state.selfId)
        peers.rtt = 500
        advanceTimeBy(4_000)
        val hostId = host.state.selfId
        assertFalse(host.state.member(guest.state.selfId)!!.direct)
        val before = relay.connection(hostId).received.count { it.t == "state" }

        (0..99).forEach { step ->
            host.report("100", ReadingSpot("11", 5), step / 100f)
            advanceTimeBy(10)
        }
        advanceTimeBy(100)
        val sent = relay.connection(hostId).received.count { it.t == "state" } - before
        assertTrue("$sent states", sent in 12..18)

        host.setRoute(RoomRoute.Direct)
        runCurrent()
        assertTrue(host.state.member(guest.state.selfId)!!.direct)
        assertTrue(peers.channel(hostId).eager)
    }

    @Test
    fun anOlderStateDoesNotReplaceANewerOne() = runTest {
        val peers = FakePeers()
        val (host, guest) = pair(peers)
        advanceTimeBy(1_000)
        val hostId = host.state.selfId
        val stale = relay.connection(hostId).state!!
        host.report("100", ReadingSpot("11", 9))
        advanceTimeBy(1_000)
        assertEquals(ReadingSpot("11", 9), guest.state.member(hostId)?.spot)

        peers.channel(guest.state.selfId).listener.onState(hostId, stale)
        runCurrent()

        assertEquals(ReadingSpot("11", 9), guest.state.member(hostId)?.spot)
    }

    @Test
    fun otherAlbumsAreNotShared() = runTest {
        val (host, guest) = pair()
        host.report("999", ReadingSpot("77", 3))
        advanceTimeBy(1_000)

        assertEquals(ReadingSpot("11", 4), guest.state.member(host.state.selfId)?.spot)
    }

    @Test
    fun reconnectsAndCatchesUpWithoutDuplicates() = runTest {
        val (host, guest) = pair()
        val spot = ReadingSpot("11", 4)
        guest.comment("一", spot)
        runCurrent()
        relay.cut(guest.state.selfId)
        runCurrent()
        assertEquals(RoomLink.Reconnecting, guest.state.link)
        assertFalse(host.state.member(guest.state.selfId)!!.online)

        host.comment("二", spot)
        guest.comment("三", spot)
        runCurrent()
        assertTrue(guest.state.comments.last().pending)
        advanceTimeBy(1_000)

        assertEquals(RoomLink.Online, guest.state.link)
        assertEquals(setOf("一", "二", "三"), guest.state.comments.map { it.text }.toSet())
        assertEquals(listOf("一", "二", "三"), host.state.comments.map { it.text })
        assertTrue(guest.state.comments.none { it.pending })
    }

    @Test
    fun aCommentWithoutConfirmationIsSentOnceMore() = runTest {
        val (host, guest) = pair()
        relay.dropMessages = true
        guest.comment("丢失", ReadingSpot("11", 4))
        runCurrent()
        relay.dropMessages = false
        relay.cut(guest.state.selfId)
        advanceTimeBy(1_000)

        assertEquals(listOf("丢失"), host.state.comments.map { it.text })
        assertFalse(guest.state.comments.single().pending)
    }

    @Test
    fun membersCannotFollowEachOtherInACircle() = runTest {
        val (host, guest) = pair()
        guest.follow(host.state.selfId)
        runCurrent()
        host.follow(guest.state.selfId)
        runCurrent()
        assertNull(host.state.following)
        assertEquals(host.state.selfId, host.state.member(guest.state.selfId)?.following)

        guest.follow(null)
        runCurrent()
        host.follow(guest.state.selfId)
        guest.follow(host.state.selfId)
        runCurrent()
        assertEquals(1, listOf(host, guest).count { it.state.following != null })
    }

    @Test
    fun simultaneousFollowingIsResolvedByOneSide() {
        val members = listOf(RoomMember("a", following = "b"), RoomMember("b", following = "c"), RoomMember("c", following = "a"), RoomMember("d", following = "a"))

        assertEquals(setOf("a", "b", "c"), followChain(members, "a"))
        assertEquals(setOf("d", "a", "b", "c"), followChain(members, "d"))
    }

    @Test
    fun kickedMemberIsToldAndForgetsTheRoom() = runTest {
        val (host, guest) = pair()
        val end = async { guest.ends.first() }
        runCurrent()
        host.kick(guest.state.selfId)
        runCurrent()

        assertEquals(RoomEnd.Kicked, end.await())
        assertNull(guest.room.value)
        assertNull(guest.saved.value)
        assertEquals(1, host.state.members.size)
    }

    @Test
    fun theRoomEndsForEveryoneWhenTheHostLeaves() = runTest {
        val (host, guest) = pair()
        val end = async { guest.ends.first() }
        runCurrent()
        host.leave()
        runCurrent()

        assertEquals(RoomEnd.Closed, end.await())
        assertNull(host.room.value)
        assertNull(host.saved.value)
    }

    @Test
    fun hostReturnsAfterARestartWithTheSameIdentity() = runTest {
        val store = MemoryTextStore()
        val first = device("甲", store)
        first.create(book, ReadingSpot("11", 4))
        val id = first.state.selfId
        relay.connections.clear()

        val second = device("甲", store)
        assertEquals("书名", second.saved.value?.title)
        assertEquals(EnterResult.Entered(book, null), second.resume())
        assertEquals(id, second.state.selfId)
        assertTrue(second.state.isHost)
    }

    @Test
    fun refusalsAndBadCodesAreReported() = runTest {
        val device = device("乙")
        val code = RoomSecret.random().code
        assertEquals(EnterResult.BadCode, device.join("hello"))
        assertEquals(EnterResult.Failed(RoomEnd.Missing), device.join(code))
        relay.refusal = "full"
        assertEquals(EnterResult.Failed(RoomEnd.Full), device.join(code))
        relay.refusal = "paused"
        assertEquals(EnterResult.Failed(RoomEnd.Paused), device.join(code))
        relay.refusal = null
        relay.offline = true
        assertEquals(EnterResult.Failed(RoomEnd.Unreachable), device.join(code))
        assertNull(device.room.value)
    }

    @Test
    fun staysOfflineInTheBackgroundAndReturnsAtOnce() = runTest {
        val (_, guest) = pair()
        guest.onBackground()
        advanceTimeBy(60_000)
        assertEquals(RoomLink.Online, guest.state.link)
        advanceTimeBy(120_000)
        assertEquals(RoomLink.Reconnecting, guest.state.link)
        val attempts = relay.attempts
        advanceTimeBy(600_000)
        assertEquals(attempts, relay.attempts)

        guest.onForeground()
        runCurrent()
        assertEquals(RoomLink.Online, guest.state.link)
    }

    @Test
    fun commentsAheadStayHidden() {
        fun comment(id: String, member: String, chapter: String, page: Int) =
            RoomComment(id, member, "", id, ReadingSpot(chapter, page), 0)
        val comments = listOf(
            comment("before", "other", "1", 30),
            comment("reached", "other", "2", 5),
            comment("ahead", "other", "2", 6),
            comment("mine", "self", "2", 9),
            comment("later", "other", "3", 0),
        )

        val visible = visibleComments(comments, "self", mapOf("2" to 5), listOf("1", "2", "3"), "2")

        assertEquals(listOf("before", "reached", "mine"), visible.map { it.id })
    }

    /** Runs against a real relay when the TOGETHER_RELAY environment variable holds its address. */
    @Test
    fun worksWithARealRelay() {
        val url = System.getenv("TOGETHER_RELAY") ?: return
        LiveRoomCheck(url).run()
    }

    @Test
    fun memberIdsAreStable() {
        val token = newMemberToken()
        assertEquals(43, token.length)
        assertNotNull(memberId(token))
        assertEquals(memberId(token), memberId(token))
    }
}
