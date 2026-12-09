package com.byteman.kino.echohub.data

import android.content.Context
import com.byteman.kino.echohub.model.EchoHubHistoryEntry
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject

/**
 * 在线观看历史。
 *
 * 与本地媒体的 Room 进度完全隔离：一部影片一条记录，
 * 记录最近一次播放的源、集和进度，用于“观看历史”和断点续播。
 */
class EchoHubHistoryStore(context: Context) {
    private val prefs =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private val _entries = MutableStateFlow(load())
    val entries: StateFlow<List<EchoHubHistoryEntry>> = _entries.asStateFlow()

    @Synchronized
    fun save(entry: EchoHubHistoryEntry) {
        val now = System.currentTimeMillis()
        val normalized = entry.copy(updatedAt = now)
        val merged =
            buildList {
                add(normalized)
                _entries.value.forEach { old ->
                    if (old.movieId != normalized.movieId) add(old)
                }
            }.take(MAX_ENTRIES)
        _entries.value = merged
        persist(merged)
    }

    fun latestForMovie(movieId: String): EchoHubHistoryEntry? =
        _entries.value.firstOrNull { it.movieId == movieId }

    fun find(
        movieId: String,
        sourceIndex: Int,
        episodeIndex: Int,
    ): EchoHubHistoryEntry? =
        _entries.value.firstOrNull {
            it.movieId == movieId &&
                it.sourceIndex == sourceIndex &&
                it.episodeIndex == episodeIndex
        }

    @Synchronized
    fun clear() {
        _entries.value = emptyList()
        prefs.edit().remove(KEY_ENTRIES).apply()
    }

    private fun load(): List<EchoHubHistoryEntry> {
        val raw = prefs.getString(KEY_ENTRIES, "").orEmpty()
        if (raw.isBlank()) return emptyList()
        val array = runCatching { JSONArray(raw) }.getOrNull() ?: return emptyList()
        return (0 until array.length()).mapNotNull { index ->
            val obj = array.optJSONObject(index) ?: return@mapNotNull null
            val movieId = obj.str("movieId")
            if (movieId.isBlank()) return@mapNotNull null
            EchoHubHistoryEntry(
                movieId = movieId,
                name = obj.str("name"),
                picture = obj.str("picture"),
                year = obj.int("year"),
                score = obj.double("score"),
                remarks = obj.str("remarks"),
                overview = obj.str("overview"),
                sourceIndex = obj.int("sourceIndex"),
                sourceName = obj.str("sourceName"),
                episodeIndex = obj.int("episodeIndex"),
                episodeLabel = obj.str("episodeLabel"),
                positionMs = obj.valueIgnoreCase("positionMs")?.toString()?.toLongOrNull() ?: 0L,
                durationMs = obj.valueIgnoreCase("durationMs")?.toString()?.toLongOrNull() ?: 0L,
                updatedAt = obj.valueIgnoreCase("updatedAt")?.toString()?.toLongOrNull() ?: 0L,
            )
        }.sortedByDescending { it.updatedAt }
    }

    private fun persist(entries: List<EchoHubHistoryEntry>) {
        val array = JSONArray()
        entries.forEach { entry ->
            array.put(
                JSONObject()
                    .put("movieId", entry.movieId)
                    .put("name", entry.name)
                    .put("picture", entry.picture)
                    .put("year", entry.year)
                    .put("score", entry.score)
                    .put("remarks", entry.remarks)
                    .put("overview", entry.overview)
                    .put("sourceIndex", entry.sourceIndex)
                    .put("sourceName", entry.sourceName)
                    .put("episodeIndex", entry.episodeIndex)
                    .put("episodeLabel", entry.episodeLabel)
                    .put("positionMs", entry.positionMs)
                    .put("durationMs", entry.durationMs)
                    .put("updatedAt", entry.updatedAt),
            )
        }
        prefs.edit().putString(KEY_ENTRIES, array.toString()).apply()
    }

    private companion object {
        const val PREFS_NAME = "echohub_history"
        const val KEY_ENTRIES = "entries"
        const val MAX_ENTRIES = 40
    }
}
