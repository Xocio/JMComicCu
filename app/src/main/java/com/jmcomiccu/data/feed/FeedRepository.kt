package com.jmcomiccu.data.feed

import androidx.compose.runtime.Immutable
import com.jmcomiccu.comic.ComicCard
import com.jmcomiccu.comic.ComicSource
import com.jmcomiccu.comic.ExploreSource
import com.jmcomiccu.comic.Outcome
import io.kazusa.jmcomic.core.protocol.JmxMagicConstants
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlin.random.Random

/** One feed card with the channel it came from. */
@Immutable
data class FeedItem(val card: ComicCard, val channel: FeedChannel)

/** Builds feed batches from several channels ranked by the taste profile. */
class FeedRepository(
    private val comics: ComicSource,
    private val explore: ExploreSource,
    private val taste: TasteRepository,
    private val clock: () -> Long = System::currentTimeMillis,
    private val random: Random = Random.Default,
) {
    private val lock = Mutex()
    private val buffers = mutableMapOf<String, ArrayDeque<ComicCard>>()
    private val nextPages = mutableMapOf<String, Int>()
    private val exhausted = mutableSetOf<String>()
    private val served = mutableSetOf<String>()
    private var hotTags: List<String>? = null

    /** Starts a new feed: buffers and the served set are cleared. */
    suspend fun restart() = lock.withLock {
        buffers.clear()
        nextPages.clear()
        exhausted.clear()
        served.clear()
    }

    /** Next [size] items; fails only when no channel returns anything. */
    suspend fun next(size: Int): Outcome<List<FeedItem>> = lock.withLock {
        val tags = hotTags ?: (explore.hotTags() as? Outcome.Ok)?.value?.also { hotTags = it }.orEmpty()
        val now = clock()
        val state = taste.state.value
        val candidates = TasteModel.candidates(state, tags, now).filterNot { it.channel.key in exhausted }
        val plan = TasteModel.plan(state, candidates, size, now, random)
        val items = mutableListOf<FeedItem>()
        var lastError: String? = null
        for (channel in plan) {
            val card = take(channel) { lastError = it } ?: fallback { lastError = it }
            if (card != null) items += card
        }
        if (items.isEmpty() && lastError != null) Outcome.Err(lastError.orEmpty()) else Outcome.Ok(spread(items))
    }

    private suspend fun fallback(onError: (String) -> Unit): FeedItem? {
        for (channel in listOf(FeedChannel.Random, FeedChannel.Latest, FeedChannel.Weekly)) {
            if (channel.key in exhausted) continue
            take(channel, onError)?.let { return it }
        }
        return null
    }

    /** Takes one fresh card from [channel], loading its next page when the buffer runs dry. */
    private suspend fun take(channel: FeedChannel, onError: (String) -> Unit): FeedItem? {
        repeat(MaxPagesPerTake) {
            val buffer = buffers.getOrPut(channel.key) { ArrayDeque() }
            while (buffer.isNotEmpty()) {
                val card = buffer.removeFirst()
                if (card.id in served || TasteModel.excluded(taste.state.value, card.id, clock())) continue
                served += card.id
                return FeedItem(card, channel)
            }
            if (channel.key in exhausted) return null
            when (val outcome = load(channel)) {
                is Outcome.Err -> {
                    onError(outcome.message)
                    exhausted += channel.key
                    return null
                }
                is Outcome.Ok -> {
                    if (outcome.value.isEmpty()) {
                        exhausted += channel.key
                        return null
                    }
                    buffer.addAll(rank(outcome.value))
                }
            }
        }
        return null
    }

    private suspend fun load(channel: FeedChannel): Outcome<List<ComicCard>> {
        val page = nextPages[channel.key] ?: 1
        if (page > MaxPages) return Outcome.Ok(emptyList())
        nextPages[channel.key] = page + 1
        val outcome = when (channel) {
            is FeedChannel.Tag -> comics.search(channel.tag, if (page % 2 == 1) JmxMagicConstants.ORDER_BY_VIEW else JmxMagicConstants.ORDER_BY_LATEST, (page + 1) / 2)
            is FeedChannel.Author -> comics.search(channel.author, JmxMagicConstants.ORDER_BY_LATEST, page)
            is FeedChannel.Hot -> comics.search(channel.tag, JmxMagicConstants.ORDER_BY_VIEW, page)
            FeedChannel.Latest -> explore.latest(page)
            FeedChannel.Weekly -> comics.browse(JmxMagicConstants.CATEGORY_ALL, JmxMagicConstants.ORDER_BY_VIEW, JmxMagicConstants.TIME_WEEK, page)
            FeedChannel.Random -> explore.randomRecommend()
        }
        return when (outcome) {
            is Outcome.Ok -> Outcome.Ok(outcome.value.comics)
            is Outcome.Err -> outcome
        }
    }

    /** Orders a fetched page by profile affinity with a little noise for variety. */
    private fun rank(cards: List<ComicCard>): List<ComicCard> {
        val state = taste.state.value
        val now = clock()
        return cards
            .map { card -> card to TasteModel.squash(TasteModel.affinity(state, card.title, card.author, now)) + random.nextDouble() * 0.35 }
            .sortedByDescending { it.second }
            .map { it.first }
    }

    /** Reorders [items] so neighbors come from different channels where possible. */
    private fun spread(items: List<FeedItem>): List<FeedItem> {
        val left = items.toMutableList()
        val result = mutableListOf<FeedItem>()
        while (left.isNotEmpty()) {
            val previous = result.lastOrNull()?.channel?.key
            val index = left.indexOfFirst { it.channel.key != previous }.takeIf { it >= 0 } ?: 0
            result += left.removeAt(index)
        }
        return result
    }

    private companion object {
        const val MaxPages = 20
        const val MaxPagesPerTake = 3
    }
}
