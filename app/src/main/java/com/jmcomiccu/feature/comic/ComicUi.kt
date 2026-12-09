package com.jmcomiccu.feature.comic

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.graphicsLayer
import kotlinx.coroutines.delay
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.layout.size
import com.zeroui.kit.components.Icon
import com.jmcomiccu.core.vector
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.Info
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyGridScope
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onGloballyPositioned
import com.zeroui.kit.motion.LocalReducedMotion
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.jmcomiccu.R
import com.jmcomiccu.comic.ComicCard
import com.jmcomiccu.comic.ComicChapter
import com.jmcomiccu.comic.PagedState
import com.jmcomiccu.comic.coverRequest
import com.zeroui.kit.components.ButtonVariant
import com.zeroui.kit.components.LoadingIndicator
import com.zeroui.kit.components.Text
import com.zeroui.kit.components.TextButton
import com.zeroui.kit.theme.ZeroTheme

/** Column width used by comic grids. */
val ComicGridCells = GridCells.Adaptive(minSize = 100.dp)

/** Side margin of cover grids, level with the large page title. */
val GridEdge = 28.dp

private val CoverRadius = 10.dp
private val CoverShape = RoundedCornerShape(CoverRadius)
private val TagShape = RoundedCornerShape(12.dp)

/** Album cover in the 3:4 ratio of the source images. */
@Composable
fun ComicCover(url: String, modifier: Modifier = Modifier, placeholderUrl: String? = null) {
    val context = LocalContext.current
    val request = remember(url, placeholderUrl) { coverRequest(context, url, placeholderUrl) }
    AsyncImage(
        model = request,
        contentDescription = null,
        contentScale = ContentScale.Crop,
        modifier = modifier
            .aspectRatio(3f / 4f)
            .clip(CoverShape)
            .background(ZeroTheme.colors.outline.copy(alpha = 0.12f)),
    )
}

/**
 * Cover with the title and author below it.
 *
 * @param hero Moves the cover to the album page on click; set it only when [onClick] opens that page.
 */
@Composable
fun ComicTile(
    comic: ComicCard,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    onLongPress: (() -> Unit)? = null,
    hero: Boolean = false,
) {
    val coverHero = LocalCoverHero.current
    val reduced = LocalReducedMotion.current
    val bounds = remember { arrayOfNulls<Rect>(1) }
    Column(
        modifier = modifier
            .clip(CoverShape)
            .combinedClickable(
                onClick = {
                    val source = bounds[0]
                    if (hero && !reduced && source != null) {
                        coverHero.launch(comic.id, comic.coverUrl, comic.title, source, CoverRadius)
                    }
                    onClick()
                },
                onLongClick = onLongPress,
            )
            .padding(bottom = 6.dp),
    ) {
        ComicCover(
            comic.coverUrl,
            Modifier
                .fillMaxWidth()
                .then(if (hero) Modifier.onGloballyPositioned { bounds[0] = it.heroBounds() }.heroSource(comic.id) else Modifier),
        )
        Text(
            text = comic.title,
            style = ZeroTheme.typography.label,
            fontWeight = FontWeight.Medium,
            maxLines = 2,
            minLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(top = 6.dp, start = 2.dp, end = 2.dp),
        )
        if (comic.author.isNotEmpty()) {
            Text(
                text = comic.author,
                style = ZeroTheme.typography.caption,
                color = ZeroTheme.colors.contentMuted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(horizontal = 2.dp),
            )
        }
    }
}

/** Fixed-width [ComicTile] for horizontal rows. */
@Composable
fun ComicRowTile(comic: ComicCard, onClick: () -> Unit, width: Dp = 112.dp) {
    ComicTile(comic = comic, onClick = onClick, modifier = Modifier.width(width), hero = true)
}

/** Centered spinner filling the available space. */
@Composable
fun CenterLoading(modifier: Modifier = Modifier) {
    Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        LoadingIndicator()
    }
}

/** Spinner that fades in only when loading takes longer than a moment. */
@Composable
fun DelayedLoading(modifier: Modifier = Modifier.fillMaxWidth().height(160.dp)) {
    var visible by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        delay(SpinnerDelayMillis)
        visible = true
    }
    val alpha by animateFloatAsState(if (visible) 1f else 0f, label = "spinner")
    Box(modifier = modifier.graphicsLayer { this.alpha = alpha }, contentAlignment = Alignment.Center) {
        if (visible) LoadingIndicator()
    }
}

private const val SpinnerDelayMillis = 300L

