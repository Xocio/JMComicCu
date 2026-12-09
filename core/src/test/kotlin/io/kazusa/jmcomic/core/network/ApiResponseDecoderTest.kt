package io.kazusa.jmcomic.core.network

import io.kazusa.jmcomic.core.crypto.AesEcbPkcs7
import io.kazusa.jmcomic.core.crypto.JmxHash
import io.kazusa.jmcomic.core.protocol.JmxProtocolConstants
import io.kazusa.jmcomic.core.result.JmxError
import io.kazusa.jmcomic.core.result.JmxResult
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ApiResponseDecoderTest {
    @Test
    fun retainsLenientEnvelopeParsingAndLeavesQuotedApostrophesUntouched() {
        val result = ApiResponseDecoder().decodePlainEnvelope("""{
            // Legacy wire responses may use JavaScript-style quoting.
            code: '200', data: {name: 'it\'s a book', caption: "don't change \\"},
        }""")
        assertTrue(result.toString(), result is JmxResult.Success)
        val data = (result as JmxResult.Success).value.data!!.jsonObject
        assertEquals("it's a book", data.getValue("name").jsonPrimitive.content)
        assertEquals("don't change \\", data.getValue("caption").jsonPrimitive.content)
    }

    @Test
    fun encryptedEnvelopeDecodesEncryptedStringData() {
        val ts = 1700566805L
        val encrypted = encryptData(ts, """{"name":"demo"}""")

        val result = ApiResponseDecoder().decodeEncryptedEnvelope("""{"code":200,"data":"$encrypted"}""", ts)

        assertTrue(result is JmxResult.Success)
        val envelope = (result as JmxResult.Success).value
        assertEquals("demo", envelope.data!!.jsonObject.getValue("name").jsonPrimitive.content)
    }

    @Test
    fun encryptedEnvelopeAcceptsAlreadyPlainObjectData() {
        val result = ApiResponseDecoder().decodeEncryptedEnvelope(
            """{"code":200,"data":{"name":"plain"}}""",
            tokenTimestampSeconds = 1L
        )

        assertTrue(result is JmxResult.Success)
        val envelope = (result as JmxResult.Success).value
        assertEquals("plain", envelope.data!!.jsonObject.getValue("name").jsonPrimitive.content)
    }

    @Test
    fun encryptedEnvelopeAcceptsAlreadyPlainArrayData() {
        val result = ApiResponseDecoder().decodeEncryptedEnvelope(
            """{"code":200,"data":[{"id":"1"}]}""",
            tokenTimestampSeconds = 1L
        )

        assertTrue(result is JmxResult.Success)
        val envelope = (result as JmxResult.Success).value
        assertEquals("1", envelope.data!!.jsonArray[0].jsonObject.getValue("id").jsonPrimitive.content)
    }

    @Test
    fun plainEnvelopeAcceptsStatusAliasAndMessageFields() {
        val result = ApiResponseDecoder().decodePlainEnvelope(
            """{"status_code":403,"message":"denied","data":{"ignored":true}}"""
        )

        assertTrue(result is JmxResult.Success)
        val envelope = (result as JmxResult.Success).value
        assertEquals(403, envelope.code)
        assertEquals("denied", envelope.errorMessage)
    }

    @Test
    fun encryptedEnvelopeToleratesLeadingNoiseBeforeJson() {
        val ts = 1700566805L
        val encrypted = encryptData(ts, """{"name":"noisy"}""")
        val result = ApiResponseDecoder().decodeEncryptedEnvelope(
            body = """garbage prefix {"code":200,"data":"$encrypted"}""",
            tokenTimestampSeconds = ts
        )

        assertTrue(result is JmxResult.Success)
        val envelope = (result as JmxResult.Success).value
        assertEquals("noisy", envelope.data!!.jsonObject.getValue("name").jsonPrimitive.content)
    }

    @Test
    fun encryptedEnvelopeUsesDefaultMessageWhenErrorMessageIsBlank() {
        val result = ApiResponseDecoder().decodeEncryptedEnvelope(
            """{"status":429,"error_msg":"   "}""",
            tokenTimestampSeconds = 1L
        )

        assertTrue(result is JmxResult.Success)
        val envelope = (result as JmxResult.Success).value
        assertEquals(429, envelope.code)
        assertEquals("接口返回错误：429", envelope.errorMessage)
    }

    @Test
    fun schemaFailureIncludesSampleAndRedactsSensitiveValues() {
        val body = """{"password":"secret","token":"abc","data":[]}"""

        val result = ApiResponseDecoder().decodeEncryptedEnvelope(body, tokenTimestampSeconds = 1L)

        assertTrue(result is JmxResult.Failure)
        val message = (result as JmxResult.Failure).error.message
        assertTrue(message.contains("password=<redacted>"))
        assertTrue(message.contains("token=<redacted>"))
        assertFalse(message.contains("secret"))
        assertFalse(message.contains("abc"))
    }

    @Test
    fun encryptedEnvelopeRejectsNullOrBlankDataClearly() {
        val nullResult = ApiResponseDecoder().decodeEncryptedEnvelope("""{"code":200,"data":null}""", 1L)
        val blankResult = ApiResponseDecoder().decodeEncryptedEnvelope("""{"code":200,"data":"   "}""", 1L)

        assertTrue(nullResult is JmxResult.Failure)
        assertTrue(blankResult is JmxResult.Failure)
        assertTrue((nullResult as JmxResult.Failure).error is JmxError.EmptyData)
        assertTrue((blankResult as JmxResult.Failure).error is JmxError.Schema)
        assertTrue((blankResult as JmxResult.Failure).error.message.contains("加密 data 为空"))
    }

    @Test
    fun encryptedEnvelopePassesDecryptedPlainTextAsString() {
        val ts = 1700566805L
        val encrypted = encryptData(ts, "not json")

        val result = ApiResponseDecoder().decodeEncryptedEnvelope("""{"code":200,"data":"$encrypted"}""", ts)

        assertTrue(result is JmxResult.Success)
        assertEquals(JsonPrimitive("not json"), (result as JmxResult.Success).value.data)
    }

    @Test
    fun encryptedEnvelopeFailsWhenTimestampDoesNotMatchEncryptionKey() {
        val encryptTs = 1700566805L
        val decryptTs = 1700566806L
        val encrypted = encryptData(encryptTs, """{"name":"mismatch"}""")

        val result = ApiResponseDecoder().decodeEncryptedEnvelope(
            """{"code":200,"data":"$encrypted"}""",
            tokenTimestampSeconds = decryptTs
        )

        assertTrue(result is JmxResult.Failure)
        assertTrue((result as JmxResult.Failure).error is JmxError.Decode)
    }

    @Test
    fun bodySamplerTruncatesLongBodies() {
        val sample = BodySampler(maxChars = 8).sample("1234567890")

        assertTrue(sample.length <= 8)
    }

    private fun encryptData(ts: Long, json: String): String {
        return AesEcbPkcs7.encryptStringToBase64(
            plain = json,
            key = JmxHash.md5Hex("$ts${JmxProtocolConstants.DataSecret}")
        )
    }
}
