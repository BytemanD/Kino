package com.byteman.kino.utils

import com.byteman.kino.model.MediaItem
import com.byteman.kino.model.MediaType
import com.byteman.kino.model.PlaybackProgress
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** 卡片播放进度聚合：电影直接取自身进度，剧集取全剧平均。 */
class PlaybackAggregatesTest {
    private fun movie(id: String) =
        MediaItem(
            id = id,
            filePath = "/movies/$id.mkv",
            fileName = id,
            mediaType = MediaType.MOVIE,
        )

    private fun episode(
        id: String,
        fileName: String,
        season: Int = 1,
        episodeNumber: Int,
    ) = MediaItem(
        id = id,
        filePath = "/tv/$fileName/$fileName.mkv",
        fileName = fileName,
        mediaType = MediaType.TV_SHOW,
        seasonNumber = season,
        episodeNumber = episodeNumber,
    )

    private fun progress(
        positionMs: Long = 0L,
        durationMs: Long = 0L,
        lastPlayedAt: Long = 0L,
        completed: Boolean = false,
    ) = PlaybackProgress(
        positionMs = positionMs,
        durationMs = durationMs,
        lastPlayedAt = lastPlayedAt,
        completed = completed,
    )

    @Test
    fun `电影进度直接映射到卡片`() {
        val items = listOf(movie("m1"))
        val result =
            computeProgressByCard(items, items, { id ->
                if (id == "m1") progress(positionMs = 500, durationMs = 1000, lastPlayedAt = 9) else progress()
            })
        assertEquals(0.5f, result["m1"]?.fraction ?: -1f, 0.001f)
    }

    @Test
    fun `剧集进度取全剧平均`() {
        val e1 = episode("e1", "Show", episodeNumber = 1)
        val e2 = episode("e2", "Show", episodeNumber = 2)
        val items = listOf(e1, e2)
        val progressById =
            mapOf(
                "e1" to progress(positionMs = 500, durationMs = 1000, lastPlayedAt = 9),
                // e2 从未播放
            )
        val result = computeProgressByCard(items, items) { progressById[it] ?: progress() }
        val card = result["e1"]
        assertEquals(0.25f, card?.aggregateFraction ?: -1f, 0.001f)
        assertFalse(card?.completed ?: true)
    }

    @Test
    fun `全部看完的剧集标记为已完成`() {
        val e1 = episode("e1", "Show", episodeNumber = 1)
        val e2 = episode("e2", "Show", episodeNumber = 2)
        val items = listOf(e1, e2)
        val progressById =
            mapOf(
                "e1" to progress(completed = true, lastPlayedAt = 9),
                "e2" to progress(completed = true, lastPlayedAt = 8),
            )
        val result = computeProgressByCard(items, items) { progressById[it] ?: progress() }
        assertTrue(result["e1"]?.completed ?: false)
        assertEquals(1f, result["e1"]?.fraction ?: -1f, 0.001f)
    }

    @Test
    fun `从未播放的剧集不出现`() {
        val e1 = episode("e1", "Show", episodeNumber = 1)
        val items = listOf(e1)
        val result = computeProgressByCard(items, items) { progress() }
        assertTrue(result.isEmpty())
    }
}