/** Centered message with an optional retry button. */
@Composable
fun StateMessage(
    message: String,
    modifier: Modifier = Modifier,
    onRetry: (() -> Unit)? = null,
    actionText: String? = null,
    onAction: (() -> Unit)? = null,
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 8.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(ZeroTheme.colors.card)
            .padding(horizontal = 24.dp, vertical = 32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Box(
            modifier = Modifier.size(52.dp).clip(CircleShape).background(ZeroTheme.colors.content.copy(alpha = 0.06f)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = MiuixIcons.Symbol.Info.vector(),
                contentDescription = null,
                tint = ZeroTheme.colors.contentMuted,
                modifier = Modifier.size(26.dp),
            )
        }
        Text(
            text = message,
            color = ZeroTheme.colors.contentMuted,
            textAlign = TextAlign.Center,
        )
        if (onRetry != null) {
            TextButton(
                text = stringResource(R.string.retry),
                onClick = onRetry,
                variant = ButtonVariant.Primary,
            )
        }
        if (actionText != null && onAction != null) {
            TextButton(text = actionText, onClick = onAction, variant = ButtonVariant.Primary)
        }
    }
}

/** [message] or the generic load failure text when it is blank. */
@Composable
fun errorText(message: String?): String =
    message?.takeIf { it.isNotBlank() } ?: stringResource(R.string.load_failed)

/** Grid items for a [PagedState]: the comics followed by a loading, error or end footer. */
fun LazyGridScope.pagedComics(
    state: PagedState,
    onOpen: (ComicCard) -> Unit,
    onRetry: () -> Unit,
    onLongPress: ((ComicCard) -> Unit)? = null,
) {
    if (state.items.isEmpty() && state.loading && state.error == null) {
        comicGridSkeleton()
        return
    }
    items(state.items, key = { it.id }) { comic ->
        Box(Modifier.animateItem()) {
            ComicTile(comic, onClick = { onOpen(comic) }, onLongPress = onLongPress?.let { { it(comic) } }, hero = true)
        }
    }
    item(key = if (state.items.isEmpty()) "footer:empty" else "footer", span = { GridItemSpan(maxLineSpan) }) {
        when {
            state.error != null -> StateMessage(errorText(state.error), onRetry = onRetry)
            state.loading && !state.refreshing -> Box(
                modifier = Modifier.fillMaxWidth().height(72.dp),
                contentAlignment = Alignment.Center,
            ) { LoadingIndicator() }
            state.endReached && state.items.isEmpty() -> StateMessage(stringResource(R.string.empty_list))
            state.endReached -> Text(
                text = stringResource(R.string.list_end),
                style = ZeroTheme.typography.caption,
                color = ZeroTheme.colors.contentMuted,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth().padding(vertical = 20.dp),
            )
            else -> Spacer(Modifier.height(72.dp))
        }
    }
}

/** Calls [onLoadMore] when the grid scrolls near its last item. */
@Composable
fun LoadMoreEffect(gridState: LazyGridState, onLoadMore: () -> Unit, threshold: Int = 9) {
    val callback by rememberUpdatedState(onLoadMore)
    LaunchedEffect(gridState) {
        snapshotFlow {
            val info = gridState.layoutInfo
            val last = info.visibleItemsInfo.lastOrNull()?.index ?: -1
            info.totalItemsCount to (info.totalItemsCount > 0 && last >= info.totalItemsCount - threshold)
        }
            .distinctUntilChanged()
            .collect { (_, nearEnd) -> if (nearEnd) callback() }
    }
}

/** Wrapping row of tappable labels. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TagFlow(
    tags: List<String>,
    onClick: (String) -> Unit,
    modifier: Modifier = Modifier,
    onLongClick: ((String) -> Unit)? = null,
) {
    FlowRow(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        tags.forEach { tag ->
            Text(
                text = tag,
                style = ZeroTheme.typography.caption,
                color = ZeroTheme.colors.content,
                modifier = Modifier
                    .clip(TagShape)
                    .background(ZeroTheme.colors.content.copy(alpha = 0.05f))
                    .border(0.5.dp, ZeroTheme.colors.outline.copy(alpha = 0.35f), TagShape)
                    .combinedClickable(onClick = { onClick(tag) }, onLongClick = onLongClick?.let { { it(tag) } })
                    .padding(horizontal = 12.dp, vertical = 6.dp),
            )
        }
    }
}

/** Display name of a chapter: its own title, or the chapter number. */
@Composable
fun chapterLabel(chapter: ComicChapter): String =
    chapter.name ?: stringResource(R.string.chapter_number, chapter.number)
