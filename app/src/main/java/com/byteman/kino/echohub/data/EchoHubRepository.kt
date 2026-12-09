package com.byteman.kino.echohub.data

import android.content.Context
import com.byteman.kino.config.ConfigLoader
import com.byteman.kino.echohub.model.EchoHubCategory
import com.byteman.kino.echohub.model.EchoHubFilterPage
import com.byteman.kino.echohub.model.EchoHubHome
import com.byteman.kino.echohub.model.EchoHubMovie
import com.byteman.kino.echohub.model.EchoHubPlayInfo
import com.byteman.kino.repository.ConfigRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.first

/**
 * EchoHub 数据仓库：负责把配置解析成接口地址，并把 JSON 变成模型。
 *
 * 配置优先级：DataStore 非空值 > application.yml 默认值。
 * 任意一次请求失败都抛出 [EchoHubException]，由 ViewModel 直接展示 message。
 */
class EchoHubRepository(
    context: Context,
    private val configRepository: ConfigRepository,
) {
    private val client = EchoHubClient(context) { endpoint() }

    suspend fun enabled(): Boolean = configRepository.echohubEnabled.get().first()

    suspend fun origin(): String = endpoint()?.origin.orEmpty()

    suspend fun home(): EchoHubHome = EchoHubParser.home(client.get("/home"))

    suspend fun categories(): List<EchoHubCategory> =
        EchoHubParser.categories(client.get("/categories"))

    /** 片库展示用的分类：去掉伦理片 / 预告片 / 其他。 */
    suspend fun libraryCategories(): List<EchoHubCategory> =
        categories().filterNot { it.name.trim() in HIDDEN_CATEGORY_NAMES }

    /**
     * 今日更新：源站没有全局“今日”接口，只能按分类各取一份“最近更新”后轮询合并，
     * 让电影 / 剧集 / 动漫 / 综艺等分类都能出现在同一行里。
     */
    suspend fun latestUpdates(pageSize: Int = LATEST_PAGE_SIZE): List<EchoHubMovie> =
        coroutineScope {
            val deferred =
                libraryCategories().mapNotNull { category ->
                    if (category.id <= 0) return@mapNotNull null
                    async<List<EchoHubMovie>> {
                        try {
                            filter(category.id, 1, pageSize).items
                        } catch (e: CancellationException) {
                            throw e
                        } catch (e: Exception) {
                            // 单个分类失败不影响整行“今日更新”
                            emptyList()
                        }
                    }
                }
            mergeRoundRobin(deferred.awaitAll())
        }

    suspend fun filter(
        pid: Int,
        page: Int,
        pageSize: Int = PAGE_SIZE,
        filters: Map<String, String> = emptyMap(),
    ): EchoHubFilterPage {
        val params =
            linkedMapOf(
                "Pid" to pid.toString(),
                "current" to page.toString(),
                "pageSize" to pageSize.toString(),
            )
        // 服务端筛选参数是小写：plot / area / year / sort...
        filters.forEach { (key, value) ->
            if (value.isNotBlank()) params[key.lowercase()] = value
        }
        if (params.keys.none { it.equals("sort", ignoreCase = true) }) {
            params["sort"] = "update_stamp"
        }
        return EchoHubParser.filter(client.get("/films/filter", params))
    }

    suspend fun playInfo(
        id: String,
        playFrom: String = "",
        episode: Int = 0,
    ): EchoHubPlayInfo {
        val params =
            linkedMapOf(
                "id" to id,
                "episode" to episode.toString(),
            )
        if (playFrom.isNotBlank()) params["playFrom"] = playFrom
        return EchoHubParser.playInfo(client.get("/films/play-info", params))
    }

    private fun mergeRoundRobin(lists: List<List<EchoHubMovie>>): List<EchoHubMovie> {
        val seen = HashSet<String>()
        val result = mutableListOf<EchoHubMovie>()
        val maxSize = lists.maxOfOrNull { it.size } ?: 0
        for (index in 0 until maxSize) {
            for (list in lists) {
                val movie = list.getOrNull(index) ?: continue
                if (movie.id.isBlank() || !seen.add(movie.id)) continue
                result += movie
            }
        }
        return result
    }

    private suspend fun endpoint(): EchoHubEndpoint? {
        val conf = ConfigLoader.CONF.echohub
        val origin =
            configRepository.echohubOrigin.get().first()
                .ifBlank { conf.origin }
        val key =
            configRepository.echohubProvideKey.get().first()
                .ifBlank { conf.provideKey.orEmpty() }
        return EchoHubEndpoint.parse(origin, key)
    }

    companion object {
        const val PAGE_SIZE = 24

        /** 今日更新每个分类取的数量 */
        private const val LATEST_PAGE_SIZE = 8

        /** 片库 / 今日更新排除的分类名 */
        private val HIDDEN_CATEGORY_NAMES = setOf("伦理片", "预告片", "其他")
    }
}
