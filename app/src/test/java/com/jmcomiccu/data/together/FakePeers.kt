package com.jmcomiccu.data.together

/** In-memory [PeerNetwork]; members are linked while [linked] is set and both have offered each other. */
internal class FakePeers : PeerNetwork {
    inner class Channel(val member: String, val listener: PeerListener) : PeerChannel {
        val offered = HashSet<String>()
        var sent = 0
        var open = true
        var eager = false

        override fun offer(member: String, candidates: List<String>) {
            offered += member
            relink()
        }

        override fun forget(member: String) {
            offered -= member
            relink()
        }

        override fun send(state: String) {
            sent++
            links(this).forEach { it.listener.onState(member, state) }
        }

        override fun refresh() = Unit

        override fun keepTrying(on: Boolean) {
            eager = on
        }

        override fun close() {
            open = false
            channels -= this
            relink()
        }
    }

    val channels = mutableListOf<Channel>()
    var linked = true
        set(value) {
            field = value
            relink()
        }

    /** Round trip reported for every link. */
    var rtt: Long? = null
        set(value) {
            field = value
            relink()
        }

    private val published = HashMap<Channel, Map<String, Long?>>()

    override fun open(selfId: String, cipher: RoomCipher, listener: PeerListener): PeerChannel =
        Channel(selfId, listener).also {
            channels += it
            listener.onCandidates(listOf("[2001:db8::${channels.size}]:4000"))
        }

    fun channel(member: String): Channel = channels.last { it.member == member }

    private fun links(channel: Channel): List<Channel> =
        if (!linked || !channel.open) emptyList() else channels.filter { it !== channel && it.member in channel.offered && channel.member in it.offered }

    private fun relink() {
        channels.forEach { channel ->
            val now = links(channel).associate { it.member to rtt }
            if (published[channel] != now) {
                published[channel] = now
                channel.listener.onLinks(now)
            }
        }
    }
}
