package com.byteman.kino.echohub.data

import java.net.URLDecoder

/**
 * EchoHub 站点地址。
 *
 * 只信任配置里的 origin，固定使用 `<origin>/api` 作为接口前缀；
 * 不采信 `/api/provide/app` 返回的 api_base（线上实测可能是 http 地址）。
 */
internal data class EchoHubEndpoint(
    val origin: String,
    val apiBase: String,
    val provideKey: String,
) {
    companion object {
        fun parse(
            rawOrigin: String,
            explicitKey: String,
        ): EchoHubEndpoint? {
            var raw = rawOrigin.trim()
            if (raw.isBlank()) return null
            if (!raw.startsWith("http://", ignoreCase = true) &&
                !raw.startsWith("https://", ignoreCase = true)
            ) {
                raw = "https://$raw"
            }

            var key = explicitKey.trim()
            val queryIndex = raw.indexOf('?')
            if (queryIndex >= 0) {
                val query = raw.substring(queryIndex + 1)
                raw = raw.substring(0, queryIndex)
                if (key.isBlank()) {
                    key =
                        query.split('&')
                            .mapNotNull { part ->
                                val index = part.indexOf('=')
                                if (index <= 0) return@mapNotNull null
                                val name = part.substring(0, index).trim()
                                if (name != "key") return@mapNotNull null
                                runCatching {
                                    URLDecoder.decode(part.substring(index + 1).trim(), "UTF-8")
                                }.getOrDefault(part.substring(index + 1).trim())
                            }.firstOrNull()
                            .orEmpty()
                }
            }

            var origin = raw.substringBefore('#').trimEnd('/')
            val lower = origin.lowercase()
            val suffixes =
                listOf(
                    "/api/provide/app",
                    "/provide/app",
                    "/api/provide/tvbox",
                    "/provide/tvbox",
                    "/api/provide/vod",
                    "/provide/vod",
                )
            suffixes.firstOrNull { lower.endsWith(it) }?.let { suffix ->
                origin = origin.dropLast(suffix.length).trimEnd('/')
            }
            while (origin.lowercase().endsWith("/api")) {
                origin = origin.dropLast(4).trimEnd('/')
            }
            if (origin.isBlank()) return null
            return EchoHubEndpoint(
                origin = origin,
                apiBase = "$origin/api",
                provideKey = key,
            )
        }
    }
}
