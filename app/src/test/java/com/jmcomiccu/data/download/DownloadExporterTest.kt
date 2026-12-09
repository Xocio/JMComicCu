package com.jmcomiccu.data.download

import io.kazusa.jmcomic.core.image.ImagePlan
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.zip.ZipInputStream

class DownloadExporterTest {
    private val plan = ImagePlan(
        sourceUrl = "https://img.test/1.jpg",
        albumId = 1,
        scrambleId = 0,
        filename = "1",
        extension = ".jpg",
        displayFilename = "1.jpg",
        isGif = false,
        segmentCount = 0,
        cacheKey = "k",
    )

    @Test
    fun zipWriterStoresEveryEntry() = runBlocking {
        val output = ByteArrayOutputStream()
        val writer = ZipExportWriter(output)
        val progress = mutableListOf<Int>()
        writeExport(
            entries = listOf(
                ExportEntry(listOf("Album", "001"), "0001", File("a"), plan),
                ExportEntry(listOf("Album", "002"), "0001", File("b"), plan),
            ),
            writer = writer,
            convert = { ExportImage(it.file.name.toByteArray(), "png", "image/png") },
            onProgress = { progress += it },
        )
        writer.close()

        val written = readZip(output.toByteArray())
        assertEquals(mapOf("Album/001/0001.png" to "a", "Album/002/0001.png" to "b"), written)
        assertEquals(listOf(1, 2), progress)
    }

    @Test
    fun sniffsCommonImageFormats() {
        assertEquals("jpg" to "image/jpeg", sniffImage(bytes(0xFF, 0xD8, 0xFF, 0xE0)))
        assertEquals("png" to "image/png", sniffImage(bytes(0x89, 0x50, 0x4E, 0x47, 0x0D)))
        assertEquals("gif" to "image/gif", sniffImage("GIF89a".toByteArray()))
        assertEquals("webp" to "image/webp", sniffImage("RIFF\u0000\u0000\u0000\u0000WEBPVP8 ".toByteArray()))
        assertNull(sniffImage("RIFF".toByteArray()))
        assertNull(sniffImage(ByteArray(0)))
    }

    private fun bytes(vararg values: Int) = ByteArray(values.size) { values[it].toByte() }

    private fun readZip(bytes: ByteArray): Map<String, String> {
        val result = linkedMapOf<String, String>()
        ZipInputStream(ByteArrayInputStream(bytes)).use { zip ->
            while (true) {
                val entry = zip.nextEntry ?: break
                result[entry.name] = zip.readBytes().decodeToString()
            }
        }
        return result
    }
}
