package com.byteman.kino.ui.player

import androidx.media3.common.text.Cue
import androidx.media3.extractor.text.CuesWithTiming
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Test

/** 字幕偏移：整段时间平移、片头截断与丢弃。 */
class SubtitleOffsetTest {
    private fun cues(
        startUs: Long,
        endUs: Long,
    ): CuesWithTiming = CuesWithTiming(listOf(Cue.Builder().setText("hi").build()), startUs, endUs - startUs)

    @Test
    fun `偏移为零返回原对象`() {
        val original = cues(1_000, 2_000)
        assertSame(original, OffsetSubtitleParser.shift(original, 0))
    }

    @Test
    fun `延后平移起止时间`() {
        val shifted = OffsetSubtitleParser.shift(cues(1_000, 2_000), 500)
        assertEquals(1_500, shifted!!.startTimeUs)
        assertEquals(2_500, shifted.endTimeUs)
    }

    @Test
    fun `提前超出片头的部分被截断`() {
        val shifted = OffsetSubtitleParser.shift(cues(1_000, 2_000), -1_500)
        assertEquals(0, shifted!!.startTimeUs)
        assertEquals(500, shifted.endTimeUs)
    }

    @Test
    fun `提前后完全落在片头之前的丢弃`() {
        assertNull(OffsetSubtitleParser.shift(cues(1_000, 2_000), -2_000))
        assertNull(OffsetSubtitleParser.shift(cues(1_000, 2_000), -3_000))
    }
}
