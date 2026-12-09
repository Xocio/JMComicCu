package com.jmcomiccu.navigation

import com.zeroui.kit.navigation.pushUnique
import kotlinx.serialization.json.Json
import kotlinx.serialization.serializer
import org.junit.Assert.assertEquals
import org.junit.Test
import top.yukonga.miuix.kmp.nav.core.NavController
import top.yukonga.miuix.kmp.nav.core.navBackStackOf

class AppRouteTest {
    @Test
    fun routesRoundTripThroughSavedStateFormat() {
        val routes: List<AppRoute> = listOf(
            AppRoute.Main,
            AppRoute.AppSettings,
            AppRoute.Theme,
            AppRoute.NavTabs,
            AppRoute.HomeBackground,
            AppRoute.GlassIntensity,
            AppRoute.About,
            AppRoute.Backup,
            AppRoute.Licenses,
            AppRoute.Contributors,
            AppRoute.Lines,
            AppRoute.Downloads,
            AppRoute.Bookshelf,
            AppRoute.ShelfGroups,
            AppRoute.TagFavorites,
            AppRoute.Notifications,
            AppRoute.DownloadSettings,
            AppRoute.Comments("123", "title"),
            AppRoute.DownloadAlbum("123"),
            AppRoute.Search("tag"),
            AppRoute.AlbumDetail("123"),
            AppRoute.Reader("123", "456"),
            AppRoute.Ranking("ALL"),
            AppRoute.Latest,
            AppRoute.RandomPicks,
            AppRoute.WeekPicks,
            AppRoute.Serials,
            AppRoute.Featured,
            AppRoute.Creators,
            AppRoute.CreatorAuthor("1", "name"),
            AppRoute.CreatorWork("2", "title"),
            AppRoute.Novels,
            AppRoute.Novel("3"),
            AppRoute.NovelReader("3", "4"),
            AppRoute.Articles,
            AppRoute.Article("5"),
            AppRoute.Tracking,
            AppRoute.TagBlock,
            AppRoute.Tasks,
            AppRoute.CheckInHistory,
            AppRoute.Interests,
            AppRoute.Register,
            AppRoute.Comments("7", compose = true),
        )
        val serializer = serializer<List<AppRoute>>()

        assertEquals(routes, Json.decodeFromString(serializer, Json.encodeToString(serializer, routes)))
    }

    @Test
    fun pushUniqueIgnoresADestinationAlreadyOnTheStack() {
        val controller = NavController(navBackStackOf(AppRoute.Main))

        controller.pushUnique(AppRoute.About)
        controller.pushUnique(AppRoute.About)

        assertEquals(listOf(AppRoute.Main, AppRoute.About), controller.backStack.toList())
    }

    @Test
    fun routesWithDifferentArgumentsAreDistinct() {
        val controller = NavController(navBackStackOf(AppRoute.Main))

        controller.pushUnique(AppRoute.AlbumDetail("1"))
        controller.pushUnique(AppRoute.AlbumDetail("2"))

        assertEquals(3, controller.backStack.size)
    }
}
