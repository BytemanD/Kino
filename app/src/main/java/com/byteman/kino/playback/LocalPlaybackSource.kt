package com.byteman.kino.playback

import com.byteman.kino.model.MediaItem
import com.byteman.kino.model.MediaType
import com.byteman.kino.model.PlaybackProgress
import com.byteman.kino.repository.MediaRepository
import com.byteman.kino.scanner.TvShowMatcher

/** 本地媒体库播放来源：保持原来的 Room / SharedPreferences 行为。 */
class LocalPlaybackSource(
    private val mediaRepository: MediaRepository,
) : PlaybackSource {
    override suspend fun load(mediaId: String): PlaybackSession? {
        val media = mediaRepository.getItemById(mediaId) ?: return null
        val episodes =
            if (media.mediaType == MediaType.TV_SHOW) {
                val showTitle = TvShowMatcher.showTitle(media.fileName)
                mediaRepository.getAllMediaOnce()
                    .filter {
                        it.mediaType == MediaType.TV_SHOW &&
                            TvShowMatcher.showTitle(it.fileName) == showTitle
                    }.sortedWith(compareBy<MediaItem> { it.seasonNumber }.thenBy { it.episodeNumber })
            } else {
                emptyList()
            }
        return PlaybackSession(media = media, episodes = episodes)
    }

    override suspend fun loadProgress(mediaId: String): PlaybackProgress =
        mediaRepository.loadPlaybackProgress(mediaId)

    override suspend fun saveProgress(
        mediaId: String,
        positionMs: Long,
        durationMs: Long,
    ) {
        mediaRepository.savePlaybackProgress(mediaId, positionMs, durationMs)
    }
}
