package com.byteman.kino.scraper

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** 搜索标题清洗与相似度打分。 */
class TitleMatcherTest {
    @Test
    fun `清洗英文文件名`() {
        assertEquals("Bloody Smart", TitleMatcher.cleanSearchTitle("Bloody.Smart.S01E05.Episode.5"))
        assertEquals("Show Name", TitleMatcher.cleanSearchTitle("Show.Name.Season.2.1080p"))
    }

    @Test
    fun `清洗中文件名`() {
        assertEquals("聪明镇", TitleMatcher.cleanSearchTitle("聪明镇 第02集"))
        assertEquals("聪明镇", TitleMatcher.cleanSearchTitle("聪明镇 第2季"))
        assertEquals("聪明镇", TitleMatcher.cleanSearchTitle("聪明镇[全10集]"))
    }

    @Test
    fun `完全一致得满分`() {
        val score =
            TitleMatcher.score(
                candidateTitles = listOf("聪明镇"),
                candidateYear = null,
                wantedTitle = "聪明镇",
                wantedYear = null,
            )
        assertEquals(1.0, score, 1e-9)
    }

    @Test
    fun `年份一致有加分`() {
        val same =
            TitleMatcher.score(listOf("Show"), 2020, "Show", 2020)
        val far =
            TitleMatcher.score(listOf("Show"), 2010, "Show", 2020)
        assertTrue(same > far)
        assertTrue(same >= TitleMatcher.THRESHOLD)
    }

    @Test
    fun `完全不同的标题低于阈值`() {
        val score =
            TitleMatcher.score(
                candidateTitles = listOf("另一部剧"),
                candidateYear = null,
                wantedTitle = "聪明镇",
                wantedYear = null,
            )
        assertTrue(score < TitleMatcher.THRESHOLD)
    }
}
