package com.jmcomiccu.feature.explore

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.jmcomiccu.R
import com.jmcomiccu.comic.ExploreSource
import com.jmcomiccu.comic.ListPager
import com.jmcomiccu.comic.ListState
import com.jmcomiccu.comic.MemberSource
import com.jmcomiccu.comic.NovelCard
import com.jmcomiccu.comic.NovelChapterItem
import com.jmcomiccu.comic.NovelText
import com.jmcomiccu.comic.Outcome
import com.jmcomiccu.core.appViewModel
import com.jmcomiccu.core.vector
import com.jmcomiccu.feature.account.appAccount
import com.jmcomiccu.feature.comic.TagFlow
import com.jmcomiccu.navigation.AppRoute
import com.zeroui.kit.components.ButtonVariant
import com.zeroui.kit.components.Icon
import com.zeroui.kit.components.IconButton
import com.zeroui.kit.components.ListCard
import com.zeroui.kit.components.ListRow
import com.zeroui.kit.components.SectionTitle
import com.zeroui.kit.components.TabRow
import com.zeroui.kit.components.Text
import com.zeroui.kit.components.TextButton
import com.zeroui.kit.components.ZeroPageFrame
import com.zeroui.kit.theme.ZeroTheme
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import top.yukonga.miuix.kmp.basic.SnackbarHost
import top.yukonga.miuix.kmp.basic.SnackbarHostState
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.Starred

/** Novel list orders; [code] is empty for the favorites tab. */
private enum class NovelTab(val labelRes: Int, val code: String) {
    Latest(R.string.novels_latest, "mr"),
    Views(R.string.novels_views, "mv"),
    Likes(R.string.novels_likes, "tf"),
    Favorites(R.string.novels_favorites, ""),
}

/** Novel lists by order, search results and favorite novels. */
class NovelsViewModel(private val explore: ExploreSource, private val member: MemberSource) : MessageViewModel() {
    private val mutableTab = MutableStateFlow(0)
    private val mutableQuery = MutableStateFlow("")
    private val pager = ListPager(viewModelScope, NovelCard::id) { page ->
        val query = mutableQuery.value
        val tab = NovelTab.entries[mutableTab.value]
        when {
            query.isNotEmpty() -> explore.searchNovels(query, page)
            tab == NovelTab.Favorites -> member.novelFavorites(page)
            else -> explore.novels(page, tab.code)
        }
    }

    val tab: StateFlow<Int> = mutableTab.asStateFlow()
    val query: StateFlow<String> = mutableQuery.asStateFlow()
    val list: StateFlow<ListState<NovelCard>> = pager.state

    init {
        pager.refresh()
    }

    fun selectTab(index: Int) {
        if (index == mutableTab.value && mutableQuery.value.isEmpty()) return
        mutableTab.value = index
        mutableQuery.value = ""
        pager.refresh(clear = true)
    }

    fun search(query: String) {
        mutableQuery.value = query
        pager.refresh(clear = true)
    }

    fun loadMore() = pager.loadMore()
    fun retry() = pager.retry()
}

/** Novel directory. */
@Composable
fun NovelsScreen(onBack: () -> Unit, onNavigate: (AppRoute) -> Unit) {
    val viewModel = appViewModel { NovelsViewModel(explore, member) }
    val tab by viewModel.tab.collectAsStateWithLifecycle()
    val query by viewModel.query.collectAsStateWithLifecycle()
    val list by viewModel.list.collectAsStateWithLifecycle()
    val listState = rememberLazyListState()
    val search = rememberTextFieldState(query)
    ListLoadMoreEffect(listState, viewModel::loadMore)
    ZeroPageFrame(title = stringResource(R.string.novels_title), onBack = onBack) { padding ->
        LazyColumn(state = listState, contentPadding = listPadding(padding)) {
            item(key = "search") {
                SearchField(
                    state = search,
                    label = stringResource(R.string.novels_search),
                    onSearch = viewModel::search,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
                )
            }
            item(key = "tabs") {
                TabRow(
                    tabs = NovelTab.entries.map { stringResource(it.labelRes) },
                    selectedTabIndex = tab,
                    onTabSelected = viewModel::selectTab,
                    modifier = Modifier.padding(vertical = 6.dp),
                    contentPadding = PaddingValues(horizontal = 12.dp),
                )
            }
            pagedItems(list, key = { it.id }, onRetry = viewModel::retry) { novel ->
                NovelRow(novel, onClick = { onNavigate(AppRoute.Novel(novel.id)) })
            }
        }
    }
}

@Composable
private fun NovelRow(novel: NovelCard, onClick: () -> Unit) {
    MediaRow(
        title = novel.title,
        imageUrl = novel.coverUrl,
        subtitle = novel.author,
        caption = novel.lastChapter,
        onClick = onClick,
    )
}

