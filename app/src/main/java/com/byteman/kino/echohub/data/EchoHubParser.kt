package com.byteman.kino.echohub.data

import com.byteman.kino.echohub.model.EchoHubCategory
import com.byteman.kino.echohub.model.EchoHubDetail
import com.byteman.kino.echohub.model.EchoHubEpisode
import com.byteman.kino.echohub.model.EchoHubFilterGroup
import com.byteman.kino.echohub.model.EchoHubFilterPage
import com.byteman.kino.echohub.model.EchoHubFilterTag
import com.byteman.kino.echohub.model.EchoHubHome
import com.byteman.kino.echohub.model.EchoHubMovie
import com.byteman.kino.echohub.model.EchoHubPlayInfo
import com.byteman.kino.echohub.model.EchoHubSection
import com.byteman.kino.echohub.model.EchoHubSource
import org.json.JSONArray
import org.json.JSONObject

/** 把 EchoHub 接口返回的 data 节点转换为 Kino 的轻量模型。 */
internal object EchoHubParser {
    fun home(data: Any?): EchoHubHome {
        val root = data.asJsonObject() ?: return EchoHubHome()
        // 轮播来自 banners（TMDB 刮削条目），它们的 id 是 hash，真正可播放的影片 id 在 mid
        val banners = movies(root.arr("banners"), preferMid = true)
        val content = root.arr("content")?.objects().orEmpty()
        val contentByNav = content.associateBy { it.obj("nav")?.int("id") ?: 0 }
        val recommends = root.arr("recommends")?.objects().orEmpty()

        val hasCategory = recommends.any { isCategorySection(it) }
        val sections = mutableListOf<EchoHubSection>()
        recommends.mapNotNullTo(sections) { section ->
            val nav = section.obj("nav")
            val navId = nav?.int("id") ?: 0
            var items = movies(section.arr("items"))
            if (items.isEmpty()) items = movies(section.arr("movies"))
            if (items.isEmpty()) items = movies(section.arr("hot"))
            if (items.isEmpty() && navId > 0) {
                val fallback = contentByNav[navId]
                if (fallback != null) {
                    items = movies(fallback.arr("movies"))
                    if (items.isEmpty()) items = movies(fallback.arr("hot"))
                }
            }
            val title = section.str("title").ifBlank { nav?.str("name").orEmpty() }
            if (title.isBlank() && items.isEmpty()) return@mapNotNullTo null
            EchoHubSection(
                title = title.ifBlank { "推荐" },
                kind = section.str("kind").ifBlank { if (navId > 0) "category" else "recommend" },
                navId = navId,
                movies = items,
            )
        }

        // 旧版服务端只返回 content；新版 recommends 可能只包含非分类楼层。
        if (!hasCategory || sections.isEmpty()) {
            content.forEach { section ->
                val nav = section.obj("nav")
                val navId = nav?.int("id") ?: 0
                if (sections.any { it.navId == navId && navId > 0 }) return@forEach
                var items = movies(section.arr("movies"))
                if (items.isEmpty()) items = movies(section.arr("hot"))
                if (items.isEmpty()) return@forEach
                sections +=
                    EchoHubSection(
                        title = nav?.str("name").orEmpty().ifBlank { "分类" },
                        kind = "category",
                        navId = navId,
                        movies = items,
                    )
            }
        }

        return EchoHubHome(
            siteName = root.str("siteName", "site_name", "name"),
            banners = banners,
            // 推荐页不展示伦理片 / 预告片 / 其他楼层（片库侧同样已过滤）
            sections = sections.filterNot { it.title.trim() in HIDDEN_SECTION_TITLES },
        )
    }

    /** 推荐页需要隐藏的楼层标题（片库侧同样已过滤） */
    private val HIDDEN_SECTION_TITLES = setOf("伦理片", "预告片", "其他")

    private fun isCategorySection(section: JSONObject): Boolean {
        val kind = section.str("kind")
        if (kind.equals("category", ignoreCase = true)) return true
        if (kind.isNotBlank()) return false
        return (section.obj("nav")?.int("id") ?: 0) > 0
    }

    fun categories(data: Any?): List<EchoHubCategory> {
        val array = data.asJsonArray() ?: return emptyList()
        return array.objects().mapNotNull { raw ->
            val id = raw.int("id")
            val name = raw.str("name")
            if (id <= 0 && name.isBlank()) return@mapNotNull null
            EchoHubCategory(
                id = id,
                pid = raw.int("pid"),
                name = name,
                show = raw.bool("show", true),
            )
        }
    }

