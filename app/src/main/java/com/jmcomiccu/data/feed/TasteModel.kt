package com.jmcomiccu.data.feed

import kotlinx.serialization.Serializable
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.pow
import kotlin.math.sqrt
import kotlin.random.Random

/** Weight that halves every [TasteModel.WeightHalfLifeMillis]. */
@Serializable
data class Weighted(val value: Double, val at: Long)

/** Shows and clicks of one feed channel, halving every [TasteModel.ChannelHalfLifeMillis]. */
@Serializable
data class ChannelStat(val shows: Double = 0.0, val clicks: Double = 0.0, val at: Long = 0)

/** Tags and authors of an album. */
@Serializable
data class AlbumFeatures(val tags: List<String> = emptyList(), val authors: List<String> = emptyList())

/** Local taste profile; nothing of it leaves the device. */
@Serializable
data class TasteState(
    val weights: Map<String, Weighted> = emptyMap(),
    val channels: Map<String, ChannelStat> = emptyMap(),
    val features: Map<String, AlbumFeatures> = emptyMap(),
    val seen: Map<String, Long> = emptyMap(),
    val opened: List<String> = emptyList(),
    val hidden: List<String> = emptyList(),
)

/** User actions that teach the profile, with their weights. */
enum class TasteSignal(val weight: Double, val opens: Boolean) {
    Open(1.0, true),
    Read(2.0, true),
    Like(2.5, false),
    Favorite(4.0, false),
    Dislike(-3.0, false),
}

/** Source of feed candidates. */
sealed interface FeedChannel {
    val key: String

    data class Tag(val tag: String) : FeedChannel {
        override val key: String get() = "tag:$tag"
    }

    data class Author(val author: String) : FeedChannel {
        override val key: String get() = "author:$author"
    }

    data class Hot(val tag: String) : FeedChannel {
        override val key: String get() = "hot:$tag"
    }

    data object Latest : FeedChannel {
        override val key: String get() = "latest"
    }

    data object Weekly : FeedChannel {
        override val key: String get() = "rank:week"
    }

    data object Random : FeedChannel {
        override val key: String get() = "random"
    }
}

/** Channel with the prior it starts from before click feedback. */
data class ChannelCandidate(val channel: FeedChannel, val prior: Double)

/** Pure update and planning rules of the taste profile. */
object TasteModel {
    const val WeightHalfLifeMillis = 14L * 24 * 60 * 60 * 1000
    const val ChannelHalfLifeMillis = 7L * 24 * 60 * 60 * 1000
    const val SeenWindowMillis = 3L * 24 * 60 * 60 * 1000
    private const val FeatureLimit = 400
    private const val SeenLimit = 2_000
    private const val OpenedLimit = 600
    private const val HiddenLimit = 600
    private const val TopTags = 5
    private const val TopAuthors = 2
    private const val HotChannels = 3

    /** [weight] decayed to the time [now]. */
    fun decayed(weight: Weighted, now: Long): Double = weight.value * halfLife(now - weight.at, WeightHalfLifeMillis)

    private fun halfLife(elapsed: Long, halfLife: Long): Double = 0.5.pow(elapsed.coerceAtLeast(0).toDouble() / halfLife)

    private fun ChannelStat.decayedTo(now: Long): ChannelStat {
        val factor = halfLife(now - at, ChannelHalfLifeMillis)
        return ChannelStat(shows * factor, clicks * factor, now)
    }

    /** Applies [signal] on [albumId]; [features] are remembered for later signals without details. */
    fun record(state: TasteState, albumId: String, features: AlbumFeatures?, signal: TasteSignal, now: Long): TasteState {
        val known = features ?: state.features[albumId] ?: AlbumFeatures()
        val keys = known.tags.map { "t:${it.trim()}" } + known.authors.map { "a:${it.trim()}" }
        val share = if (keys.isEmpty()) 0.0 else signal.weight / sqrt(keys.size.toDouble())
        val weights = state.weights.toMutableMap()
        keys.filter { it.length > 2 }.distinct().forEach { key ->
            val current = weights[key]?.let { decayed(it, now) } ?: 0.0
            weights[key] = Weighted(current + share, now)
        }
        val cached = if (features != null) (state.features - albumId + (albumId to features)).trimTo(FeatureLimit) else state.features
        val opened = if (signal.opens) (state.opened - albumId + albumId).takeLast(OpenedLimit) else state.opened
        val hidden = if (signal == TasteSignal.Dislike) (state.hidden - albumId + albumId).takeLast(HiddenLimit) else state.hidden
        return state.copy(weights = weights.filterValues { kotlin.math.abs(it.value) > 0.01 }, features = cached, opened = opened, hidden = hidden)
    }

    /** Counts a show of [albumIds] from [channelKey]. */
    fun showed(state: TasteState, albumIds: List<String>, channelKey: String, now: Long): TasteState {
        val stat = (state.channels[channelKey] ?: ChannelStat(at = now)).decayedTo(now)
        val seen = ((state.seen - albumIds.toSet()) + albumIds.associateWith { now }).trimTo(SeenLimit)
        return state.copy(channels = state.channels + (channelKey to stat.copy(shows = stat.shows + albumIds.size)), seen = seen)
    }

    /** Counts a click on an item of [channelKey]. */
    fun clicked(state: TasteState, channelKey: String, now: Long): TasteState {
        val stat = (state.channels[channelKey] ?: ChannelStat(at = now)).decayedTo(now)
        return state.copy(channels = state.channels + (channelKey to stat.copy(clicks = stat.clicks + 1, shows = maxOf(stat.shows, stat.clicks + 1))))
    }

