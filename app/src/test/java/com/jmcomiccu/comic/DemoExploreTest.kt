package com.jmcomiccu.comic

import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertTrue
import org.junit.Test

class DemoExploreTest {
    private val demo = DemoComicSource()

    private fun <T> ok(outcome: Outcome<T>): T {
        assertTrue("expected Ok, got $outcome", outcome is Outcome.Ok)
        return (outcome as Outcome.Ok).value
    }

    @Test
    fun catalogFeaturesAnswer() = runTest {
        assertTrue(ok(demo.hotTags()).isNotEmpty())
        assertTrue(ok(demo.latest(1)).comics.isNotEmpty())
        assertTrue(ok(demo.randomRecommend()).comics.isNotEmpty())
        val menu = ok(demo.weekMenu())
        assertTrue(ok(demo.weekComics(menu.issues.first().id, menu.kinds.first().id, 1)).comics.isNotEmpty())
        assertTrue(ok(demo.serials(1, 1)).comics.isNotEmpty())
        val creator = ok(demo.creators(1, "")).items.first()
        assertTrue(ok(demo.authorWorks(creator.id)).isNotEmpty())
        val work = ok(demo.creatorWorks(1, "")).items.first()
        ok(demo.creatorWork(work.id))
        val novel = ok(demo.novels(1, "mr")).items.first()
        val info = ok(demo.novel(novel.id))
        assertTrue(ok(demo.novelChapter(info.chapters.first().id)).paragraphs.isNotEmpty())
        val article = ok(demo.articles(1, "dinner")).items.first()
        ok(demo.article(article.id))
    }

    @Test
    fun memberFeaturesAnswer() = runTest {
        ok(demo.trackedComics(1))
        ok(demo.toggleTracking("1"))
        ok(demo.unreadCount())
        val block = ok(demo.tagBlock())
        ok(demo.saveTagBlock(block.tags.take(1).map { it.tag }))
        TaskKind.entries.forEach { ok(demo.tasks(it)) }
        ok(demo.checkInYears("1"))
        assertTrue(ok(demo.checkInEvents("2026")).isNotEmpty())
        ok(demo.novelFavorites(1))
        ok(demo.register("u", "u@example.invalid", "p", "Male"))
        ok(demo.forgotPassword("u@example.invalid"))
        assertTrue(demo.officialArchive("1") is Outcome.Err)
    }
}