/** Novel details with chapters and related novels. */
@Composable
fun NovelScreen(novelId: String, onBack: () -> Unit, onNavigate: (AppRoute) -> Unit) {
    val viewModel = appViewModel(key = "novel:$novelId") { NovelDetailViewModel(explore, member, novelId) }
    val state by viewModel.state.collectAsStateWithLifecycle()
    val account = appAccount()
    val snackbar = remember { SnackbarHostState() }
    MessageEffect(viewModel.messages, snackbar)
    val loginText = stringResource(R.string.login_required)
    ZeroPageFrame(
        title = (state as? Loadable.Ready)?.value?.title ?: stringResource(R.string.novels_title),
        onBack = onBack,
        snackbarHost = { SnackbarHost(snackbar) },
        actions = {
            IconButton(onClick = { if (account == null) viewModel.notice(loginText) else viewModel.toggleFavorite() }) {
                Icon(
                    imageVector = MiuixIcons.Symbol.Starred.vector(),
                    contentDescription = stringResource(R.string.novel_favorite),
                    tint = ZeroTheme.colors.content,
                )
            }
        },
    ) { padding ->
        LoadableContent(state, padding, onRetry = viewModel::reload) { novel ->
            LazyColumn(contentPadding = listPadding(padding)) {
                item(key = "header") {
                    Row(Modifier.padding(horizontal = TextEdge, vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                        RemoteImage(
                            url = novel.coverUrl,
                            modifier = Modifier.width(104.dp).aspectRatio(3f / 4f).clip(RoundedCornerShape(10.dp)),
                        )
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(text = novel.title, style = ZeroTheme.typography.title, fontWeight = FontWeight.Medium)
                            if (novel.author.isNotBlank()) Text(text = novel.author, style = ZeroTheme.typography.label, color = ZeroTheme.colors.accent)
                            val stats = listOfNotNull(
                                novel.views?.let { stringResource(R.string.novel_views, it) },
                                novel.likes?.let { stringResource(R.string.novel_likes, it) },
                                novel.status.takeIf { it.isNotBlank() },
                                novel.updated.takeIf { it.isNotBlank() },
                            )
                            if (stats.isNotEmpty()) {
                                Text(text = stats.joinToString(" · "), style = ZeroTheme.typography.caption, color = ZeroTheme.colors.contentMuted)
                            }
                        }
                    }
                }
                if (novel.tags.isNotEmpty()) {
                    item(key = "tags") {
                        TagFlow(
                            tags = novel.tags,
                            onClick = { tag -> onNavigate(AppRoute.Search(tag)) },
                            modifier = Modifier.padding(horizontal = TextEdge, vertical = 4.dp),
                        )
                    }
                }
                if (novel.description.isNotBlank()) {
                    item(key = "description") {
                        Text(
                            text = novel.description,
                            style = ZeroTheme.typography.body,
                            color = ZeroTheme.colors.contentMuted,
                            modifier = Modifier.padding(horizontal = TextEdge, vertical = 8.dp),
                        )
                    }
                }
                novel.chapters.firstOrNull()?.let { first ->
                    item(key = "read") {
                        TextButton(
                            text = stringResource(R.string.novel_read),
                            onClick = { onNavigate(AppRoute.NovelReader(novel.id, first.id)) },
                            variant = ButtonVariant.Primary,
                            modifier = Modifier.fillMaxWidth().padding(horizontal = BlockEdge, vertical = 8.dp),
                        )
                    }
                }
                item(key = "chapters-title") { SectionTitle(stringResource(R.string.novel_chapters, novel.chapters.size)) }
                items(novel.chapters, key = { "ch:${it.id}" }) { chapter ->
                    ListCard(modifier = Modifier.padding(horizontal = BlockEdge, vertical = 3.dp)) {
                        ListRow(
                            title = chapter.title,
                            summary = if (chapter.isNew) stringResource(R.string.novel_chapter_new) else null,
                            onClick = { onNavigate(AppRoute.NovelReader(novel.id, chapter.id)) },
                        )
                    }
                }
                if (novel.related.isNotEmpty()) {
                    item(key = "related-title") { SectionTitle(stringResource(R.string.related_novels)) }
                    items(novel.related, key = { "rel:${it.id}" }) { related ->
                        NovelRow(related, onClick = { onNavigate(AppRoute.Novel(related.id)) })
                    }
                }
            }
        }
    }
}

