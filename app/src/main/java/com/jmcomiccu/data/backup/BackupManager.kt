package com.jmcomiccu.data.backup

import com.jmcomiccu.data.AppSettings
import com.jmcomiccu.data.ReadingHistoryRepository
import com.jmcomiccu.data.ReadingRecord
import com.jmcomiccu.data.SettingsCodec
import com.jmcomiccu.data.SettingsRepository
import com.jmcomiccu.data.feed.TasteRepository
import com.jmcomiccu.data.feed.TasteState
import com.jmcomiccu.data.shelf.Bookshelf
import com.jmcomiccu.data.shelf.BookshelfRepository
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject

/** Backup file: local data of the app without account, password or downloaded files. */
@Serializable
data class AppBackup(
    val format: String = "",
    val createdAt: Long = 0L,
    val appVersion: String = "",
    val settings: JsonObject? = null,
    val shelf: Bookshelf? = null,
    val history: List<ReadingRecord> = emptyList(),
    val taste: TasteState? = null,
) {
    companion object {
        const val Format = "jmcomiccu-backup-1"
    }
}

/** Contents of a backup file, shown before it is restored. */
data class BackupPreview(
    val createdAt: Long,
    val appVersion: String,
    val shelfAlbums: Int,
    val historyRecords: Int,
    val hasSettings: Boolean,
    val hasTaste: Boolean,
)

/** Changes made by a restore. */
data class RestoreResult(
    val shelfAdded: Int,
    val historyAdded: Int,
    val settingsRestored: Boolean,
    val tasteRestored: Boolean,
)

/** Writes and reads [AppBackup] files. */
class BackupManager(
    private val settings: SettingsRepository,
    private val bookshelf: BookshelfRepository,
    private val history: ReadingHistoryRepository,
    private val taste: TasteRepository,
    private val appVersion: String,
    private val clock: () -> Long = System::currentTimeMillis,
) {
    /** Backup of the current data as JSON text. */
    fun export(): String {
        val encoded = Json.parseToJsonElement(SettingsCodec.encode(settings.settings.value)).jsonObject
        val backup = AppBackup(
            format = AppBackup.Format,
            createdAt = clock(),
            appVersion = appVersion,
            settings = JsonObject(encoded - DeviceKeys),
            shelf = bookshelf.shelf.value,
            history = history.records.value,
            taste = taste.state.value,
        )
        return JsonFormat.encodeToString(AppBackup.serializer(), backup)
    }

    /** Contents of [text]; null when it is not a backup of this app. */
    fun preview(text: String): BackupPreview? = parse(text)?.let { backup ->
        BackupPreview(
            createdAt = backup.createdAt,
            appVersion = backup.appVersion,
            shelfAlbums = backup.shelf?.albums?.size ?: 0,
            historyRecords = backup.history.size,
            hasSettings = backup.settings != null,
            hasTaste = backup.taste != null,
        )
    }

    /**
     * Restores [text]: shelf and history are merged, settings and the taste profile are replaced.
     * Agreement, home background and update state of this device stay. Returns null when [text] is not a backup.
     */
    fun restore(text: String): RestoreResult? {
        val backup = parse(text) ?: return null
        val shelfAdded = backup.shelf?.let(bookshelf::merge) ?: 0
        val historyAdded = history.merge(backup.history)
        val restoredSettings = backup.settings?.let { SettingsCodec.decode(JsonObject(it - DeviceKeys).toString()) }
        if (restoredSettings != null) settings.update { current -> restoredSettings.keepDeviceValues(current) }
        backup.taste?.let(taste::restore)
        return RestoreResult(
            shelfAdded = shelfAdded,
            historyAdded = historyAdded,
            settingsRestored = restoredSettings != null,
            tasteRestored = backup.taste != null,
        )
    }

    private fun parse(text: String): AppBackup? =
        runCatching { JsonFormat.decodeFromString(AppBackup.serializer(), text) }.getOrNull()?.takeIf { it.format == AppBackup.Format }

    private fun AppSettings.keepDeviceValues(current: AppSettings): AppSettings = copy(
        agreementVersion = current.agreementVersion,
        homeBackground = current.homeBackground,
        lastUpdateCheck = current.lastUpdateCheck,
        skippedUpdate = current.skippedUpdate,
    )

    private companion object {
        /** Settings tied to this device or this install; never written to a backup. */
        val DeviceKeys = setOf("agreementVersion", "homeBackground", "lastUpdateCheck", "skippedUpdate")
        val JsonFormat = Json {
            ignoreUnknownKeys = true
            encodeDefaults = true
        }
    }
}
