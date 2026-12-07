package com.byteman.kino.model

/** 单个媒体的播放进度记录。 */
data class PlaybackProgress(
    /** 上次播放到的位置（毫秒） */
    val positionMs: Long = 0L,
    /** 视频总时长（毫秒），0 表示尚未知 */
    val durationMs: Long = 0L,
    /** 最后一次播放时间（epoch millis），0 表示从未播放过 */
    val lastPlayedAt: Long = 0L,
    /** 是否已经看完 */
    val completed: Boolean = false,
    /** 剧集聚合进度：存在时优先于 position/duration 计算（整部剧所有集的平均值） */
    val aggregateFraction: Float? = null,
) {
    /** 0f..1f 的观看进度；已完成固定按 100% 显示。 */
    val fraction: Float
        get() =
            when {
                completed -> 1f
                aggregateFraction != null -> aggregateFraction.coerceIn(0f, 1f)
                durationMs <= 0L -> 0f
                else -> (positionMs.toFloat() / durationMs).coerceIn(0f, 1f)
            }

    /** 是否应该出现在“最近播放”里。 */
    val hasPlayed: Boolean get() = lastPlayedAt > 0L || positionMs > 0L
}
