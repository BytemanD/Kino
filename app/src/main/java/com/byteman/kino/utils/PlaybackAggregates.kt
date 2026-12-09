package com.byteman.kino.utils

import com.byteman.kino.model.MediaItem
import com.byteman.kino.model.MediaType
import com.byteman.kino.model.PlaybackProgress
import com.byteman.kino.scanner.TvShowMatcher

/**
 * 计算每张展示卡片的播放进度：
 * - 电影：卡片 id 就是媒体 id，直接取自身进度；
 * - 剧集：卡片 id 是首集 id，进度取全剧所有集的平均观看比例。
 *
 * [loadProgress] 由调用方提供（读 SharedPreferences），本函数保持纯逻辑、可在 JVM 单测。
 */
fun computeProgressByCard(
    items: List<MediaItem>,
    cards: List<MediaItem>,
    loadProgress: (String) -> PlaybackProgress,
): Map<String, PlaybackProgress> = ProgressGroups(items, cards).compute(loadProgress)

/**
 * 预先把条目按「卡片 → 该卡片包含的媒体 id」分组。
 *
 * 播放进度每几秒落盘一次、每次变化都要重算首页 / 媒体库的进度；
 * 从文件名提取剧名（正则）是其中最慢的一步，所以只在媒体库变化时分组一次，
 * 之后进度变化只做查表和求平均。
 */
class ProgressGroups(
    items: List<MediaItem>,
    cards: List<MediaItem>,
) {
    private class ShowGroup(
        val cardId: String,
        val episodeIds: List<String>,
    )

    private val movies: List<MediaItem> = cards.filter { it.mediaType == MediaType.MOVIE }
    private val shows: List<ShowGroup>

    init {
        // 剧集：数据库里一集一条，卡片 id 来自真实首集，用首集的剧名做 key；
        // 不能再用 showTitle(card.fileName)，它会对已去掉季集标记的剧名再截断一次。
        val titleByEpisodeId = HashMap<String, String>()
        val episodeIdsByTitle = HashMap<String, MutableList<String>>()
        for (item in items) {
            if (item.mediaType != MediaType.TV_SHOW) continue
            val title = TvShowMatcher.showTitle(item.fileName)
            titleByEpisodeId[item.id] = title
            episodeIdsByTitle.getOrPut(title) { mutableListOf() }.add(item.id)
        }
        shows =
            cards.filter { it.mediaType == MediaType.TV_SHOW }.mapNotNull { card ->
                val title = titleByEpisodeId[card.id] ?: return@mapNotNull null
                ShowGroup(card.id, episodeIdsByTitle[title].orEmpty())
            }
    }

    fun compute(loadProgress: (String) -> PlaybackProgress): Map<String, PlaybackProgress> {
        val progressByCard = mutableMapOf<String, PlaybackProgress>()

        // 电影：卡片 id 就是媒体 id
        for (movie in movies) {
            val progress = loadProgress(movie.id)
            if (progress.hasPlayed) progressByCard[movie.id] = progress
        }

        // 整部剧的进度按所有子集平均计算，而不是只用最后播放的那一集。
        for (show in shows) {
            val progresses = show.episodeIds.map(loadProgress)
            if (progresses.none { it.hasPlayed }) continue
            val totalFraction =
                progresses.sumOf { progress ->
                    when {
                        progress.completed -> 1.0
                        progress.durationMs > 0L -> progress.fraction.toDouble()
                        else -> 0.0
                    }
                }.toFloat()
            progressByCard[show.cardId] =
                PlaybackProgress(
                    lastPlayedAt = progresses.maxOf { it.lastPlayedAt },
                    completed = progresses.all { it.completed },
                    aggregateFraction = (totalFraction / progresses.size).coerceIn(0f, 1f),
                )
        }
        return progressByCard
    }
}
