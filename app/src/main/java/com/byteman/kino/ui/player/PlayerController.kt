package com.byteman.kino.ui.player

import android.content.Context
import android.graphics.Color
import android.os.Looper
import android.util.Log
import androidx.annotation.OptIn
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.Format
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.common.TrackGroup
import androidx.media3.common.TrackSelectionOverride
import androidx.media3.common.Tracks
import androidx.media3.common.VideoSize
import androidx.media3.common.text.CueGroup
import androidx.media3.common.text.SubtitleStyle
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.Renderer
import androidx.media3.exoplayer.text.TextOutput
import androidx.media3.exoplayer.text.TextRenderer
import androidx.media3.ui.SubtitleView

/** 一条可选轨道（字幕/音轨） */
data class TrackOption(
    val key: String,
    val label: String,
    val groupIndex: Int = -1,
    val trackIndex: Int = -1,
    val selected: Boolean = false,
)

/**
 * 播放器控制器：把 ExoPlayer 的命令封装成一组稳定的方法，
 * 供 PlayerViewModel 调用；生命周期由持有它的 ViewModel 管理。
 */
@OptIn(UnstableApi::class)
class PlayerController(
    context: Context,
    /** 字幕时间轴偏移（微秒）；解析每条字幕时读取，正值延后、负值提前 */
    private val subtitleOffsetUs: () -> Long = { 0L },
) {
    private val renderersFactory =
        object : DefaultRenderersFactory(context) {
            // 字幕解码走带偏移的工厂：外挂字幕和容器内嵌字幕都在这里解析
            override fun buildTextRenderers(
                context: Context,
                textOutput: TextOutput,
                outputLooper: Looper,
                extensionRendererMode: Int,
                out: ArrayList<Renderer>,
            ) {
                out.add(TextRenderer(textOutput, outputLooper, OffsetSubtitleDecoderFactory(subtitleOffsetUs)))
            }
        }.setEnableDecoderFallback(true)

    val player: ExoPlayer = ExoPlayer.Builder(context, renderersFactory).build()
    private var subtitleView: SubtitleView? = null

    var autoNext: Boolean = true
    var rememberSpeed: Boolean = true
    var onEnded: () -> Unit = {}
    var onError: (PlaybackException) -> Unit = {}
    var onBufferingChanged: (Boolean) -> Unit = {}
    var onFormatsChanged: () -> Unit = {}

    // 字幕显示偏好：字号倍率 / 底部留白 / 是否半透明背景
    private var subtitleTextScale = 1.0f
    private var subtitleBottomFraction = 0.08f
    private var subtitleBackground = false

    // 用户一旦在面板里手动选过字幕，就不再自动覆盖他的选择。
    private var textTrackManuallySelected = false
    private var autoSelectingTextTrack = false

    private val listener =
        object : Player.Listener {
            override fun onPlaybackStateChanged(playbackState: Int) {
                onBufferingChanged(playbackState == Player.STATE_BUFFERING)
                if (playbackState == Player.STATE_ENDED) onEnded()
                if (playbackState == Player.STATE_READY) onFormatsChanged()
            }

            override fun onVideoSizeChanged(videoSize: VideoSize) {
                onFormatsChanged()
            }

            override fun onTracksChanged(tracks: Tracks) {
                if (!textTrackManuallySelected) autoSelectPreferredTextTrack(tracks)
                onFormatsChanged()
            }

            override fun onCues(cueGroup: CueGroup) {
                subtitleView?.setCues(cueGroup.cues)
            }

            override fun onPlayerError(error: PlaybackException) {
                Log.e("PlayerController", "playback error: ${error.errorCodeName}", error)
                onBufferingChanged(false)
                onError(error)
            }
        }

    init {
        Log.i("PlayerController", "init")
        player.setAudioAttributes(
            AudioAttributes.Builder()
                .setUsage(C.USAGE_MEDIA)
                .setContentType(C.AUDIO_CONTENT_TYPE_MOVIE)
                .build(),
            true,
        )
        player.setHandleAudioBecomingNoisy(true)
        player.addListener(listener)
    }

    fun prepare(
        mediaItem: MediaItem,
        speed: Float,
        startPositionMs: Long = 0L,
    ) {
        textTrackManuallySelected = false
        player.trackSelectionParameters =
            player.trackSelectionParameters.buildUpon()
                .clearOverridesOfType(C.TRACK_TYPE_TEXT)
                .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, false)
                .build()
        player.setMediaItem(mediaItem, startPositionMs.coerceAtLeast(0L))
        player.playbackParameters = PlaybackParameters(speed.coerceIn(0.5f, 3.0f))
        player.prepare()
        player.playWhenReady = true
    }

    /** 给 Compose 播放器的字幕槽挂 SubtitleView，cue 通过 [Player.Listener.onCues] 推送。 */
    fun bindSubtitleView(view: SubtitleView) {
        subtitleView = view
        // 保留字幕自带的颜色/位置等样式，但字号统一由用户设置决定，
        // 否则 ASS 里写死的字号会让“字幕大小”选项失效。
        view.setApplyEmbeddedStyles(true)
        view.setApplyEmbeddedFontSizes(false)
        applySubtitleStyle()
        // 绑定瞬间可能已经派发过 cue，先同步一次当前字幕。
        view.setCues(player.currentCues.cues)
    }

    fun setSubtitleStyle(
        textScale: Float,
        bottomFraction: Float,
        background: Boolean,
    ) {
        subtitleTextScale = textScale
        subtitleBottomFraction = bottomFraction
        subtitleBackground = background
        applySubtitleStyle()
    }

    private fun applySubtitleStyle() {
        val view = subtitleView ?: return
        view.setStyle(subtitleStyle())
        view.setBottomPaddingFraction(subtitleBottomFraction)
        view.setFractionalTextSize(SUBTITLE_TEXT_SIZE_FRACTION * subtitleTextScale)
    }

    private fun subtitleStyle(): SubtitleStyle =
        SubtitleStyle
            .Builder()
            .setForegroundColor(Color.WHITE)
            .setBackgroundColor(if (subtitleBackground) 0x99000000.toInt() else Color.TRANSPARENT)
            .setWindowColor(Color.TRANSPARENT)
            .setEdgeType(SubtitleStyle.EDGE_TYPE_OUTLINE)
            .setEdgeColor(Color.BLACK)
            .build()

    fun retry() {
        player.prepare()
        player.playWhenReady = true
    }

    fun release() {
        player.removeListener(listener)
        subtitleView?.setCues(emptyList())
        subtitleView = null
        player.release()
    }

    fun playPause() {
        // 用播放意图而不是 isPlaying：缓冲/seek 时 isPlaying 会短暂为 false，
        // 按这个判断会把“暂停”变成无效的 play()。
        if (player.playWhenReady) player.pause() else player.play()
    }

    fun pause() {
        player.playWhenReady = false
    }

    val isPlaying: Boolean get() = player.isPlaying

    val position: Long get() = player.currentPosition

    val duration: Long get() = player.duration.takeIf { it != C.TIME_UNSET } ?: 0L

    fun seekTo(ms: Long) {
        val total = duration
        player.seekTo(ms.coerceIn(0L, total.takeIf { it > 0 } ?: Long.MAX_VALUE))
    }

    fun setSpeed(speed: Float) {
        val value = speed.coerceIn(0.5f, 3.0f)
        player.playbackParameters = PlaybackParameters(value)
        Log.i("Player", " ${player.hashCode()} set speed: $value")
    }

    /** 列出指定类型（字幕/音轨）的可选项，第一项固定为“关闭/默认”。 */
    fun trackOptions(type: Int): List<TrackOption> {
        val options = mutableListOf<TrackOption>()
        options +=
            if (type == C.TRACK_TYPE_TEXT) {
                TrackOption(key = "off", label = "关闭字幕", selected = !player.currentTracks.isTypeSelected(type))
            } else {
                TrackOption(key = "default", label = "默认音轨", selected = !hasOverride(type))
            }
        player.currentTracks.groups.forEachIndexed { groupIndex, group ->
            if (group.type != type) return@forEachIndexed
            for (i in 0 until group.length) {
                if (!group.isTrackSupported(i)) continue
                val format = group.getTrackFormat(i)
                val base =
                    format.label?.takeIf { it.isNotBlank() }
                        ?: format.language?.takeIf { it.isNotBlank() && it != "und" }
                        ?: "轨道 ${i + 1}"
                val detail =
                    when (type) {
                        C.TRACK_TYPE_AUDIO -> {
                            val parts = mutableListOf<String>()
                            if (format.channelCount > 0) parts += "${format.channelCount}ch"
                            if (format.bitrate > 0) parts += "${format.bitrate / 1000}kbps"
                            if (parts.isEmpty()) "" else " (${parts.joinToString(" ")})"
                        }
                        C.TRACK_TYPE_TEXT -> format.language?.takeIf { it.isNotBlank() && it != "und" }?.let { " · $it" } ?: ""
                        else -> ""
                    }
                options +=
                    TrackOption(
                        key = "$groupIndex:$i",
                        label = base + detail,
                        groupIndex = groupIndex,
                        trackIndex = i,
                        selected = group.isTrackSelected(i),
                    )
            }
        }
        return options
    }

    private fun hasOverride(type: Int): Boolean = player.trackSelectionParameters.overrides.values.any { it.type == type }

    fun selectTrack(
        type: Int,
        option: TrackOption,
    ) {
        if (type == C.TRACK_TYPE_TEXT) textTrackManuallySelected = true
        val builder = player.trackSelectionParameters.buildUpon()
        when (option.key) {
            "off" -> {
                builder.clearOverridesOfType(type).setTrackTypeDisabled(type, true)
            }
            "default" -> {
                builder.clearOverridesOfType(type).setTrackTypeDisabled(type, false)
            }
            else -> {
                val group: TrackGroup? = player.currentTracks.groups.getOrNull(option.groupIndex)?.mediaTrackGroup
                if (group != null) {
                    builder.setTrackTypeDisabled(type, false)
                        .setOverrideForType(TrackSelectionOverride(group, option.trackIndex))
                }
            }
        }
        player.trackSelectionParameters = builder.build()
    }

    /**
     * 自动选字幕轨：简体中文 > 繁体中文 > English > 其他。
     * 用户在面板里手动选过字幕后，不再自动覆盖。
     */
    private fun autoSelectPreferredTextTrack(tracks: Tracks) {
        if (autoSelectingTextTrack) return
        autoSelectingTextTrack = true
        try {
            var bestGroup: TrackGroup? = null
            var bestIndex = -1
            var bestRank = Int.MAX_VALUE
            tracks.groups.forEach { group ->
                if (group.type != C.TRACK_TYPE_TEXT) return@forEach
                for (i in 0 until group.length) {
                    if (!group.isTrackSupported(i)) continue
                    val rank = textTrackLanguageRank(group.getTrackFormat(i))
                    if (rank < bestRank) {
                        bestRank = rank
                        bestGroup = group.mediaTrackGroup
                        bestIndex = i
                    }
                }
            }
            val group = bestGroup ?: return
            player.trackSelectionParameters =
                player.trackSelectionParameters.buildUpon()
                    .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, false)
                    .setOverrideForType(TrackSelectionOverride(group, bestIndex))
                    .build()
        } finally {
            autoSelectingTextTrack = false
        }
    }

    private fun textTrackLanguageRank(format: Format): Int {
        // 与视频同名的外挂字幕 / 用户手动选的字幕，优先于内嵌字幕
        if (format.label == EXTERNAL_SUBTITLE_LABEL || format.label == MANUAL_SUBTITLE_LABEL) return -1
        val raw =
            listOfNotNull(
                format.language?.takeIf { it.isNotBlank() },
                format.label?.takeIf { it.isNotBlank() },
            ).joinToString(" ") { it.lowercase() }

        return when {
            TRADITIONAL_CHINESE.containsMatchIn(raw) -> 1
            SIMPLIFIED_CHINESE.containsMatchIn(raw) -> 0
            GENERIC_CHINESE.containsMatchIn(raw) -> 0
            ENGLISH.containsMatchIn(raw) -> 2
            else -> 3
        }
    }

    companion object {
        /** 外挂同名字幕的标签：自动选轨时优先选它 */
        const val EXTERNAL_SUBTITLE_LABEL = "同名字幕"

        /** 用户手动选择的外挂字幕标签 */
        const val MANUAL_SUBTITLE_LABEL = "手动字幕"

        /** Android 12 启动画面同款字幕字号比例，再乘以用户设置倍率 */
        private const val SUBTITLE_TEXT_SIZE_FRACTION = 0.0533f

        private val TRADITIONAL_CHINESE =
            Regex(
                "zh[-_]?(hant|tw|hk|mo)|chi[-_]?t|繁體|繁体|繁中|正體|traditional",
            )
        private val SIMPLIFIED_CHINESE =
            Regex(
                "zh[-_]?(hans|cn|sg)|chi[-_]?s|简体|简中|simplified",
            )
        private val GENERIC_CHINESE = Regex("(^|[^a-z])(zh|zho|chi|chinese)([^a-z]|$)")
        private val ENGLISH = Regex("(^|[^a-z])(en|eng|english)([^a-z]|$)")
    }
}
