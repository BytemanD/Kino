package com.byteman.kino.playback

import com.byteman.kino.model.MediaItem
import com.byteman.kino.model.PlaybackProgress

/** 播放器一次加载所需的媒体与可切换剧集。 */
data class PlaybackSession(
    val media: MediaItem,
    val episodes: List<MediaItem> = emptyList(),
)

/**
 * 播放数据来源抽象。
 *
 * 本地媒体来自 Room + SharedPreferences，在线媒体来自 EchoHub 接口 + 独立的观看历史；
 * PlayerViewModel 只依赖这层接口，不感知数据来自哪里。
 */
interface PlaybackSource {
    val isOnline: Boolean get() = false

    /** 加载媒体；在线源会在这里请求播放直链。返回 null 表示条目不存在。 */
    suspend fun load(mediaId: String): PlaybackSession?

    suspend fun loadProgress(mediaId: String): PlaybackProgress

    /**
     * 同步写入播放进度。内部只是 SharedPreferences / Room 的内存写，
     * 用同步接口是因为 onCleared 时 viewModelScope 已经取消，launch 不会执行。
     */
    fun saveProgress(
        mediaId: String,
        positionMs: Long,
        durationMs: Long,
    )

    /** 在线播放失败重试时丢弃缓存的直链；本地源无需处理。 */
    fun invalidate() = Unit
}
