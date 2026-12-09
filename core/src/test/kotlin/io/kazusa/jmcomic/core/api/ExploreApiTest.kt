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

class ExploreApiTest {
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

    private fun <T> JmxResult<T>.value(): T = (this as JmxResult.Success).value

    @Test
    fun hotTagsLatestAndSerialization() {
        val api = ExploreApi(createClient())
        server.enqueue(encryptedResponse("""["A"," B ","",{"tag":"C"},"A"]"""))
        server.enqueue(encryptedResponse("""[{"id":"1","name":"One","author":"X","image":"i.jpg"},{"name":"no id"}]"""))
        server.enqueue(encryptedResponse("""{"total":"3","list":[{"id":"9","name":"Nine"}]}"""))

        assertEquals(listOf("A", "B", "C"), runBlocking { api.hotTags() }.value())
        val latest = runBlocking { api.latest(2) }.value()
        assertEquals(listOf("1"), latest.content.map { it.id })
        val serial = runBlocking { api.serialization("manga", 3, 1) }.value()
        assertEquals(listOf("9"), serial.content.map { it.id })

        assertTrue(server.takeRequest().path!!.startsWith("/hot_tags"))
        assertTrue(server.takeRequest().path!!.startsWith("/latest?page=2"))
        assertTrue(server.takeRequest().path!!.startsWith("/serialization?type=manga&date=3&page=1"))
    }

    @Test
    fun trackingListToggleAndUnread() {
        val api = ExploreApi(createClient())
        server.enqueue(encryptedResponse("""{"totalCnt":"2","item":[{"id":"5","name":"Five","image":"c.jpg","update_at":"1700000000"},{"name":"x"}]}"""))
        server.enqueue(encryptedResponse("\"已追蹤\""))
        server.enqueue(encryptedResponse("""{"comic_follow":2,"site_notice":"1"}"""))

        val page = runBlocking { api.trackedAlbums(1) }.value()
        assertEquals(2, page.total)
        assertEquals(TrackedAlbum("5", "Five", "c.jpg", 1_700_000_000L), page.items.single())
        assertEquals("已追蹤", runBlocking { api.toggleTracking("5") }.value())
        assertEquals(UnreadCounts(2, 1), runBlocking { api.unreadCounts() }.value())

        val list = server.takeRequest()
        assertEquals("POST", list.method)
        assertEquals("/album_tracking", list.path)
        assertEquals("page=1", list.body.readUtf8())
        assertEquals("id=5", server.takeRequest().body.readUtf8())
        assertTrue(server.takeRequest().path!!.startsWith("/notifications/unreadCount"))
    }

    @Test
    fun tagBlockReadsSettingAndSavesJson() {
        val api = ExploreApi(createClient())
        server.enqueue(encryptedResponse("""{"tag_list":[{"tag":"A","blocked":true},{"tag":"B","blocked":0}],"editable":1,"level_ok":1,"level":9,"lock_reason":""}"""))
        server.enqueue(MockResponse().setResponseCode(200).setBody("""{"code":200,"data":{"msg":"saved"}}"""))

        val setting = runBlocking { api.tagBlock() }.value()
        assertEquals(listOf(BlockTag("A", true), BlockTag("B", false)), setting.tags)
        assertTrue(setting.editable)
        assertTrue(setting.unlocked)
        assertEquals(null, setting.lockReason)

        runBlocking { api.saveTagBlock(listOf("A", "C", "A")) }
        assertTrue(server.takeRequest().path!!.startsWith("/tag_block?action=form"))
        val save = server.takeRequest()
        assertEquals("POST", save.method)
        assertTrue(save.getHeader("Content-Type")!!.startsWith("application/json"))
        assertEquals("""{"tags":["A","C"]}""", save.body.readUtf8())
    }

    @Test
    fun novelsAndChapters() {
        val api = ExploreApi(createClient())
        server.enqueue(encryptedResponse("""{"total":"1","list":[{"id":"3","name":"Novel","author":"W","image":"n.jpg","last_chapter_title":"Ch 2"}]}"""))
        server.enqueue(encryptedResponse("""{"id":"3","name":"Novel","tags":["a"],"series":[{"NCID":"32","title":"Two","sort":"2"},{"NCID":"31","title":"One","sort":"1","new":true}],"related_list":[{"id":"4","name":"Other"}]}"""))
        server.enqueue(encryptedResponse("""{"name":"One","content":"<p>Hello</p>"}"""))

        assertEquals("Ch 2", runBlocking { api.novels(1, "") }.value().items.single().lastChapter)
        val detail = runBlocking { api.novel("3") }.value()
        assertEquals(listOf("31", "32"), detail.chapters.map { it.id })
        assertTrue(detail.chapters.first().isNew)
        assertEquals(listOf("4"), detail.related.map { it.id })
        assertEquals("<p>Hello</p>", runBlocking { api.novelChapter("31") }.value().content)

        assertTrue(server.takeRequest().path!!.startsWith("/novels?page=1"))
        assertTrue(server.takeRequest().path!!.startsWith("/novel?nid=3"))
        assertTrue(server.takeRequest().path!!.startsWith("/novelchapters?ncid=31"))
    }

    @Test
    fun pathSuffixRoutesAndCreatorPayload() {
        val api = ExploreApi(createClient())
        server.enqueue(encryptedResponse("""{"download_url":"https://x/a.zip","fileSize":"12 MB","title":"A"}"""))
        server.enqueue(encryptedResponse("""{"status":200,"data":{"total":"1","content":[{"id":"8","author_name":"Maker","author_avatar":"a.png"}]}}"""))

        assertEquals("https://x/a.zip", runBlocking { api.albumArchive("123") }.value().url)
        val creators = runBlocking { api.creators(1, "") }.value()
        assertEquals("Maker", creators.items.single().name)

        assertTrue(server.takeRequest().path!!.startsWith("/album_download_2/123"))
        assertFalse(server.takeRequest().path!!.contains("search_query=&"))
    }

    @Test
    fun registerAndCommentDeletePostForms() {
        val api = ExploreApi(createClient())
        server.enqueue(encryptedResponse("""{"status":"ok","msg":"sent"}"""))
        server.enqueue(encryptedResponse("""{"status":"ok","msg":"deleted"}"""))

        assertEquals("ok", runBlocking { api.register("u", "u@x.y", "pw", "Male") }.value().status)
        assertEquals("deleted", runBlocking { api.deleteComment("41", "9") }.value().message)

        assertEquals("username=u&email=u%40x.y&password=pw&password_confirm=pw&gender=Male", server.takeRequest().body.readUtf8())
        val delete = server.takeRequest()
        assertEquals("/comment_delete", delete.path)
        assertEquals("comment_id=41&aid=9", delete.body.readUtf8())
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
