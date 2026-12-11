package com.jmcomiccu.data.together

import java.net.InetAddress
import java.net.InetSocketAddress
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PeerLinksTest {
    private val secret = RoomSecret.random()
    private val loopback = InetAddress.getByName("127.0.0.1")
    private val network = UdpPeerNetwork(stunServers = emptyList(), localAddresses = { listOf(loopback) }, usable = { true })

    private class Events : PeerListener {
        val candidates = LinkedBlockingQueue<List<String>>()
        val states = LinkedBlockingQueue<Pair<String, String>>()

        @Volatile
        var links = emptySet<String>()

        override fun onCandidates(candidates: List<String>) {
            this.candidates += candidates
        }

        override fun onState(member: String, state: String) {
            states += member to state
        }

        override fun onLinks(members: Map<String, Long?>) {
            links = members.keys
        }
    }

    private fun waitFor(millis: Long = 5_000, check: () -> Boolean): Boolean {
        val end = System.currentTimeMillis() + millis
        while (System.currentTimeMillis() < end) {
            if (check()) return true
            Thread.sleep(20)
        }
        return check()
    }

    @Test
    fun twoMembersReachEachOtherAndShareStates() {
        val first = Events()
        val second = Events()
        val firstId = memberId(newMemberToken())
        val secondId = memberId(newMemberToken())
        val one = network.open(firstId, secret.cipher, first)
        val two = network.open(secondId, secret.cipher, second)
        try {
            val firstAt = first.candidates.poll(5, TimeUnit.SECONDS)!!
            val secondAt = second.candidates.poll(5, TimeUnit.SECONDS)!!
            assertEquals(1, firstAt.size)
            one.offer(secondId, secondAt)
            two.offer(firstId, firstAt)

            assertTrue(waitFor { first.links == setOf(secondId) && second.links == setOf(firstId) })
            one.send("sealed")
            assertEquals(firstId to "sealed", second.states.poll(5, TimeUnit.SECONDS))

            two.forget(firstId)
            assertTrue(waitFor { second.links.isEmpty() })
        } finally {
            one.close()
            two.close()
        }
    }

    @Test
    fun membersOfAnotherRoomAreIgnored() {
        val first = Events()
        val stranger = Events()
        val firstId = memberId(newMemberToken())
        val strangerId = memberId(newMemberToken())
        val one = network.open(firstId, secret.cipher, first)
        val other = network.open(strangerId, RoomSecret.random().cipher, stranger)
        try {
            val firstAt = first.candidates.poll(5, TimeUnit.SECONDS)!!
            val strangerAt = stranger.candidates.poll(5, TimeUnit.SECONDS)!!
            one.offer(strangerId, strangerAt)
            other.offer(firstId, firstAt)

            assertTrue(!waitFor(1_500) { first.links.isNotEmpty() || stranger.links.isNotEmpty() })
        } finally {
            one.close()
            other.close()
        }
    }

    @Test
    fun candidatesAreAddressLiteralsOnly() {
        val v6 = InetSocketAddress(InetAddress.getByName("2001:db8::1"), 4000)
        assertEquals("[2001:db8:0:0:0:0:0:1]:4000", formatCandidate(v6))
        assertEquals(v6, parseCandidate(formatCandidate(v6)))
        assertEquals(InetSocketAddress(InetAddress.getByName("192.168.1.9"), 5000), parseCandidate("192.168.1.9:5000"))
        listOf("example.com:80", "127.0.0.1:80", "[::1]:80", "10.0.0.2:0", "224.0.0.1:80", "[fe80::1]:80", "1.2.3.4").forEach {
            assertNull(it, parseCandidate(it))
        }
    }

    @Test
    fun stunAnswersGiveThePublicAddress() {
        val id = ByteArray(12) { it.toByte() }
        val request = stunRequest(id)
        assertEquals(20, request.size)
        val answer = byteArrayOf(0x01, 0x01, 0x00, 0x0C) + request.copyOfRange(4, 20) +
            byteArrayOf(0x00, 0x20, 0x00, 0x08, 0x00, 0x01, 0x32, 0x9A.toByte(), 0x20, 0x10, 0xA7.toByte(), 0x46)

        val (answered, address) = readStunAnswer(answer)!!

        assertTrue(answered.contentEquals(id))
        assertEquals(InetSocketAddress(InetAddress.getByName("1.2.3.4"), 5000), address)
        assertNull(readStunAnswer(request))
    }
}