    /** Marks [albumId] as not interesting and lowers [channelKey]. */
    fun disliked(state: TasteState, albumId: String, channelKey: String, now: Long): TasteState {
        val stat = (state.channels[channelKey] ?: ChannelStat(at = now)).decayedTo(now)
        val lowered = state.copy(channels = state.channels + (channelKey to stat.copy(shows = stat.shows + 3)))
        val tag = channelKey.removePrefix("tag:").takeIf { channelKey.startsWith("tag:") }
        val features = state.features[albumId] ?: tag?.let { AlbumFeatures(tags = listOf(it)) }
        return record(lowered, albumId, features, TasteSignal.Dislike, now)
    }

    /** Positive weights of [prefix] keys, strongest first. */
    fun top(state: TasteState, prefix: String, now: Long, count: Int): List<Pair<String, Double>> =
        state.weights.asSequence()
            .filter { it.key.startsWith(prefix) }
            .map { it.key.removePrefix(prefix) to decayed(it.value, now) }
            .filter { it.second > 0.05 }
            .sortedByDescending { it.second }
            .take(count)
            .toList()

    /** True when [albumId] must not be shown again yet. */
    fun excluded(state: TasteState, albumId: String, now: Long): Boolean =
        albumId in state.hidden || albumId in state.opened || (state.seen[albumId]?.let { now - it < SeenWindowMillis } == true)

    /** Affinity of a card by its author and title words against the profile. */
    fun affinity(state: TasteState, title: String, author: String, now: Long): Double {
        var score = 0.0
        if (author.isNotBlank()) state.weights["a:${author.trim()}"]?.let { score += decayed(it, now) }
        top(state, "t:", now, 12).forEach { (tag, weight) ->
            if (tag.length >= 2 && title.contains(tag, ignoreCase = true)) score += weight * 0.5
        }
        return score
    }

    /** Channels to draw from with their priors; [hotTags] fill in while the profile is thin. */
    fun candidates(state: TasteState, hotTags: List<String>, now: Long): List<ChannelCandidate> {
        val tags = top(state, "t:", now, TopTags)
        val authors = top(state, "a:", now, TopAuthors)
        val strongest = (tags + authors).maxOfOrNull { it.second } ?: 0.0
        val learned = tags.map { ChannelCandidate(FeedChannel.Tag(it.first), 0.55 + 0.45 * it.second / strongest) } +
            authors.map { ChannelCandidate(FeedChannel.Author(it.first), 0.45 + 0.35 * it.second / strongest) }
        val warm = learned.isNotEmpty()
        val known = tags.map { it.first }.toSet()
        val hot = hotTags.filterNot { it in known }.take(HotChannels).map { ChannelCandidate(FeedChannel.Hot(it), if (warm) 0.18 else 0.4) }
        val general = listOf(
            ChannelCandidate(FeedChannel.Weekly, if (warm) 0.35 else 0.5),
            ChannelCandidate(FeedChannel.Latest, if (warm) 0.3 else 0.45),
            ChannelCandidate(FeedChannel.Random, 0.25),
        )
        return learned + hot + general
    }

    /** Picks a channel for each of [slots] by sampling click rates and spreading picks across channels. */
    fun plan(state: TasteState, candidates: List<ChannelCandidate>, slots: Int, now: Long, random: Random): List<FeedChannel> {
        if (candidates.isEmpty()) return emptyList()
        val picks = mutableMapOf<String, Int>()
        return List(slots) {
            val best = candidates.maxBy { candidate ->
                val stat = (state.channels[candidate.channel.key] ?: ChannelStat(at = now)).decayedTo(now)
                val clickRate = sampleBeta(stat.clicks + 1.0, (stat.shows - stat.clicks).coerceAtLeast(0.0) + 3.0, random)
                candidate.prior * (0.5 + clickRate * 2.0) / (1.0 + 0.8 * (picks[candidate.channel.key] ?: 0))
            }
            picks[best.channel.key] = (picks[best.channel.key] ?: 0) + 1
            best.channel
        }
    }

    /** Beta draw from two gamma draws. */
    internal fun sampleBeta(alpha: Double, beta: Double, random: Random): Double {
        val x = sampleGamma(alpha, random)
        val y = sampleGamma(beta, random)
        return if (x + y == 0.0) 0.5 else x / (x + y)
    }

    /** Gamma draw for shape at least one. */
    private fun sampleGamma(shape: Double, random: Random): Double {
        val d = shape - 1.0 / 3.0
        val c = 1.0 / sqrt(9.0 * d)
        while (true) {
            var x: Double
            var v: Double
            do {
                x = normal(random)
                v = 1.0 + c * x
            } while (v <= 0)
            v = v * v * v
            val u = random.nextDouble()
            if (u < 1 - 0.0331 * x * x * x * x) return d * v
            if (ln(u) < 0.5 * x * x + d * (1 - v + ln(v))) return d * v
        }
    }

    private fun normal(random: Random): Double {
        val u1 = random.nextDouble().coerceAtLeast(1e-12)
        val u2 = random.nextDouble()
        return sqrt(-2.0 * ln(u1)) * kotlin.math.cos(2 * Math.PI * u2)
    }

    private fun <K, V> Map<K, V>.trimTo(limit: Int): Map<K, V> =
        if (size <= limit) this else entries.drop(size - limit).associate { it.key to it.value }

    /** Logistic squash used to blend affinity into ranking. */
    internal fun squash(value: Double): Double = 1.0 / (1.0 + exp(-value))
}
