package io.kazusa.jmcomic.core.api

import io.kazusa.jmcomic.core.crypto.AesEcbPkcs7
import io.kazusa.jmcomic.core.crypto.JmxHash
import io.kazusa.jmcomic.core.network.ApiEndpointManager
import io.kazusa.jmcomic.core.network.DefaultRetryPolicy
import io.kazusa.jmcomic.core.network.JmxApiClient
import io.kazusa.jmcomic.core.network.JmxHttpClient
import io.kazusa.jmcomic.core.protocol.ApiClock
import io.kazusa.jmcomic.core.protocol.ApiTokenProvider
import io.kazusa.jmcomic.core.protocol.JmxProtocolConstants
import io.kazusa.jmcomic.core.result.JmxResult
import kotlinx.coroutines.runBlocking
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class CommunityApiTest {
    private lateinit var server: MockWebServer

    @Before
    fun setUp() {
        server = MockWebServer()
        server.start()
    }

    @After
    fun tearDown() {
        server.shutdown()
    }

    @Test
    fun folderActionsPostTypeAndRequireOk() {
        val api = CommunityApi(createClient())
        server.enqueue(encryptedResponse("""{"status":"ok","msg":"added"}"""))
        server.enqueue(encryptedResponse("""{"status":"fail","msg":"exists"}"""))
        server.enqueue(encryptedResponse("""{"status":"ok","msg":"deleted"}"""))

        val add = runBlocking { api.addFavoriteFolder(" New ") }
        val rename = runBlocking { api.renameFavoriteFolder("7", "Other") }
        val delete = runBlocking { api.deleteFavoriteFolder("7") }

        assertTrue(add is JmxResult.Success)
        assertTrue(rename is JmxResult.Failure)
        assertTrue(delete is JmxResult.Success)
        assertEquals("type=add&folder_name=New", server.takeRequest().body.readUtf8())
        assertEquals("type=edit&folder_id=7&folder_name=Other", server.takeRequest().body.readUtf8())
        val request = server.takeRequest()
        assertEquals("/favorite_folder", request.path)
        assertEquals("type=del&folder_id=7", request.body.readUtf8())
    }

    @Test
    fun tagFavoritesReadAndUpdate() {
        val api = CommunityApi(createClient())
        server.enqueue(encryptedResponse("""{"list":[{"tag":"A"},{"tag":" B "},{"tag":""},"C"]}"""))
        server.enqueue(encryptedResponse("""{"status":"ok","msg":"removed"}"""))

        val tags = runBlocking { api.tagFavorites() }
        val removed = runBlocking { api.updateTagFavorites(listOf("A", "B", "A"), add = false) }

        assertEquals(listOf("A", "B", "C"), (tags as JmxResult.Success).value)
        assertTrue(removed is JmxResult.Success)
        assertTrue(server.takeRequest().path!!.startsWith("/tags_favorite"))
        val update = server.takeRequest()
        assertEquals("/tags_favorite_update", update.path)
        assertEquals("type=remove&tags=A%2CB", update.body.readUtf8())
    }

    @Test
    fun notificationsParseItemsAndMarkRead() {
        val api = CommunityApi(createClient())
        server.enqueue(
            encryptedResponse(
                """{"total":"2","list":[{"id":"5","type":"comic_follow","title":"T","content":"C","date":"2026-12-01","read":"0","aid":"123"},{"id":"6","read":1},{"title":"no id"}]}"""
            )
        )
        server.enqueue(encryptedResponse("""{"status":"ok"}"""))

        val page = runBlocking { api.notifications(type = "comic_follow", page = 2) }
        val mark = runBlocking { api.markNotification("5", read = true) }

        val value = (page as JmxResult.Success).value
        assertEquals(2, value.total)
        assertEquals(2, value.items.size)
        assertFalse(value.items[0].read)
        assertEquals("123", value.items[0].albumId)
        assertTrue(value.items[1].read)
        assertTrue(mark is JmxResult.Success)
        val list = server.takeRequest().path!!
        assertTrue(list.startsWith("/notifications?"))
        assertTrue(list.contains("type=comic_follow"))
        assertTrue(list.contains("page=2"))
        assertEquals("id=5&read=1", server.takeRequest().body.readUtf8())
    }

    @Test
    fun makeUpCheckInSendsDate() {
        val api = CommunityApi(createClient())
        server.enqueue(encryptedResponse("""{"msg":"補簽成功"}"""))

        val invalid = runBlocking { api.makeUpCheckIn("1", "2", "12/01") }
        val result = runBlocking { api.makeUpCheckIn("1", "2", "2026-12-01") }

        assertTrue(invalid is JmxResult.Failure)
        assertEquals("補簽成功", (result as JmxResult.Success).value.message)
        val request = server.takeRequest()
        assertEquals("/daily_chk", request.path)
        assertEquals("user_id=1&daily_id=2&date=2026-12-01", request.body.readUtf8())
    }

    private fun createClient(): JmxApiClient {
        val tokenProvider = ApiTokenProvider(
            clock = object : ApiClock {
                override fun nowSeconds(): Long = TS
            },
            versionProvider = { JmxProtocolConstants.DefaultApiVersion }
        )
        return JmxApiClient(
            JmxHttpClient(
                endpointManager = ApiEndpointManager(listOf(server.url("/").toString())),
                tokenProvider = tokenProvider,
                retryPolicy = DefaultRetryPolicy(maxAttempts = 1)
            )
        )
    }

    private fun encryptedResponse(dataJson: String): MockResponse {
        val encrypted = AesEcbPkcs7.encryptStringToBase64(
            dataJson,
            JmxHash.md5Hex("$TS${JmxProtocolConstants.DataSecret}")
        )
        return MockResponse().setResponseCode(200).setBody("""{"code":200,"data":"$encrypted"}""")
    }

    private companion object {
        const val TS = 1700566805L
    }
}
