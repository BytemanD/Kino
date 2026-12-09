package com.byteman.kino.playback

import com.byteman.kino.echohub.data.EchoHubException
import com.byteman.kino.echohub.data.EchoHubHistoryStore
import com.byteman.kino.echohub.data.EchoHubRepository
import com.byteman.kino.echohub.model.EchoHubEpisode
import com.byteman.kino.echohub.model.EchoHubHistoryEntry
import com.byteman.kino.echohub.model.EchoHubMovie
import com.byteman.kino.echohub.model.EchoHubPlayInfo
import com.byteman.kino.model.MediaItem
import com.byteman.kino.model.MediaType
import com.byteman.kino.model.PlaybackProgress

/**
 * EchoHub 播放来源。
 *
 * 每次进入播放器都会重新请求 play-info（直链有时效），同一部影片内换集复用
 * 几分钟内的缓存；播放进度写入独立的观看历史，不碰本地媒体库。
 */
class EchoHubPlaybackSource(
    private val repository: EchoHubRepository,
    private val historyStore: EchoHubHistoryStore,
    private val movieId: String,
    private val sourceIndex: Int,
    private val episodeIndex: Int,
) : PlaybackSource {
    override val isOnline: Boolean get() = true

    val initialMediaId: String = mediaId(movieId, sourceIndex, episodeIndex)

    private var activeMovieId: String = movieId
    private var cachedInfo: EchoHubPlayInfo? = null
    private var cachedAt: Long = 0L

    override suspend fun load(mediaId: String): PlaybackSession? {
        val ref = parseMediaId(mediaId) ?: MediaRef(movieId, sourceIndex, episodeIndex)
        activeMovieId = ref.movieId.ifBlank { movieId }
        val info = playInfo()
        val source =
            info.sources.getOrNull(ref.sourceIndex)
                ?: throw EchoHubException(
                    EchoHubException.Kind.API,
                    "该影片的播放源已失效，请返回详情页重新选择",
                )
        val episodes =
            source.episodes.map { episode ->
                episode.toMediaItem(ref.movieId, ref.sourceIndex, info)
            }
        val selected =
            episodes.getOrNull(ref.episodeIndex)
                ?: throw EchoHubException(
                    EchoHubException.Kind.API,
                    "该集已不存在，请返回详情页重新选择",
                )
        return PlaybackSession(media = selected, episodes = episodes)
    }

    override suspend fun loadProgress(mediaId: String): PlaybackProgress {
        val ref = parseMediaId(mediaId) ?: return PlaybackProgress()
        val entry = historyStore.find(ref.movieId, ref.sourceIndex, ref.episodeIndex)
            ?: return PlaybackProgress()
        return PlaybackProgress(
            positionMs = entry.positionMs,
            durationMs = entry.durationMs,
            lastPlayedAt = entry.updatedAt,
            completed =
                entry.durationMs > 0L &&
                    entry.positionMs >= entry.durationMs - COMPLETION_TOLERANCE_MS,
        )
    }

    override suspend fun saveProgress(
        mediaId: String,
        positionMs: Long,
        durationMs: Long,
    ) {
        val ref = parseMediaId(mediaId) ?: return
        val info = cachedInfo ?: return
        val source = info.sources.getOrNull(ref.sourceIndex) ?: return
        val episode = source.episodes.getOrNull(ref.episodeIndex) ?: return
        val detail = info.detail
        historyStore.save(
            EchoHubHistoryEntry(
                movieId = ref.movieId,
                name = detail.name,
                picture = detail.picture,
                year = detail.year,
                score = detail.score,
                remarks = detail.remarks,
                overview = detail.overview,
                sourceIndex = ref.sourceIndex,
                sourceName = source.name,
                episodeIndex = ref.episodeIndex,
                episodeLabel = episode.label,
                positionMs = positionMs.coerceAtLeast(0L),
                durationMs = durationMs.coerceAtLeast(0L),
            ),
        )
    }

    override fun invalidate() {
        cachedInfo = null
        cachedAt = 0L
    }

    private suspend fun playInfo(): EchoHubPlayInfo {
        val cached = cachedInfo
        if (cached != null && System.currentTimeMillis() - cachedAt < CACHE_TTL_MS) {
            return cached
        }
        return repository.playInfo(activeMovieId).also { info ->
            cachedInfo = info
            cachedAt = System.currentTimeMillis()
        }
    }

    private fun EchoHubEpisode.toMediaItem(
        movieId: String,
        sourceIndex: Int,
        info: EchoHubPlayInfo,
    ): MediaItem {
        val detail = info.detail
        return MediaItem(
            id = mediaId(movieId, sourceIndex, index),
            filePath = link,
            fileName = detail.name,
            mediaType = MediaType.MOVIE,
            title = detail.name,
            subtitle = detail.subTitle.ifBlank { detail.year.takeIf { it > 0 }?.toString().orEmpty() },
            overview = detail.overview.ifBlank { detail.remarks },
            voteAverage = detail.score,
            year = detail.year,
            episodeTitle = label,
            posterPath = detail.picture,
            backdropPath = detail.pictureSlide.ifBlank { detail.picture },
            director = detail.director,
            cast = detail.actor,
            genres = detail.classTag,
            source = EchoHubMovie.SOURCE,
        )
    }

    private data class MediaRef(
        val movieId: String,
        val sourceIndex: Int,
        val episodeIndex: Int,
    )

    private fun parseMediaId(value: String): MediaRef? {
        val parts = value.split(':')
        if (parts.size != 4 || parts[0] != PREFIX) return null
        return MediaRef(
            movieId = parts[1],
            sourceIndex = parts[2].toIntOrNull() ?: return null,
            episodeIndex = parts[3].toIntOrNull() ?: return null,
        )
    }

    private companion object {
        const val PREFIX = "echohub"
        const val CACHE_TTL_MS = 3 * 60 * 1000L
        const val COMPLETION_TOLERANCE_MS = 5_000L

        fun mediaId(
            movieId: String,
            sourceIndex: Int,
            episodeIndex: Int,
        ): String = "$PREFIX:$movieId:$sourceIndex:$episodeIndex"
    }
}
