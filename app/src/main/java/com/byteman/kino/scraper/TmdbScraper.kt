package com.byteman.kino.scraper

import android.util.Log
import com.byteman.kino.model.MediaItem
import com.byteman.kino.model.MediaType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.Dns
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.net.InetAddress
import java.util.concurrent.TimeUnit

const val TMDB_IMAGE_BASE = "https://image.tmdb.org/t/p/w500"

/** 把指定域名解析到固定 IP，其余域名仍走系统 DNS。 */
class FixedIpDns(
    private val hostMap: Map<String, List<InetAddress>>,
) : Dns {
    override fun lookup(hostname: String): List<InetAddress> {
        // 命中映射表就直接返回指定 IP
        hostMap[hostname]?.let { return it }
        // 其他域名走系统默认 DNS
        return Dns.SYSTEM.lookup(hostname)
    }
}

/**
 * TMDb 刮削器。
 *
 * 同时支持两种鉴权方式：
 * - 传统 api_key：作为 query 参数发送；
 * - Read Access Token（eyJ 开头的 JWT）：用 Authorization: Bearer 发送。
 *
 * 请求线路见 [hosts]：先走官方域名，失败再换备用线路，并记住上次成功的线路。
 * 批量刮削同一部剧的多集时，实例内的搜索 / 详情 / 季集数缓存可以大幅减少重复请求。
 */
