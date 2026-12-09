package com.byteman.kino.echohub.model

import com.byteman.kino.model.MediaItem
import com.byteman.kino.model.MediaType

/** EchoHub 影片卡片。字段命名尽量贴近服务端，缺字段时保持空值，由解析层做兜底。 */
data class EchoHubMovie(
    val id: String = "",
    val name: String = "",
    val subTitle: String = "",
    val cName: String = "",
    val picture: String = "",
    val pictureSlide: String = "",
    val poster: String = "",
    val remarks: String = "",
    val year: Int = 0,
    val area: String = "",
    val score: Double = 0.0,
    val classTag: String = "",
    val actor: String = "",
    val director: String = "",
    val blurb: String = "",
    val sourceId: String = "",
) {
    val image: String get() = picture.ifBlank { poster }.ifBlank { pictureSlide }

    val backdrop: String get() = pictureSlide.ifBlank { image }

    /** 只用于界面展示，不写入 Room。 */
    fun toMediaItem(origin: String): MediaItem =
        MediaItem(
            id = id,
            fileName = name,
            mediaType = MediaType.MOVIE,
            title = name,
            subtitle = year.takeIf { it > 0 }?.toString().orEmpty(),
            overview = blurb.ifBlank { remarks },
            voteAverage = score,
            year = year,
            posterPath = EchoHubUrl.resolve(origin, image),
            backdropPath = EchoHubUrl.resolve(origin, backdrop),
            director = director,
            cast = actor,
            genres = classTag,
            source = SOURCE,
        )

    companion object {
        const val SOURCE = "echohub"
    }
}

/** 首页楼层：推荐接口用 recommends，旧接口用 content。 */
data class EchoHubSection(
    val title: String,
    val kind: String = "",
    val navId: Int = 0,
    val movies: List<EchoHubMovie> = emptyList(),
)

data class EchoHubHome(
    val siteName: String = "",
    val banners: List<EchoHubMovie> = emptyList(),
    val sections: List<EchoHubSection> = emptyList(),
)

data class EchoHubCategory(
    val id: Int = 0,
    val pid: Int = 0,
    val name: String = "",
    val show: Boolean = true,
)

data class EchoHubSiteInfo(
    val siteName: String = "",
    val state: Boolean = true,
    val hint: String = "",
    val privateAccess: Boolean = false,
)

data class EchoHubFilterTag(
    val name: String = "",
    val value: String = "",
)

/** 片库筛选分组：年份 / 地区 / 类型 / 排序；选项与当前值均由服务端返回。 */
data class EchoHubFilterGroup(
    val key: String = "",
    val title: String = "",
    val options: List<EchoHubFilterTag> = emptyList(),
    val selectedValue: String = "",
)

/** 片库筛选页：列表、分页与筛选条件。 */
data class EchoHubFilterPage(
    val title: String = "",
    val items: List<EchoHubMovie> = emptyList(),
    val page: Int = 1,
    val pageCount: Int = 1,
    val total: Int = 0,
    val filters: List<EchoHubFilterGroup> = emptyList(),
)

data class EchoHubEpisode(
    val index: Int,
    val label: String,
    val link: String,
)

data class EchoHubSource(
    val id: String = "",
    val sourceId: String = "",
    val name: String = "",
    val episodes: List<EchoHubEpisode> = emptyList(),
)

data class EchoHubDetail(
    val id: String = "",
    val name: String = "",
    val subTitle: String = "",
    val picture: String = "",
    val pictureSlide: String = "",
    val overview: String = "",
    val remarks: String = "",
    val year: Int = 0,
    val area: String = "",
    val score: Double = 0.0,
    val classTag: String = "",
    val actor: String = "",
    val director: String = "",
)

fun EchoHubDetail.toMediaItem(origin: String = ""): MediaItem =
    MediaItem(
        id = id,
        fileName = name,
        mediaType = MediaType.MOVIE,
        title = name,
        subtitle = subTitle.ifBlank { year.takeIf { it > 0 }?.toString().orEmpty() },
        overview = overview.ifBlank { remarks },
        voteAverage = score,
        year = year,
        posterPath = EchoHubUrl.resolve(origin, picture),
        backdropPath = EchoHubUrl.resolve(origin, pictureSlide.ifBlank { picture }),
        director = director,
        cast = actor,
        genres = classTag,
        source = EchoHubMovie.SOURCE,
    )

data class EchoHubPlayInfo(
    val detail: EchoHubDetail = EchoHubDetail(),
    val sources: List<EchoHubSource> = emptyList(),
    val currentPlayFrom: String = "",
    val currentEpisode: Int = 0,
    val currentLink: String = "",
)

/** 观看历史：一部影片只保留一条，记录最近一次播放的源与集。 */
data class EchoHubHistoryEntry(
    val movieId: String = "",
    val name: String = "",
    val picture: String = "",
    val year: Int = 0,
    val score: Double = 0.0,
    val remarks: String = "",
    val overview: String = "",
    val sourceIndex: Int = 0,
    val sourceName: String = "",
    val episodeIndex: Int = 0,
    val episodeLabel: String = "",
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val updatedAt: Long = 0L,
) {
    val fraction: Float
        get() =
            when {
                durationMs <= 0L -> 0f
                else -> (positionMs.toFloat() / durationMs).coerceIn(0f, 1f)
            }

    fun toMediaItem(): MediaItem =
        MediaItem(
            id = "echohub-history-$movieId",
            fileName = name,
            mediaType = MediaType.MOVIE,
            title = name,
            subtitle = episodeLabel.ifBlank { remarks },
            overview = overview,
            voteAverage = score,
            year = year,
            posterPath = picture,
            backdropPath = picture,
            source = EchoHubMovie.SOURCE,
        )
}

/** 把相对图片 / 播放地址补成绝对地址。 */
object EchoHubUrl {
    fun resolve(origin: String, raw: String): String {
        val value = raw.trim()
        if (value.isBlank()) return ""
        if (value.startsWith("http://") || value.startsWith("https://")) return value
        if (value.startsWith("//")) return "https:$value"
        return origin.trimEnd('/') + "/" + value.trimStart('/')
    }
}