    fun filter(data: Any?): EchoHubFilterPage {
        val root = data.asJsonObject() ?: return EchoHubFilterPage()
        val page = root.obj("page")
        val search = root.obj("search")
        val tags = search?.obj("tags")
        val titles = search?.obj("titles")
        val params = root.obj("params")
        // sortList 决定筛选组的顺序，tags 里是每组的选项
        val order = search?.arr("sortList")?.strings().orEmpty()
        val filters =
            order.mapNotNull { key ->
                val rawTags = tags?.arr(key) ?: return@mapNotNull null
                val options =
                    rawTags.objects().mapNotNull { raw ->
                        val value = raw.str("Value")
                        val name = raw.str("Name")
                        if (value.isBlank() && name.isBlank()) return@mapNotNull null
                        EchoHubFilterTag(
                            name = name.ifBlank { value },
                            value = value,
                        )
                    }
                if (options.isEmpty()) return@mapNotNull null
                val selected =
                    params?.str(key).orEmpty().ifBlank {
                        // 排序没有「全部」选项，默认取第一项（最近更新）
                        if (key.equals("Sort", ignoreCase = true)) options.first().value else ""
                    }
                EchoHubFilterGroup(
                    key = key,
                    title = titles?.str(key).orEmpty().ifBlank { key },
                    options = options,
                    selectedValue = selected,
                )
            }
        return EchoHubFilterPage(
            title = root.obj("title")?.str("name").orEmpty(),
            items = movies(root.arr("list")),
            page = page?.int("current")?.takeIf { it > 0 } ?: 1,
            pageCount = page?.int("pageCount")?.takeIf { it > 0 } ?: 1,
            total = page?.int("total") ?: 0,
            filters = filters,
        )
    }

    fun playInfo(data: Any?): EchoHubPlayInfo {
        val root = data.asJsonObject() ?: return EchoHubPlayInfo()
        val detailRaw = root.obj("detail") ?: JSONObject()
        val descriptor = detailRaw.obj("descriptor")
        val sourceArray = detailRaw.arr("list") ?: detailRaw.arr("playList")

        val sources =
            sourceArray?.objects()?.map { raw ->
                val linkArray = raw.arr("linkList") ?: raw.arr("link_list")
                EchoHubSource(
                    id = raw.str("id"),
                    sourceId = raw.str("sourceId", "source_id"),
                    name = raw.str("name").ifBlank { "默认源" },
                    episodes = parseEpisodes(linkArray),
                )
            }.orEmpty()

        fun field(vararg keys: String): String {
            for (key in keys) {
                descriptor?.str(key).orEmpty().takeIf { it.isNotBlank() }?.let { return it }
                detailRaw.str(key).takeIf { it.isNotBlank() }?.let { return it }
            }
            return ""
        }

        fun number(vararg keys: String): Double {
            descriptor?.double(*keys)?.takeIf { it > 0.0 }?.let { return it }
            return detailRaw.double(*keys)
        }

        val blurb = field("blurb")
        val content = field("content")
        val detail =
            EchoHubDetail(
                id = detailRaw.str("id"),
                name = detailRaw.str("name"),
                subTitle = field("subTitle"),
                picture = detailRaw.str("picture"),
                pictureSlide = detailRaw.str("pictureSlide"),
                overview = blurb.ifBlank { stripHtml(content) },
                remarks = field("remarks", "remark"),
                year = field("year").toIntOrNull() ?: 0,
                area = field("area"),
                score = number("dbScore", "score", "doubanScore"),
                classTag = field("classTag", "cName"),
                actor = field("actor"),
                director = field("director"),
            )

        val current = root.obj("current")
        return EchoHubPlayInfo(
            detail = detail,
            sources = sources,
            currentPlayFrom = root.str("currentPlayFrom"),
            currentEpisode = root.int("currentEpisode"),
            currentLink = current?.str("link").orEmpty(),
        )
    }

    private fun parseEpisodes(array: JSONArray?): List<EchoHubEpisode> {
        if (array == null) return emptyList()
        val result = mutableListOf<EchoHubEpisode>()
        for (index in 0 until array.length()) {
            val raw = array.optJSONObject(index) ?: continue
            val link = raw.str("link", "url")
            if (link.isBlank()) continue
            result +=
                EchoHubEpisode(
                    index = result.size,
                    label = raw.str("episode", "name").ifBlank { "第 ${result.size + 1} 集" },
                    link = link,
                )
        }
        return result
    }

    private fun movies(
        array: JSONArray?,
        preferMid: Boolean = false,
    ): List<EchoHubMovie> {
        if (array == null) return emptyList()
        return array.objects().mapNotNull { raw ->
            val rawId = raw.str("id")
            val mid = raw.int("mid")
            val id = if (preferMid && mid > 0) mid.toString() else rawId
            val name = raw.str("name")
            if (id.isBlank() && name.isBlank()) return@mapNotNull null
            EchoHubMovie(
                id = id,
                name = name,
                subTitle = raw.str("subTitle"),
                cName = raw.str("cName"),
                picture = raw.str("picture"),
                pictureSlide = raw.str("pictureSlide"),
                poster = raw.str("poster"),
                remarks = raw.str("remarks", "remark"),
                year = raw.str("year").toIntOrNull() ?: raw.int("year"),
                area = raw.str("area"),
                score = raw.double("score", "doubanScore", "dbScore"),
                classTag = raw.str("classTag"),
                actor = raw.str("actor"),
                director = raw.str("director"),
                blurb = raw.str("blurb"),
                sourceId = raw.str("sourceId"),
            )
        }
    }

    private val htmlTag = Regex("<[^>]+>")
    private val whitespace = Regex("\\s+")

    private fun stripHtml(raw: String): String =
        raw.replace(htmlTag, " ")
            .replace("&nbsp;", " ")
            .replace("&amp;", "&")
            .replace("&lt;", "<")
            .replace("&gt;", ">")
            .replace("&quot;", "\"")
            .replace(whitespace, " ")
            .trim()
}
