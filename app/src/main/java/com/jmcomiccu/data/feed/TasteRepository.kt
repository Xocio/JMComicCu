package com.jmcomiccu.data.feed

import com.jmcomiccu.data.TextStore
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.serialization.json.Json

/** Stored taste profile and the signals that change it. */
class TasteRepository(
    private val store: TextStore,
    private val scope: CoroutineScope,
    private val io: CoroutineDispatcher = Dispatchers.IO,
    private val clock: () -> Long = System::currentTimeMillis,
) {
    private val mutable = MutableStateFlow(read())

    /** Current profile. */
    val state: StateFlow<TasteState> = mutable.asStateFlow()

    /** Records [signal] on an album; pass [features] when the details are known. */
    fun record(albumId: String, signal: TasteSignal, features: AlbumFeatures? = null) =
        change { TasteModel.record(it, albumId, features, signal, clock()) }

    /** Counts shows of [albumIds] from [channelKey]. */
    fun showed(albumIds: List<String>, channelKey: String) = change { TasteModel.showed(it, albumIds, channelKey, clock()) }

    /** Counts a click on an item of [channelKey]. */
    fun clicked(channelKey: String) = change { TasteModel.clicked(it, channelKey, clock()) }

    /** Marks an album as not interesting. */
    fun disliked(albumId: String, channelKey: String) = change { TasteModel.disliked(it, albumId, channelKey, clock()) }

    /** Removes one learned interest, such as `t:tag` or `a:author`. */
    fun forget(key: String) = change { it.copy(weights = it.weights - key) }

    /** Replaces the whole profile with [restored]. */
    fun restore(restored: TasteState) = change { restored }

    /** Clears the whole profile. */
    fun reset() = change { TasteState() }

    /** Strongest interests with their current weights; tags use `t:`, authors `a:`. */
    fun interests(prefix: String, count: Int): List<Pair<String, Double>> = TasteModel.top(state.value, prefix, clock(), count)

    private fun change(transform: (TasteState) -> TasteState) {
        mutable.update(transform)
        val snapshot = mutable.value
        scope.launch(io) { store.write(JsonFormat.encodeToString(TasteState.serializer(), snapshot)) }
    }

    private fun read(): TasteState =
        store.read()?.let { runCatching { JsonFormat.decodeFromString(TasteState.serializer(), it) }.getOrNull() } ?: TasteState()

    private companion object {
        val JsonFormat = Json { ignoreUnknownKeys = true }
    }
}
