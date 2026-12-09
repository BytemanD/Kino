package com.byteman.kino.model

import androidx.room.Entity
import androidx.room.PrimaryKey
import androidx.room.TypeConverters
import com.byteman.kino.db.DateConverter
import com.byteman.kino.db.MediaTypeConverter
import java.util.Date
import java.util.UUID

/** 媒体项：直接作为 Room 实体 */
@Entity(tableName = "media_items")
@TypeConverters(DateConverter::class, MediaTypeConverter::class)
data class MediaItem(
    /** 原始文件绝对路径 */
    val filePath: String = "",
    /**
     * 主键：由文件路径派生的稳定 UUID。
     * 随机 UUID 会让「清空媒体后重扫」生成全新 id，SharedPreferences 里的播放进度全部失联；
     * 路径不变则 id 不变，重扫 / 清空重扫 / 换设备恢复后进度仍然有效。
     */
    @PrimaryKey
    val id: String = UUID.nameUUIDFromBytes(filePath.toByteArray()).toString(),
    /** 文件名（不带扩展名） */
    val fileName: String = "",
    /** 识别出的类型：电影 / 剧集 */
    val mediaType: MediaType = MediaType.MOVIE,
    /** 刮削后的标题（优先使用刮削结果，否则回退到文件名） */
    val title: String = "",
    /** 副标题 / 年份 */
    val subtitle: String = "",
    /** 概述 */
    val overview: String = "",
    /** 评分 */
    val voteAverage: Double = 0.0,
    /** 上映/首播年份 */
    val year: Int = 0,
    /** 剧集季号（仅 TV_SHOW） */
    val seasonNumber: Int = 0,
    /** 剧集集号（仅 TV_SHOW） */
    val episodeNumber: Int = 0,
    /** 剧集名（仅 TV_SHOW） */
    val episodeTitle: String = "",
    /** 海报路径（TMDb 路径或本地文件路径） */
    val posterPath: String = "",
    /** 背景图/扇区图路径 */
    val backdropPath: String = "",
    /** 导演 */
    val director: String = "",
    /** 演员 */
    val cast: String = "",
    /** 类型 */
    val genres: String = "",
    /** 时长（毫秒）；扫描阶段多数文件拿不到，播放后由刮削结果或进度记录补充 */
    val durationMs: Long = 0,
    /** 文件大小（字节） */
    val fileSize: Long = 0,
    /** 最后扫描时间 */
    val scannedAt: Date = Date(),
    /** 是否已刮削元数据 */
    val scraped: Boolean = false,
    /** 外部 ID（如 TMDb ID） */
    val externalId: Int = 0,
    /** 外部数据源（tmdb / local / none） */
    val source: String = "local",
    /** 文件是否仍存在（扫描时未命中则标记为 false，页面不显示；下次扫描命中则恢复） */
    val isAvailable: Boolean = true,
    /** 用户收藏标记；剧集以整部剧为单位，所有集共享同一状态 */
    val favorite: Boolean = false,
) {
    companion object {
        val VIDEO_EXTENSIONS =
            setOf(
                "mp4", "mkv", "avi", "mov", "wmv", "flv", "ts", "m2ts", "mpg", "mpeg",
                "m4v", "3gp", "webm", "vob", "rmvb", "ogv",
            )
    }

    /** 便捷显示名称 */
    val displayTitle: String
        get() = if (title.isNotBlank()) title else fileName

    /** 便捷副标题 */
    val displaySubtitle: String
        get() =
            buildString {
                if (year > 0) append(year.toString())
                if (mediaType == MediaType.TV_SHOW && seasonNumber > 0) {
                    if (isNotEmpty()) append(" · ")
                    append("S${String.format("%02d", seasonNumber)}")
                }
                if (mediaType == MediaType.TV_SHOW && episodeNumber > 0) {
                    if (isNotEmpty()) append(" · ")
                    append("E${String.format("%02d", episodeNumber)}")
                }
                if (isEmpty() && subtitle.isNotBlank()) append(subtitle)
            }

    fun sourceName(): String {
        return when (source) {
            "douban" -> "豆瓣"
            "tmdb" -> "TMDB"
            else -> source
        }
    }
}
