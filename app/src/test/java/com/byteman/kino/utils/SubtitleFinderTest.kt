package com.byteman.kino.utils

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** 外挂字幕匹配：同名 + 语言/标记后缀 + 优先级。 */
class SubtitleFinderTest {
    @Test
    fun `完全同名字幕`() {
        assertTrue(SubtitleFinder.matches("Movie.srt", "Movie"))
        assertTrue(SubtitleFinder.matches("movie.SRT", "Movie"))
        assertTrue(SubtitleFinder.matches("Movie.ass", "Movie"))
    }

    @Test
    fun `语言后缀变体`() {
        assertTrue(SubtitleFinder.matches("Movie.zh.srt", "Movie"))
        assertTrue(SubtitleFinder.matches("Movie.CHS.srt", "Movie"))
        assertTrue(SubtitleFinder.matches("Movie.zh-CN.srt", "Movie"))
        assertTrue(SubtitleFinder.matches("Movie.zh-Hans.srt", "Movie"))
        assertTrue(SubtitleFinder.matches("Movie.zh_Hant.srt", "Movie"))
        assertTrue(SubtitleFinder.matches("Movie.chs&eng.srt", "Movie"))
        assertTrue(SubtitleFinder.matches("Movie 简体.srt", "Movie"))
        assertTrue(SubtitleFinder.matches("Movie简体.srt", "Movie"))
        assertTrue(SubtitleFinder.matches("Movie.zh.default.forced.srt", "Movie"))
        assertTrue(SubtitleFinder.matches("Movie.eng.sdh.srt", "Movie"))
    }

    @Test
    fun `不同片名或扩展名不误判`() {
        // 另一部片（片名只是前缀相同）
        assertFalse(SubtitleFinder.matches("MovieMania.srt", "Movie"))
        assertFalse(SubtitleFinder.matches("Movie2.srt", "Movie"))
        assertFalse(SubtitleFinder.matches("Movies.zh.srt", "Movie"))
        assertFalse(SubtitleFinder.matches("Movie 2.srt", "Movie"))
        assertFalse(SubtitleFinder.matches("Movie.2.srt", "Movie"))
        // 后缀里夹了不认识的标记，宁可错过也不误挂
        assertFalse(SubtitleFinder.matches("Movie.zh.unknown.srt", "Movie"))
        assertFalse(SubtitleFinder.matches("Other.zh.srt", "Movie"))
        // 不是字幕
        assertFalse(SubtitleFinder.matches("Movie.txt", "Movie"))
        assertFalse(SubtitleFinder.matches("Movie.mkv", "Movie"))
        assertFalse(SubtitleFinder.matches(".srt", "Movie"))
    }

    @Test
    fun `同名优先于带后缀`() {
        val candidates = listOf("Movie.zh.srt", "Movie.srt")
        assertEquals("Movie.srt", SubtitleFinder.pickBest(candidates, "Movie"))
    }

    @Test
    fun `简体优先于繁体 繁体优先于英文`() {
        assertEquals("Movie.chs.srt", SubtitleFinder.pickBest(listOf("Movie.en.srt", "Movie.cht.srt", "Movie.chs.srt"), "Movie"))
        assertEquals("Movie.繁中.srt", SubtitleFinder.pickBest(listOf("Movie.en.srt", "Movie.繁中.srt"), "Movie"))
        assertEquals("Movie.zh-CN.srt", SubtitleFinder.pickBest(listOf("Movie.en.srt", "Movie.zh-CN.srt"), "Movie"))
    }

    @Test
    fun `繁体标记优先于泛中文`() {
        // zh-Hant / zh-TW 虽然带 zh，但应按繁体排序
        assertEquals("Movie.zh.srt", SubtitleFinder.pickBest(listOf("Movie.zh-Hant.srt", "Movie.zh.srt"), "Movie"))
        assertEquals("Movie.zh.srt", SubtitleFinder.pickBest(listOf("Movie.zh-TW.srt", "Movie.zh.srt"), "Movie"))
        assertEquals("Movie.zh-Hant.srt", SubtitleFinder.pickBest(listOf("Movie.en.srt", "Movie.zh-Hant.srt"), "Movie"))
    }

    @Test
    fun `其它标记排在英文之后`() {
        assertEquals("Movie.en.srt", SubtitleFinder.pickBest(listOf("Movie.forced.srt", "Movie.en.srt"), "Movie"))
        assertEquals("Movie.forced.srt", SubtitleFinder.pickBest(listOf("Movie.forced.srt"), "Movie"))
    }

    @Test
    fun `优先级函数`() {
        assertEquals(0, SubtitleFinder.suffixRank(""))
        assertEquals(1, SubtitleFinder.suffixRank(".zh-CN"))
        assertEquals(1, SubtitleFinder.suffixRank(".chs&eng"))
        assertEquals(1, SubtitleFinder.suffixRank("简体"))
        assertEquals(2, SubtitleFinder.suffixRank(".zh-Hant"))
        assertEquals(2, SubtitleFinder.suffixRank(".zh-TW"))
        assertEquals(3, SubtitleFinder.suffixRank(".en"))
        assertEquals(4, SubtitleFinder.suffixRank(".forced"))
    }

    @Test
    fun `没有匹配返回空`() {
        assertNull(SubtitleFinder.pickBest(listOf("Other.srt", "Movie.txt"), "Movie"))
    }
}
