package com.byteman.kino.config

/**
 * Kino 配置模型，默认值来自 `app/src/main/resources/application-default.yml`，
 * 可被同目录下的本地 `application.yml`（不提交仓库）覆盖，详见 [ConfigLoader]。
 */
data class KinoConfig(
    val ui: UIConfig = UIConfig(),
    val tmdb: TmdbConfig = TmdbConfig(),
    val library: LibraryConfig = LibraryConfig(),
    val player: PlayerConfig = PlayerConfig(),
    val douban: DoubanConfig = DoubanConfig(),
    val echohub: EchoHubConfig = EchoHubConfig(),
)

/**
 * EchoHub 在线源配置。
 *
 * 地址随 APK 打包，不需要在电视上输入；换源等于重新打包。
 * 如需临时覆盖，可在 DataStore 里写入 `echohub_origin` / `echohub_provideKey`，
 * 有值时优先于本配置。
 */
data class EchoHubConfig(
    val enabled: Boolean = true,
    /** 站点根地址，可带 `?key=xxx`，不要带 /api 后缀 */
    val origin: String = "https://eco.fe-spark.cn",
    /** 私有源密钥；公开源留空。也可以直接写在 origin 的 ?key= 里 */
    val provideKey: String? = null,
)

/** TMDb 刮削源配置 */
data class TmdbConfig(
    val apiKey: String? = null,
)

/** 豆瓣刮削源配置 */
data class DoubanConfig(
    val apiKey: String? = null,
)

data class UIConfig(
    val posterScrollDelay: List<Int> = listOf(5_000, 7_000, 10_000, 15_000),
    val defaultPosterScrollDelay: Int = 5_000,
    val textSizes: Map<String, Float> =
        mapOf(
            "小" to 0.85f,
            "中" to 1.0f,
            "大" to 1.15f,
            "特大" to 1.3f,
        ),
    val defaultTextSize: String = "中",
    val themePalette: String = "classic",
)

data class LibraryConfig(
    /** 自动加载同名字幕的默认值；播放器读取的是 player.autoSubtitle，这里保留以兼容旧配置文件 */
    val autoSubtitle: Boolean = true,
    val autoScanAfterStarted: Boolean = true,
    val autoScrapAfterScan: Boolean = true,
)

data class PlayerConfig(
    //  可选的播放倍数
    val speeds: List<Float> = listOf(0.5f, 0.75f, 1.0f, 1.25f, 1.5f, 2.0f, 3.0f),
    val longPressSpeeds: List<Float> = listOf(1.5f, 2.0f, 3.0f),
    val playSpeed: Float = 1.0f,
    val playbackAutoNext: Boolean = true,
    val playbackRememberSpeed: Boolean = true,
    val playbackShowCurrentTime: Boolean = false,
    val playbackShowProgressInfo: Boolean = false,
    val seekSteps: List<Int> = listOf(5, 10, 15, 30, 60),
    val defaultSeekStep: Int = 10,
    val autoSubtitle: Boolean = true,
)
