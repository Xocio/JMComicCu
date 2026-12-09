package com.jmcomiccu.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class UpdateAssetsTest {
    private val names = listOf("SHA256SUMS.txt", "JMComicCu-1.2-material.apk", "JMComicCu-1.2.apk", "JMComicCu-1.2-miuix.apk")

    @Test
    fun picksTheApkOfTheCurrentStyle() {
        assertEquals("JMComicCu-1.2.apk", GithubReleaseChecker.pickApk(names, ""))
        assertEquals("JMComicCu-1.2-miuix.apk", GithubReleaseChecker.pickApk(names, "-miuix"))
        assertEquals("JMComicCu-1.2-material.apk", GithubReleaseChecker.pickApk(names, "-material"))
        assertEquals("JMComicCu-1.2-miuix.apk", GithubReleaseChecker.pickApk(listOf("JMComicCu-1.2-miuix.apk"), ""))
        assertNull(GithubReleaseChecker.pickApk(listOf("notes.txt"), ""))
    }

    @Test
    fun readsTheHashOfOneFileFromAChecksumList() {
        val hash = "a".repeat(64)
        val listing = "${"b".repeat(64)}  JMComicCu-1.2-miuix.apk\n$hash *JMComicCu-1.2.apk\nshort  other.apk\n"
        assertEquals(hash, ApkDownloader.checksumFor(listing, "JMComicCu-1.2.apk"))
        assertNull(ApkDownloader.checksumFor(listing, "other.apk"))
        assertNull(ApkDownloader.checksumFor(listing, "missing.apk"))
    }
}
