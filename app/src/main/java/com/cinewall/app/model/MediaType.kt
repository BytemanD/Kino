package com.cinewall.app.model

/** 媒体类型：电影或剧集 */
enum class MediaType {
    MOVIE,
    TV_SHOW,
}

/** 扫描进度：已完成的文件夹数 / 文件夹总数，以及到目前为止发现的视频数 */
data class ScanProgress(
    val foldersDone: Int = 0,
    val foldersTotal: Int = 0,
    val found: Int = 0,
)

/** 扫描结果 */
data class ScanResult(
    /** 本次新入库的条目数 */
    val totalFound: Int = 0,
    /** 上次扫描标记为不可用、本次又出现的条目数（刮削数据已保留） */
    val restoredCount: Int = 0,
    /** 本次扫描后新标记为不可用的条目数 */
    val removedCount: Int = 0,
    val movies: Int = 0,
    val shows: Int = 0,
    val errors: List<String> = emptyList(),
)