class TmdbScraper(
    private val apiKey: String,
    private val language: String = "zh-CN",
) : MetadataScraper {
    private val bearer = apiKey.startsWith("eyJ")

    /**
     * 可用线路，按优先级排列：
     * 1. api.themoviedb.org（系统 DNS）
     * 2. api.tmdb.org（官方备用域名）
     * 3. api.themoviedb.org 解析到固定 IP：部分网络对该域名的 DNS 解析不通，固定 IP 只作为最后的兜底。
     *    请求地址仍是官方域名，所以 SNI 和证书校验不受影响。
     */
    private val hosts =
        listOf(
            Host("api.themoviedb.org", pinnedIp = null),
            Host("api.tmdb.org", pinnedIp = null),
            Host("api.themoviedb.org", pinnedIp = PINNED_IP),
        )

    /** 上次请求成功的线路下标；成功的线路下次优先，避免每次都先在坏线路上超时。 */
    @Volatile
    private var preferredHost = 0

    override val isAvailable: Boolean = apiKey.isNotBlank()

    /** 搜索结果缓存（批量刮削同一部剧时生效），key = 语言|路径|排序后的参数 */
    private val resultCache = mutableMapOf<String, JSONArray>()

    /** 详情结果（/movie/{id}、/tv/{id}），key = 语言|路径 */
    private val detailCache = mutableMapOf<String, JSONObject>()

    /** 剧集每季集数，key = tvId */
    private val seasonCountsCache = mutableMapOf<Int, Map<Int, Int>>()

    override suspend fun scrape(item: MediaItem): MediaItem =
        withContext(Dispatchers.Default) {
            Log.d(
                "TmdbScraper",
                "=== scrape start: id=${item.id} fileName=${item.fileName} mediaType=${item.mediaType} " +
                    "title=${item.title} season=${item.seasonNumber} episode=${item.episodeNumber}",
            )
            try {
                when (item.mediaType) {
                    MediaType.MOVIE -> scrapeMovie(item)
                    MediaType.TV_SHOW -> scrapeTvShow(item)
                }
            } catch (e: Exception) {
                Log.w("TmdbScraper", "Scrape failed for ${item.fileName}", e)
                item.copy(scraped = false, source = "local")
            }
        }

    private suspend fun scrapeMovie(item: MediaItem): MediaItem {
        val wanted = searchTitle(item)
        Log.d("TmdbScraper", "scrapeMovie: wanted=$wanted year=${item.year}")
        val match =
            searchBest(
                "/search/movie",
                mapOf("query" to wanted, "include_adult" to "false") + yearParam(item.year, "year"),
                wanted,
                item.year,
            ) { it.optString("title") to it.optString("original_title") }
                ?: return notMatched(item)
        Log.d("TmdbScraper", "scrapeMovie: match id=${match.optInt("id")} title=${match.optString("title")}")
        val movieId = match.optInt("id")
        if (movieId <= 0) return notMatched(item)

        val detail = cachedDetail("/movie/$movieId")
        val runtimeMinutes = detail.optInt("runtime", 0)
        Log.d(
            "TmdbScraper",
            "scrapeMovie: detail api returned title=${detail.optString("title")} " +
                "overview=${detail.optString("overview").take(80)} poster=${detail.optString("poster_path")} " +
                "runtime=$runtimeMinutes min",
        )
        return item.copy(
            title = nonEmpty(detail.optString("title")) ?: item.displayTitle,
            overview = detail.optString("overview", ""),
            voteAverage = detail.optDouble("vote_average", 0.0),
            year = parseYear(detail.optString("release_date")),
            posterPath = imageUrl(detail.optString("poster_path")),
            backdropPath = imageUrl(detail.optString("backdrop_path")),
            genres = genres(detail),
            durationMs = runtimeMinutes * 60_000L,
            scraped = true,
            externalId = movieId,
            source = "tmdb",
        )
    }

    private suspend fun scrapeTvShow(item: MediaItem): MediaItem {
        val wanted = searchTitle(item)
        Log.d("TmdbScraper", "scrapeTvShow: wanted=$wanted year=${item.year} season=${item.seasonNumber} episode=${item.episodeNumber}")
        val match =
            searchBest(
                "/search/tv",
                mapOf("query" to wanted, "include_adult" to "false") + yearParam(item.year, "first_air_date_year"),
                wanted,
                item.year,
            ) {
                it.optString("name") to it.optString("original_name")
            } ?: return notMatched(item)
        Log.d("TmdbScraper", "scrapeTvShow: match id=${match.optInt("id")} name=${match.optString("name")}")
        val showId = match.optInt("id")
        if (showId <= 0) return notMatched(item)

        val detail = cachedDetail("/tv/$showId")
        Log.d(
            "TmdbScraper",
            "scrapeTvShow: detail api returned name=${detail.optString("name")} " +
                "overview=${detail.optString("overview").take(80)} poster=${detail.optString("poster_path")}",
        )
        // 顺手缓存每季集数，仓库层 getTmdbSeasonCounts 直接命中缓存，不再重复请求
        seasonCountsCache[showId] = parseSeasonEpisodeCounts(detail)

        var epTitle = item.episodeTitle
        var epOverview = ""
        var epDurationMs = item.durationMs
        if (item.seasonNumber > 0 && item.episodeNumber > 0) {
            try {
                val ep = fetchJson("/tv/$showId/season/${item.seasonNumber}/episode/${item.episodeNumber}")
                Log.d("TmdbScraper", "scrapeTvShow: episode api returned name=${ep.optString("name")}")
                epTitle = nonEmpty(ep.optString("name")) ?: epTitle
                epOverview = ep.optString("overview", "")
                val epRuntime = ep.optInt("runtime", 0)
                if (epRuntime > 0) {
                    epDurationMs = epRuntime * 60_000L
                    Log.d("TmdbScraper", "scrapeTvShow: episode runtime=$epRuntime min")
                }
            } catch (_: Exception) {
                // 单集详情失败不影响整部剧的信息
            }
        }
        return item.copy(
            title = nonEmpty(detail.optString("name")) ?: item.displayTitle,
            overview = if (epOverview.isNotBlank()) epOverview else detail.optString("overview", ""),
            voteAverage = detail.optDouble("vote_average", 0.0),
            year = parseYear(detail.optString("first_air_date")),
            seasonNumber = item.seasonNumber,
            episodeNumber = item.episodeNumber,
            episodeTitle = epTitle,
            posterPath = imageUrl(detail.optString("poster_path")),
            backdropPath = imageUrl(detail.optString("backdrop_path")),
            genres = genres(detail),
            durationMs = epDurationMs,
            scraped = true,
            externalId = showId,
            source = "tmdb",
        )
    }

    private fun searchTitle(item: MediaItem): String =
        TitleMatcher.cleanSearchTitle(item.title.ifBlank { item.fileName }).ifBlank { item.fileName }

    /**
     * 先用配置的语言搜索；匹配不到时再用 en-US 补一次，
     * 避免因为本地化标题不同直接放弃或错误兜底。
     */
    private suspend fun searchBest(
        path: String,
        params: Map<String, String>,
        wanted: String,
        year: Int,
        names: (JSONObject) -> Pair<String, String>,
    ): JSONObject? {
        val primary = bestCandidate(cachedResults(path, params, language), wanted, year, names)
        if (primary != null || language.equals("en-US", ignoreCase = true)) return primary
        return try {
            bestCandidate(cachedResults(path, params, "en-US"), wanted, year, names)
        } catch (e: Exception) {
            Log.d("TmdbScraper", "en-US retry failed for $wanted: ${e.message}")
            null
        }
    }

    private suspend fun cachedResults(
        path: String,
        params: Map<String, String>,
        lang: String,
    ): JSONArray? {
        val key = "$lang|$path|" + params.entries.sortedBy { it.key }.joinToString("&") { "${it.key}=${it.value}" }
        resultCache[key]?.let { return it }
        val array = fetchJson(path, params, lang).optJSONArray("results") ?: return null
        resultCache[key] = array
        return array
    }

    /** 详情接口统一带 append_to_response=external_ids，保证同一部剧的缓存 key 一致 */
    private suspend fun cachedDetail(path: String): JSONObject {
        val key = "$language|$path"
        detailCache[key]?.let { return it }
        val json = fetchJson(path, mapOf("append_to_response" to "external_ids"))
        detailCache[key] = json
        return json
    }

    private fun bestCandidate(
        results: JSONArray?,
        wanted: String,
        year: Int,
        names: (JSONObject) -> Pair<String, String>,
    ): JSONObject? {
        if (results == null || results.length() == 0) return null
        var best: JSONObject? = null
        var bestScore = 0.0
        for (i in 0 until results.length()) {
            val candidate = results.optJSONObject(i) ?: continue
            val (title, original) = names(candidate)
            val candidateYear =
                parseYear(candidate.optString("release_date").ifBlank { candidate.optString("first_air_date") })
                    .takeIf { it > 0 }
            val score =
                TitleMatcher.score(
                    candidateTitles = listOf(title, original),
                    candidateYear = candidateYear,
                    wantedTitle = wanted,
                    wantedYear = year.takeIf { it > 0 },
                    extra = (candidate.optDouble("popularity", 0.0) / 5000.0).coerceIn(0.0, 0.05),
                )
            if (score > bestScore) {
                bestScore = score
                best = candidate
            }
        }
        return best?.takeIf { bestScore >= TitleMatcher.THRESHOLD }
    }

    private suspend fun fetchJson(
        path: String,
        params: Map<String, String> = emptyMap(),
        lang: String = language,
    ): JSONObject =
        withContext(Dispatchers.IO) {
            var lastError: Exception? = null
            // 从上次成功的线路开始依次尝试，全部失败才向上抛出
            val start = preferredHost.coerceIn(0, hosts.lastIndex)
            for (offset in hosts.indices) {
                val index = (start + offset) % hosts.size
                val host = hosts[index]
                val url =
                    "https://${host.name}/3$path".toHttpUrl().newBuilder().apply {
                        addQueryParameter("language", lang)
                        params.forEach { (k, v) -> addQueryParameter(k, v) }
                        if (!bearer) addQueryParameter("api_key", apiKey)
                    }.build()
                val request =
                    Request.Builder().url(url)
                        .header("Accept", "application/json")
                        .apply { if (bearer) header("Authorization", "Bearer $apiKey") }
                        .build()
                try {
                    host.client.newCall(request).execute().use { response ->
                        val body = response.body?.string().orEmpty()
                        Log.d("TmdbScraper", "TMDB API response (${host.name}): code=${response.code} body=${body.take(300)}")
                        if (response.code == 401) throw IOException("TMDB API Key 无效")
                        if (!response.isSuccessful) throw IOException("TMDB HTTP ${response.code}")
                        if (body.isBlank()) throw IOException("TMDB 返回空数据")
                        preferredHost = index
                        return@withContext JSONObject(body)
                    }
                } catch (e: Exception) {
                    lastError = e
                    Log.e("TmdbScraper", "request failed on ${host.name}: ${e.message}")
                    // 401 等鉴权错误与线路无关，换线路也不会成功
                    if (e.message?.contains("API Key 无效") == true) throw e
                }
            }
            throw lastError ?: IOException("TMDB 请求失败")
        }

    private fun parseSeasonEpisodeCounts(detail: JSONObject): Map<Int, Int> {
        val seasons = detail.optJSONArray("seasons") ?: return emptyMap()
        return (0 until seasons.length()).mapNotNull { i ->
            val s = seasons.optJSONObject(i) ?: return@mapNotNull null
            val seasonNum = s.optInt("season_number", 0)
            val epCount = s.optInt("episode_count", 0)
            if (seasonNum > 0) seasonNum to epCount else null
        }.toMap()
    }

    /** 从 TMDb 获取每季总集数：seasonNumber -> episodeCount；失败时返回空表，不影响已刮削的主信息。 */
    suspend fun getSeasonEpisodeCounts(tvId: Int): Map<Int, Int> {
        if (!isAvailable) return emptyMap()
        seasonCountsCache[tvId]?.let { return it }
        return try {
            val counts = parseSeasonEpisodeCounts(cachedDetail("/tv/$tvId"))
            seasonCountsCache[tvId] = counts
            counts
        } catch (e: Exception) {
            Log.w("TmdbScraper", "getSeasonEpisodeCounts($tvId) failed: ${e.message}")
            emptyMap()
        }
    }

    private fun yearParam(
        year: Int,
        key: String,
    ) = if (year > 0) mapOf(key to year.toString()) else emptyMap()

    private fun notMatched(item: MediaItem) = item.copy(scraped = false, source = "tmdb")

    private fun imageUrl(path: String): String =
        path.takeIf { it.isNotBlank() && !it.startsWith("http") }?.let { "$TMDB_IMAGE_BASE$it" } ?: path

    private fun genres(detail: JSONObject): String {
        val arr = detail.optJSONArray("genres") ?: return ""
        return (0 until arr.length()).mapNotNull { arr.optJSONObject(it)?.optString("name") }
            .filter { it.isNotBlank() }
            .joinToString(",")
    }

    private fun nonEmpty(value: String?): String? = value?.trim()?.takeIf { it.isNotEmpty() }

    private fun parseYear(date: String): Int = date.substringBefore('-').toIntOrNull() ?: 0

    /** 一条请求线路：[pinnedIp] 非空时把 [name] 固定解析到该 IP。 */
    private class Host(
        val name: String,
        pinnedIp: String?,
    ) {
        val client =
            OkHttpClient.Builder()
                .connectTimeout(10, TimeUnit.SECONDS)
                .readTimeout(18, TimeUnit.SECONDS)
                .apply {
                    if (pinnedIp != null) {
                        dns(FixedIpDns(mapOf(name to listOf(InetAddress.getByName(pinnedIp)))))
                    }
                }
                .build()
    }

    private companion object {
        /** 2026-12-06 确认仍可用的 api.themoviedb.org 节点；仅在官方域名都不通时使用。 */
        const val PINNED_IP = "18.238.238.127"
    }
}
