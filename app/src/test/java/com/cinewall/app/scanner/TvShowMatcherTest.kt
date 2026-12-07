package com.cinewall.app.scanner

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** 剧集文件名识别：重点是只有集号的命名不能被记成 S02E00。 */
class TvShowMatcherTest {
    @Test
    fun `SxxExx 命名`() {
        val result = TvShowMatcher.match("Show.Name.S01E05.1080p.mkv")
        assertTrue(result.isTvShow)
        assertEquals(1, result.season)
        assertEquals(5, result.episode)
    }

    @Test
    fun `双集命名取第一集`() {
        val result = TvShowMatcher.match("Show.Name.S02E03E04.mkv")
        assertTrue(result.isTvShow)
        assertEquals(2, result.season)
        assertEquals(3, result.episode)
    }

    @Test
    fun `NxNN 命名`() {
        val result = TvShowMatcher.match("Show.Name.2x03.mkv")
        assertTrue(result.isTvShow)
        assertEquals(2, result.season)
        assertEquals(3, result.episode)
    }

    @Test
    fun `第几季第几集`() {
        val result = TvShowMatcher.match("聪明镇 第01季第02集.mp4")
        assertTrue(result.isTvShow)
        assertEquals(1, result.season)
        assertEquals(2, result.episode)
    }

    @Test
    fun `只有集号时季号按 1 处理`() {
        val result = TvShowMatcher.match("聪明镇 第02集.mp4")
        assertTrue(result.isTvShow)
        assertEquals(1, result.season)
        assertEquals(2, result.episode)
    }

    @Test
    fun `EP 命名`() {
        val result = TvShowMatcher.match("聪明镇.EP07.mp4")
        assertTrue(result.isTvShow)
        assertEquals(1, result.season)
        assertEquals(7, result.episode)
    }

    @Test
    fun `普通电影不被识别为剧集`() {
        assertFalse(TvShowMatcher.match("Blade.Runner.2049.2017.1080p.mkv").isTvShow)
        assertFalse(TvShowMatcher.match("1917.2019.mkv").isTvShow)
    }

    @Test
    fun `分辨率不会被当成 NxNN`() {
        assertFalse(TvShowMatcher.match("Movie.1920x1080.mkv").isTvShow)
    }

    @Test
    fun `showTitle 去掉季集标记`() {
        assertEquals("Show.Name", TvShowMatcher.showTitle("Show.Name.S01E05.1080p.mkv"))
        assertEquals("聪明镇", TvShowMatcher.showTitle("聪明镇 第02集.mp4"))
        assertEquals("聪明镇", TvShowMatcher.showTitle("聪明镇 第01季第02集.mp4"))
        assertEquals("聪明镇", TvShowMatcher.showTitle("聪明镇.EP07.mp4"))
    }
}
