package com.cinewall.app.config

import com.sksamuel.hoplite.ConfigLoaderBuilder
import com.sksamuel.hoplite.addResourceSource

/**
 * 从 classpath 读取 Kino 配置。
 *
 * - `app/src/main/resources/application-default.yml`：随仓库提交的默认值。
 * - `app/src/main/resources/application.yml`：本地私有文件（已被 .gitignore 忽略），
 *   放 TMDb / 豆瓣 API Key，优先级高于默认值。
 *
 * Hoplite 按 .yml 扩展名自动选择 YAML 解析器；两个文件都是 resources 里的 classpath 资源，
 * 不需要额外的 Gradle 复制任务。缺少 application.yml 时应用仍可浏览和播放，只是刮削不可用。
 */
object ConfigLoader {
    val CONF: CineWallConfig by lazy {
        ConfigLoaderBuilder.default()
            .addResourceSource("/application.yml", optional = true)
            .addResourceSource("/application-default.yml")
            .build()
            .loadConfigOrThrow<CineWallConfig>()
    }
}
