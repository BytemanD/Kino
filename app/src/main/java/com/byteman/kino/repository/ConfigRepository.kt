package com.byteman.kino.repository

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.preferencesDataStore
import com.byteman.kino.config.ConfigLoader
import com.byteman.kino.model.boolPrefsOption
import com.byteman.kino.model.floatPrefsOption
import com.byteman.kino.model.intPrefsOption
import com.byteman.kino.model.stringPrefsOption

val Context.settingsDataStore: DataStore<Preferences> by preferencesDataStore(name = "settings")

class ConfigRepository(context: Context) {
    // 播放配置（Application 生命周期）

    /** 自动加载与视频同名的 .srt/.ass/.vtt 等字幕 */
    val autoSubtitle =
        context.settingsDataStore.boolPrefsOption(
            "autoSubtitle",
            ConfigLoader.CONF.library.autoSubtitle,
        )
    val autoScanAfterStarted =
        context.settingsDataStore.boolPrefsOption(
            "autoScanAfterStarted",
            ConfigLoader.CONF.library.autoScanAfterStarted,
        )
    val autoScrapAfterScan =
        context.settingsDataStore.boolPrefsOption(
            "autoScrapAfterScan",
            ConfigLoader.CONF.library.autoScrapAfterScan,
        )

    // UI配置
    val themeMode = context.settingsDataStore.intPrefsOption("theme_mode", 0)
    val themePalette =
        context.settingsDataStore.stringPrefsOption(
            "theme_palette",
            ConfigLoader.CONF.ui.themePalette,
        )
    val autoScrollDelay =
        context.settingsDataStore.intPrefsOption(
            "autoScrollDelay",
            ConfigLoader.CONF.ui.defaultPosterScrollDelay,
        )
    val textSize =
        context.settingsDataStore.stringPrefsOption(
            "textSize",
            ConfigLoader.CONF.ui.defaultTextSize,
        )

    // 刮削配置
    val tmdbLanguage = context.settingsDataStore.stringPrefsOption("tmdb_language", "zh-CN")

    // 播放器设置
    val playbackAutoNext =
        context.settingsDataStore.boolPrefsOption(
            "playback_autoNext",
            ConfigLoader.CONF.player.playbackAutoNext,
        )
    val playbackRememberSpeed =
        context.settingsDataStore.boolPrefsOption(
            "playback_rememberSpeed",
            ConfigLoader.CONF.player.playbackRememberSpeed,
        )
    val playbackSpeed =
        context.settingsDataStore.floatPrefsOption(
            "playback_speed",
            ConfigLoader.CONF.player.playSpeed,
        )
    val playbackLongPressSpeed = context.settingsDataStore.floatPrefsOption("playback_longPressSpeed", 2.0f)
    val playbackScaleMode = context.settingsDataStore.stringPrefsOption("playback_scaleMode", "FIT")
    val playbackShowCurrentTime =
        context.settingsDataStore.boolPrefsOption(
            "playback_showCurrentTime",
            ConfigLoader.CONF.player.playbackShowCurrentTime,
        )
    val playbackShowProgressInfo =
        context.settingsDataStore.boolPrefsOption(
            "playback_showProgressInfo",
            ConfigLoader.CONF.player.playbackShowProgressInfo,
        )

    /** 底部控制条无操作自动隐藏的秒数（10/15/20）。 */
    val playbackControlHideSeconds = context.settingsDataStore.intPrefsOption("playback_controlHideSeconds", 10)

    // 字幕显示偏好
    val subtitleTextScale = context.settingsDataStore.floatPrefsOption("subtitle_textScale", 1.0f)
    val subtitleBottomFraction = context.settingsDataStore.floatPrefsOption("subtitle_bottomFraction", 0.08f)
    val subtitleBackground = context.settingsDataStore.boolPrefsOption("subtitle_background", false)

    val completeOnboarding =
        context.settingsDataStore.boolPrefsOption(
            "completeOnboarding",
            false,
        )

    // EchoHub 在线源：默认值来自 application.yml，可用 DataStore 覆盖（有值优先）
    val echohubEnabled =
        context.settingsDataStore.boolPrefsOption(
            "echohub_enabled",
            ConfigLoader.CONF.echohub.enabled,
        )
    val echohubOrigin =
        context.settingsDataStore.stringPrefsOption(
            "echohub_origin",
            ConfigLoader.CONF.echohub.origin,
        )
    val echohubProvideKey =
        context.settingsDataStore.stringPrefsOption(
            "echohub_provideKey",
            ConfigLoader.CONF.echohub.provideKey.orEmpty(),
        )

    val seekStep =
        context.settingsDataStore.intPrefsOption(
            "seekStep",
            ConfigLoader.CONF.player.defaultSeekStep,
        )
}
