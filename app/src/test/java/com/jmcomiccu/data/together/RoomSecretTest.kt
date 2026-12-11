package com.jmcomiccu.data.together

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Test

class RoomSecretTest {
    /** Values produced by the smoke script of the relay. */
    @Test
    fun matchesTheReferenceImplementation() {
        val secret = RoomSecret.find("008J4CT4ANK7F24S")!!
        val member = memberId("A".repeat(43))

        assertEquals("008J-4CT4-ANK7-F24S", secret.code)
        assertEquals("164402104f4d7e488cd2c04e1aa11802", secret.roomId)
        assertEquals("0f007385b6f9d4b7", member)
        assertEquals(
            "{\"x\":\"你好\"}",
            secret.cipher.open("msg", member, "AAECAwQFBgcICQoLa6r3zPwtcK6aeeCfHgUQQYeX_0eOa8jePTueEA6h"),
        )
    }

    @Test
    fun codesRoundTripAndForgiveTyping() {
        repeat(200) {
            val secret = RoomSecret.random()
            assertEquals(secret.roomId, RoomSecret.find(secret.code)?.roomId)
            assertEquals(secret.roomId, RoomSecret.find(secret.code.lowercase().replace("-", " "))?.roomId)
            assertEquals(secret.roomId, RoomSecret.find(secret.code.replace('0', 'O').replace('1', 'l'))?.roomId)
        }
    }

    @Test
    fun findsTheCodeInsideASharedMessage() {
        val secret = RoomSecret.random()

        assertEquals(secret.roomId, RoomSecret.find("来 JMComicCu 一起看，邀请码：${secret.code}（24 小时内有效）")?.roomId)
        assertNull(RoomSecret.find("没有邀请码"))
        assertNull(RoomSecret.find(secret.code.dropLast(1)))
        assertNull(RoomSecret.find(secret.code + "A"))
    }

    @Test
    fun invitesOnTheClipboardAreMatchedStrictly() {
        val code = "008J-4CT4-ANK7-F24S"

        assertEquals(code, RoomSecret.findInvite("来 JMComicCu 一起看，邀请码：$code\n复制这段文字")?.code)
        listOf("6222-0212-3456-7890", "008J4CT4ANK7F24S", code.lowercase(), "$code-9999", "https://a.b/x$code", "").forEach {
            assertNull(it, RoomSecret.findInvite(it))
        }
    }

    @Test
    fun payloadsAreBoundToKindAuthorAndRoom() {
        val cipher = RoomSecret.random().cipher
        val sealed = cipher.seal("msg", "a", "text")

        assertEquals("text", cipher.open("msg", "a", sealed))
        assertNull(cipher.open("state", "a", sealed))
        assertNull(cipher.open("msg", "b", sealed))
        assertNull(RoomSecret.random().cipher.open("msg", "a", sealed))
        assertNull(cipher.open("msg", "a", "not a payload"))
        assertNotEquals(sealed, cipher.seal("msg", "a", "text"))
    }
}