/** Novel details and the favorite action. */
class NovelDetailViewModel(
    private val explore: ExploreSource,
    private val member: MemberSource,
    private val novelId: String,
) : MessageViewModel() {
    private val loader = MutableStateFlow<Loadable<com.jmcomiccu.comic.NovelInfo>>(Loadable.Loading)

    val state: StateFlow<Loadable<com.jmcomiccu.comic.NovelInfo>> = loader.asStateFlow()

    init {
        reload()
    }

    fun reload() {
        loader.value = Loadable.Loading
        viewModelScope.launch {
            loader.value = when (val outcome = explore.novel(novelId)) {
                is Outcome.Ok -> Loadable.Ready(outcome.value)
                is Outcome.Err -> Loadable.Failed(outcome.message)
            }
        }
    }

    fun toggleFavorite() {
        viewModelScope.launch { report(member.toggleNovelFavorite(novelId)) }
    }

    /** Shows [message] in the snackbar. */
    fun notice(message: String) = say(message)
}

/** Reader state of one chapter. */
@Immutable
data class NovelReaderState(
    val chapters: List<NovelChapterItem> = emptyList(),
    val chapterId: String = "",
    val text: Loadable<NovelText> = Loadable.Loading,
    val fontSize: Int = DefaultFontSize,
) {
    val index: Int get() = chapters.indexOfFirst { it.id == chapterId }
}

/** Loads chapter texts and moves between chapters. */
class NovelReaderViewModel(
    private val explore: ExploreSource,
    private val novelId: String,
    chapterId: String,
) : MessageViewModel() {
    private val mutable = MutableStateFlow(NovelReaderState(chapterId = chapterId))

    val state: StateFlow<NovelReaderState> = mutable.asStateFlow()

    init {
        viewModelScope.launch {
            (explore.novel(novelId) as? Outcome.Ok)?.let { info -> mutable.value = mutable.value.copy(chapters = info.value.chapters) }
        }
        load()
    }

    fun open(chapterId: String) {
        mutable.value = mutable.value.copy(chapterId = chapterId)
        load()
    }

    fun step(delta: Int) {
        val current = mutable.value
        current.chapters.getOrNull(current.index + delta)?.let { open(it.id) }
    }

    fun changeFont(delta: Int) {
        mutable.value = mutable.value.copy(fontSize = (mutable.value.fontSize + delta).coerceIn(MinFontSize, MaxFontSize))
    }

    fun load() {
        val id = mutable.value.chapterId
        mutable.value = mutable.value.copy(text = Loadable.Loading)
        viewModelScope.launch {
            val text = when (val outcome = explore.novelChapter(id)) {
                is Outcome.Ok -> Loadable.Ready(outcome.value)
                is Outcome.Err -> Loadable.Failed(outcome.message)
            }
            if (mutable.value.chapterId == id) mutable.value = mutable.value.copy(text = text)
        }
    }
}

/** Text reader of a novel chapter. */
@Composable
fun NovelReaderScreen(novelId: String, chapterId: String, onBack: () -> Unit) {
    val viewModel = appViewModel(key = "novel-reader:$novelId") { NovelReaderViewModel(explore, novelId, chapterId) }
    val state by viewModel.state.collectAsStateWithLifecycle()
    val listState = rememberLazyListState()
    LaunchedEffect(state.chapterId) { listState.scrollToItem(0) }
    val title = (state.text as? Loadable.Ready)?.value?.title?.takeIf { it.isNotBlank() }
        ?: state.chapters.getOrNull(state.index)?.title
        ?: stringResource(R.string.novels_title)
    ZeroPageFrame(
        title = title,
        onBack = onBack,
        actions = {
            TextButton(text = "A-", onClick = { viewModel.changeFont(-1) })
            TextButton(text = "A+", onClick = { viewModel.changeFont(1) }, modifier = Modifier.padding(start = 6.dp))
        },
    ) { padding ->
        LoadableContent(state.text, padding, onRetry = viewModel::load) { text ->
            LazyColumn(state = listState, contentPadding = listPadding(padding, top = 8.dp)) {
                items(text.paragraphs.size, key = { "p:$it" }) { index ->
                    Text(
                        text = text.paragraphs[index],
                        style = ZeroTheme.typography.body.copy(fontSize = state.fontSize.sp, lineHeight = (state.fontSize * 1.7f).sp),
                        modifier = Modifier.padding(horizontal = 20.dp, vertical = 6.dp),
                    )
                }
                item(key = "nav") {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = BlockEdge, vertical = 16.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        TextButton(
                            text = stringResource(R.string.novel_previous),
                            onClick = { viewModel.step(-1) },
                            enabled = state.index > 0,
                            modifier = Modifier.weight(1f),
                        )
                        TextButton(
                            text = stringResource(R.string.novel_next),
                            onClick = { viewModel.step(1) },
                            enabled = state.index >= 0 && state.index < state.chapters.lastIndex,
                            variant = ButtonVariant.Primary,
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            }
        }
    }
}

private const val DefaultFontSize = 17
private const val MinFontSize = 13
private const val MaxFontSize = 26
