@file:androidx.annotation.OptIn(UnstableApi::class)

package com.byteman.kino.ui.player

import androidx.media3.common.Format
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.text.SubtitleDecoderFactory
import androidx.media3.extractor.text.CuesWithTiming
import androidx.media3.extractor.text.DefaultSubtitleParserFactory
import androidx.media3.extractor.text.SimpleSubtitleDecoder
import androidx.media3.extractor.text.Subtitle
import androidx.media3.extractor.text.SubtitleDecoder
import androidx.media3.extractor.text.SubtitleParser
import java.util.function.Consumer

/**
 * 字幕时间轴偏移：把解析出的每条字幕整体平移 [offsetUsProvider] 给出的微秒数。
 *
 * 包在 media3 的字幕解析器外面，渲染器与解析器本身不动：
 * - 外挂字幕和容器内嵌字幕都由播放器的字幕解码器解析，把这个工厂接进解码器即可生效；
 * - 偏移量在每次解析时读取，所以改完偏移后让字幕重新解析一遍就能生效。
 */
@UnstableApi
class OffsetSubtitleParser(
    private val delegate: SubtitleParser,
    private val offsetUsProvider: () -> Long,
) : SubtitleParser {
    override fun parse(
        data: ByteArray,
        offset: Int,
        length: Int,
        outputOptions: SubtitleParser.OutputOptions,
        output: Consumer<CuesWithTiming>,
    ) {
        delegate.parse(data, offset, length, outputOptions) { cues ->
            shift(cues, offsetUsProvider())?.let(output::accept)
        }
    }

    override fun getCueReplacementBehavior(): Int = delegate.cueReplacementBehavior

    override fun reset() = delegate.reset()

    companion object {
        /**
         * 平移一组字幕：正值延后、负值提前。
         * 提前后整段落在片头之前的丢弃；只有一部分落在片头之前的，从 0 开始显示。
         */
        fun shift(
            cues: CuesWithTiming,
            offsetUs: Long,
        ): CuesWithTiming? {
            if (offsetUs == 0L) return cues
            val start = cues.startTimeUs + offsetUs
            val end = cues.endTimeUs + offsetUs
            if (end <= 0L) return null
            val visibleStart = start.coerceAtLeast(0L)
            return CuesWithTiming(cues.cues, visibleStart, end - visibleStart)
        }
    }
}

/** 产出的每个解析器都带同样的偏移；偏移量解析时才读取，工厂本身不需要重建。 */
@UnstableApi
class OffsetSubtitleParserFactory @androidx.annotation.OptIn(UnstableApi::class) constructor
    (
    private val delegate: SubtitleParser.Factory,
    private val offsetUsProvider: () -> Long,
) : SubtitleParser.Factory {
    override fun supportsFormat(format: Format): Boolean = delegate.supportsFormat(format)

    override fun getCueReplacementBehavior(format: Format): Int = delegate.getCueReplacementBehavior(format)

    override fun create(format: Format): SubtitleParser = OffsetSubtitleParser(delegate.create(format), offsetUsProvider)
}

/**
 * 替换 [SubtitleDecoderFactory.DEFAULT]：解析器支持的格式（srt/ass/vtt 等）走偏移解码器，
 * 其余（CEA-608/708 这类内嵌字幕）原样交给默认实现，行为不变。
 */
@UnstableApi
class OffsetSubtitleDecoderFactory @androidx.annotation.OptIn(UnstableApi::class) constructor
    (
    private val offsetUsProvider: () -> Long,
    private val parserFactory: SubtitleParser.Factory = DefaultSubtitleParserFactory(),
) : SubtitleDecoderFactory {
    private val stock = SubtitleDecoderFactory.DEFAULT

    override fun supportsFormat(format: Format): Boolean = stock.supportsFormat(format)

    override fun createDecoder(format: Format): SubtitleDecoder =
        if (parserFactory.supportsFormat(format)) {
            OffsetSubtitleDecoder(OffsetSubtitleParser(parserFactory.create(format), offsetUsProvider))
        } else {
            stock.createDecoder(format)
        }
}

/** 与 media3 内置的字幕解码器等价，只是解析器换成了带偏移的版本。 */
@UnstableApi
class OffsetSubtitleDecoder @androidx.annotation.OptIn(UnstableApi::class) constructor
    (
    private val parser: SubtitleParser,
) : SimpleSubtitleDecoder("OffsetSubtitleDecoder") {
    override fun decode(
        data: ByteArray,
        length: Int,
        reset: Boolean,
    ): Subtitle {
        if (reset) parser.reset()
        return parser.parseToLegacySubtitle(data, 0, length)
    }
}
