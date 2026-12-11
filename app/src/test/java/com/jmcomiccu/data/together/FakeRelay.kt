package com.jmcomiccu.data.together

import kotlinx.serialization.json.Json

/** In-memory relay with the rules of the server that matter to the client. */
internal class FakeRelay : RoomTransport {
    private val json = Json {
        ignoreUnknownKeys = true
        explicitNulls = false
        encodeDefaults = true
    }

    class Connection(val member: String, val listener: RoomSocketListener) {
        var state: String? = null
        val received = mutableListOf<ClientFrame>()
    }

    val connections = mutableListOf<Connection>()
    val messages = mutableListOf<MessageEntry>()
    var host: String? = null
    var info: String? = null
    var refusal: String? = null
    var offline = false
    var dropMessages = false
    var attempts = 0

    override fun connect(roomId: String, token: String, create: Boolean, after: Long, listener: RoomSocketListener): RoomSocket {
        attempts++
        val member = memberId(token)
        val connection = Connection(member, listener)
        val refused = refusal ?: "missing".takeIf { host == null && !create }
        if (offline || refused != null) {
            listener.onEnd(null, refused.takeUnless { offline })
        } else {
            if (create) host = host ?: member
            connections += connection
            val entries = connections.map { MemberEntry(it.member, true, it.state) }
            push(connection, ServerFrame(t = "welcome", host = host!!, info = info, members = entries, msgs = messages.filter { it.s > after }))
            broadcast(ServerFrame(t = "join", m = member), connection)
        }
        return object : RoomSocket {
            override fun send(text: String): Boolean {
                if (connection !in connections) return false
                if (text == "ping") {
                    listener.onText("pong")
                    return true
                }
                receive(connection, json.decodeFromString(ClientFrame.serializer(), text))
                return true
            }

            override fun close() {
                if (connections.remove(connection)) broadcast(ServerFrame(t = "drop", m = member))
            }
        }
    }

    fun connection(member: String): Connection = connections.last { it.member == member }

    /** Breaks the connection of [member] without a close code. */
    fun cut(member: String) {
        val connection = connection(member)
        connections -= connection
        connection.listener.onEnd(null, null)
        broadcast(ServerFrame(t = "drop", m = member))
    }

    private fun receive(from: Connection, frame: ClientFrame) {
        from.received += frame
        when (frame.t) {
            "info" -> {
                info = frame.d
                broadcast(ServerFrame(t = "info", d = frame.d!!), from)
            }
            "state" -> {
                from.state = frame.d
                broadcast(ServerFrame(t = "state", m = from.member, d = frame.d!!), from)
            }
            "msg" -> if (!dropMessages) {
                val known = messages.firstOrNull { it.id == frame.id }
                val entry = known ?: MessageEntry(messages.size + 1L, from.member, frame.id!!, frame.d!!, 0).also(messages::add)
                val echo = ServerFrame(t = "msg", s = entry.s, m = entry.m, id = entry.id, d = entry.d)
                if (known != null) push(from, echo) else broadcast(echo)
            }
            "lock" -> broadcast(ServerFrame(t = "lock", on = frame.on == true))
            "kick" -> close(frame.m!!, RoomCloseCode.Kicked)
            "leave" -> {
                connections -= from
                if (from.member == host) {
                    host = null
                    connections.toList().forEach { close(it.member, RoomCloseCode.RoomClosed) }
                } else {
                    broadcast(ServerFrame(t = "leave", m = from.member))
                }
            }
        }
    }

    private fun close(member: String, code: Int) {
        val connection = connection(member)
        connections -= connection
        connection.listener.onEnd(code, null)
        if (code == RoomCloseCode.Kicked) broadcast(ServerFrame(t = "leave", m = member))
    }

    private fun broadcast(frame: ServerFrame, except: Connection? = null) =
        connections.toList().forEach { if (it !== except) push(it, frame) }

    private fun push(to: Connection, frame: ServerFrame) =
        to.listener.onText(json.encodeToString(ServerFrame.serializer(), frame))
}
