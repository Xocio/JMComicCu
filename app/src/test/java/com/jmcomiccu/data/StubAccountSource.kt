package com.jmcomiccu.data

import com.jmcomiccu.comic.AccountSource
import com.jmcomiccu.comic.CommentPage
import com.jmcomiccu.comic.ComicPage
import com.jmcomiccu.comic.DailyCheckIn
import com.jmcomiccu.comic.FavoriteOrder
import com.jmcomiccu.comic.FavoritesPage
import com.jmcomiccu.comic.NotificationKind
import com.jmcomiccu.comic.NotificationPage
import com.jmcomiccu.comic.Outcome
import com.jmcomiccu.comic.UserAccount
import java.time.LocalDate

/** Account source whose calls succeed with empty results. */
open class StubAccountSource : AccountSource {
    override suspend fun login(username: String, password: String): Outcome<UserAccount> =
        Outcome.Ok(UserAccount(id = "7", username = username))

    override fun logout() = Unit
    override suspend fun favorites(page: Int, order: FavoriteOrder, folderId: String): Outcome<FavoritesPage> =
        Outcome.Ok(FavoritesPage(ComicPage(emptyList(), 0), emptyList()))
    override suspend fun toggleFavorite(albumId: String, current: Boolean): Outcome<Boolean> = Outcome.Ok(!current)
    override suspend fun addFolder(name: String): Outcome<Unit> = Outcome.Ok(Unit)
    override suspend fun renameFolder(folderId: String, name: String): Outcome<Unit> = Outcome.Ok(Unit)
    override suspend fun deleteFolder(folderId: String): Outcome<Unit> = Outcome.Ok(Unit)
    override suspend fun moveToFolder(albumIds: List<String>, folderId: String): Outcome<Unit> = Outcome.Ok(Unit)
    override suspend fun like(albumId: String): Outcome<Unit> = Outcome.Ok(Unit)
    override suspend fun watchHistory(page: Int): Outcome<ComicPage> = Outcome.Ok(ComicPage(emptyList(), 0))
    override suspend fun deleteWatchHistory(albumId: String): Outcome<Unit> = Outcome.Ok(Unit)
    override suspend fun dailyCheckIn(userId: String): Outcome<DailyCheckIn?> = Outcome.Ok(null)
    override suspend fun checkIn(userId: String, dailyId: String): Outcome<String> = Outcome.Ok("")
    override suspend fun makeUpCheckIn(userId: String, dailyId: String, date: LocalDate): Outcome<String> = Outcome.Ok("")
    override suspend fun comments(albumId: String, page: Int): Outcome<CommentPage> = Outcome.Ok(CommentPage(emptyList(), 0))
    override suspend fun postComment(albumId: String, text: String, replyTo: String?): Outcome<String> = Outcome.Ok("")
    override suspend fun tagFavorites(): Outcome<List<String>> = Outcome.Ok(emptyList())
    override suspend fun updateTagFavorites(tags: List<String>, add: Boolean): Outcome<Unit> = Outcome.Ok(Unit)
    override suspend fun notifications(kind: NotificationKind, page: Int): Outcome<NotificationPage> =
        Outcome.Ok(NotificationPage(emptyList(), 0))
    override suspend fun markNotificationRead(id: String): Outcome<Unit> = Outcome.Ok(Unit)
}
