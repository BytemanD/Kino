package com.cinewall.app.utils

import com.cinewall.app.model.MediaItem
import com.cinewall.app.model.MediaType
import org.junit.Assert.assertEquals
import org.junit.Test

/** 海报墙聚合：同一部剧的多集只占一张卡片。 */
class MediaAggregatorTest {
    private fun episode(
        id: String,
        fileName: String,
        season: Int,
        episodeNumber: Int,
        path: String = "/storage/emulated/0/TV/聪明镇[全10集]/$fileName.mkv",
    ) = MediaItem(
        id = id,
        filePath = path,
        fileName = fileName,
        mediaType = MediaType.TV_SHOW,
        title = fileName,
        seasonNumber = season,
        episodeNumber = episodeNumber,
    )

    @Test
    fun `电影原样保留`() {
        val movie =
            MediaItem(
                id = "m1",
                filePath = "/movies/a.mkv",
                fileName = "a",
                mediaType = MediaType.MOVIE,
                title = "A",
            )
        val result = listOf(movie).aggregateForDisplay()
        assertEquals(1, result.size)
        assertEquals("m1", result[0].id)
    }

    @Test
    fun `同一部剧聚合成一张卡片`() {
        val episodes =
            listOf(
                episode("e2", "聪明镇.S01E02", 1, 2),
                episode("e1", "聪明镇.S01E01", 1, 1),
            )
        val result = episodes.aggregateForDisplay()
        assertEquals(1, result.size)
        val card = result[0]
        // 卡片 id 用排序后的首集，详情页才能按剧名取出全部集数
        assertEquals("e1", card.id)
        assertEquals("共 2 集", card.subtitle)
        assertEquals("聪明镇", card.title)
        assertEquals(0, card.seasonNumber)
        assertEquals(0, card.episodeNumber)
    }

    @Test
    fun `不同剧各自成卡`() {
        val items =
            listOf(
                episode("a1", "剧A.S01E01", 1, 1, "/tv/剧A/剧A.S01E01.mkv"),
                episode("b1", "剧B.S01E01", 1, 1, "/tv/剧B/剧B.S01E01.mkv"),
            )
        assertEquals(2, items.aggregateForDisplay().size)
    }

    @Test
    fun `通用目录名不当作剧名`() {
        val items = listOf(episode("e1", "聪明镇.S01E01", 1, 1, "/tv/Movies/聪明镇.S01E01.mkv"))
        // Movies 是通用目录名，回退到文件名提取的剧名
        assertEquals("聪明镇", items.aggregateForDisplay()[0].title)
    }
}
