package com.byteman.kino.utils

import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import androidx.documentfile.provider.DocumentFile
import java.io.File

/**
 * 查找与视频匹配的外挂字幕（不区分扩展名/大小写）。
 * 同时支持普通文件路径和 SAF 授权树里的 content Uri。
 *
 * 匹配规则：
 * 1. 与视频完全同名：`Movie.mkv` → `Movie.srt`；
 * 2. 同名 + 常见语言/标记后缀：`Movie.zh.srt` / `Movie.简体.srt` / `Movie.default.forced.srt`；
 * 3. 视频旁的字幕子目录（Subs/、Subtitles/、字幕/）里按同样规则匹配。
 * 多个候选时按优先级选：同名 > 简体中文 > 繁体中文 > 英文 > 其它标记（强制 / 听障等）。
 */
object SubtitleFinder {
    data class Found(val uri: Uri, val mimeType: String)

    private val EXTENSIONS = setOf("srt", "ass", "ssa", "vtt", "sub")

    /** 视频同目录下存放字幕的常见子目录名 */
    private val SUBTITLE_DIRS = setOf("subs", "sub", "subtitles", "字幕")

    /** 语言 / 标记类 ASCII 后缀（必须带分隔符，避免把不同片名误判成同一部片） */
    private const val LANGUAGE_TOKEN =
        "chs|cht|sc|tc|zh|zho|chi|hans|hant|zhs|zht|cn|tw|hk|mo|en|eng|jp|jpn|ja|ko|kor|" +
            "default|forced|sdh|cc"

    /** 中文后缀标记（是否带分隔符都接受） */
    private const val CJK_SUFFIX_TOKEN = "简体|简中|简英|繁体|繁中|中文|中英|中字|国语|粤语|双语"

    /**
     * 同片名的后缀部分：一个或多个标记，例如 `.zh` / `.zh-CN` / `.chs&eng` / `.default.forced` / `简体`。
     * 每个标记后面可以再带 `-xx` 地区/文字子标记，或 `&eng` 这类双语组合。
     * 不接受纯数字后缀：`Movie 2.srt` 属于另一部片，不是 `Movie.mkv` 的字幕。
     */
    private val NAME_SUFFIX =
        Regex(
            "(?:(?:[.\\-_ ](?:$LANGUAGE_TOKEN)(?:-[a-z0-9]{2,8})?(?:&(?:$LANGUAGE_TOKEN))*)|" +
                "(?:[.\\-_ ]?(?:$CJK_SUFFIX_TOKEN)))+",
            RegexOption.IGNORE_CASE,
        )

    private val TRADITIONAL_CHINESE = Regex("hant|繁|粵|粤语|cht|(^|[^a-z])(tw|hk|mo|tc)([^a-z]|$)")
    private val SIMPLIFIED_CHINESE = Regex("hans|简|中|国语|chs|(^|[^a-z])(cn|sc|sg)([^a-z]|$)")
    private val GENERIC_CHINESE = Regex("(^|[^a-z])(zh|zho|chi)([^a-z]|$)")
    private val ENGLISH = Regex("(^|[^a-z])(en|eng)([^a-z]|$)")

    fun find(
        context: Context,
        videoPath: String,
        videoBaseName: String,
    ): Found? {
        val base = videoBaseName.substringBeforeLast('.')
        val name = if (base.isNotBlank()) base else File(videoPath).nameWithoutExtension

        val found =
            if (videoPath.startsWith("content://")) {
                findInDocumentTree(context, Uri.parse(videoPath), name)
            } else {
                findInDirectory(File(videoPath).parentFile, name)
            }
        return found
    }

    private fun findInDirectory(
        dir: File?,
        base: String,
    ): Found? {
        if (dir == null) return null
        val children = dir.listFiles() ?: return null
        pickBest(children.filter { it.isFile }.map { it.name }, base)?.let { name ->
            return Found(Uri.fromFile(File(dir, name)), mimeType(name))
        }
        // 直接匹配不到时，再找视频旁的字幕子目录
        val subDir =
            children.firstOrNull { it.isDirectory && it.name.lowercase() in SUBTITLE_DIRS }
                ?: return null
        val subFiles = subDir.listFiles()?.filter { it.isFile } ?: return null
        val name = pickBest(subFiles.map { it.name }, base) ?: return null
        return Found(Uri.fromFile(File(subDir, name)), mimeType(name))
    }

    private fun findInDocumentTree(
        context: Context,
        videoUri: Uri,
        base: String,
    ): Found? {
        val docId = runCatching { DocumentsContract.getDocumentId(videoUri) }.getOrNull() ?: return null
        val separator = docId.indexOf(':')
        val volume = if (separator > 0) docId.substring(0, separator) else "primary"
        val path = if (separator > 0) docId.substring(separator + 1) else docId
        val parent = path.substringBeforeLast('/', "")
        val treeUri =
            DocumentsContract.buildTreeDocumentUri(
                videoUri.authority ?: return null,
                if (parent.isBlank()) "$volume:" else "$volume:$parent",
            )
        val dir = DocumentFile.fromTreeUri(context, treeUri) ?: return null
        val entries = dir.listFiles()
        pickBest(entries.filter { it.isFile }.mapNotNull { it.name }, base)?.let { name ->
            val file = entries.firstOrNull { it.isFile && it.name == name } ?: return null
            return Found(file.uri, mimeType(name))
        }
        val subDir =
            entries.firstOrNull { it.isDirectory && it.name?.lowercase() in SUBTITLE_DIRS }
                ?: return null
        val subFiles = subDir.listFiles()
        val name = pickBest(subFiles.mapNotNull { it.name }, base) ?: return null
        val file = subFiles.firstOrNull { it.name == name } ?: return null
        return Found(file.uri, mimeType(name))
    }

    /** 文件名是否是 [base] 视频的字幕：同名，或同名 + 常见语言/标记后缀。 */
    internal fun matches(
        fileName: String,
        base: String,
    ): Boolean {
        val dot = fileName.lastIndexOf('.')
        if (dot <= 0) return false
        if (fileName.substring(dot + 1).lowercase() !in EXTENSIONS) return false
        val stem = fileName.substring(0, dot)
        if (stem.equals(base, ignoreCase = true)) return true
        if (!stem.startsWith(base, ignoreCase = true)) return false
        return NAME_SUFFIX.matches(stem.substring(base.length))
    }

    /** 在候选文件名里挑最匹配的字幕：同名优先，其次中文字幕、英文字幕、其它标记。 */
    internal fun pickBest(
        fileNames: List<String>,
        base: String,
    ): String? =
        fileNames
            .filter { matches(it, base) }
            .minByOrNull { fileName -> suffixRank(fileName.substringBeforeLast('.').substring(base.length)) }

    /**
     * 后缀部分的优先级：同名 0 < 简体中文 1 < 繁体中文 2 < 英文 3 < 其它标记 4。
     * 先判繁体：`zh-Hant`、`zh-TW` 里也带着 `zh`。
     */
    internal fun suffixRank(rest: String): Int {
        if (rest.isBlank()) return 0
        val lower = rest.lowercase()
        return when {
            TRADITIONAL_CHINESE.containsMatchIn(lower) -> 2
            SIMPLIFIED_CHINESE.containsMatchIn(lower) || GENERIC_CHINESE.containsMatchIn(lower) -> 1
            ENGLISH.containsMatchIn(lower) -> 3
            else -> 4
        }
    }

    /** 供手动选择字幕时使用：优先按扩展名判断 MIME，其次使用系统返回的类型。 */
    fun mimeTypeForUri(
        context: Context,
        uri: Uri,
    ): String {
        val name = displayName(context, uri)
        val extension = name.substringAfterLast('.', "").lowercase()
        if (extension in EXTENSIONS) return mimeType(name)
        val type = runCatching { context.contentResolver.getType(uri) }.getOrNull()
        return when {
            type == null || type == "application/octet-stream" -> "application/x-subrip"
            type.startsWith("text/") -> type
            type.contains("subrip") -> "application/x-subrip"
            type.contains("vtt") -> "text/vtt"
            type.contains("ass") || type.contains("ssa") -> "application/x-ass"
            else -> "application/x-subrip"
        }
    }

    /** 读取 content:// / file:// 字幕的显示名，取不到时回退到 URI 最后一段。 */
    fun displayName(
        context: Context,
        uri: Uri,
    ): String {
        if (uri.scheme == "file") return uri.lastPathSegment.orEmpty()
        val projection = arrayOf(android.provider.OpenableColumns.DISPLAY_NAME)
        val name =
            runCatching {
                context.contentResolver.query(uri, projection, null, null, null)?.use { cursor ->
                    if (!cursor.moveToFirst()) {
                        null
                    } else {
                        val index = cursor.getColumnIndex(android.provider.OpenableColumns.DISPLAY_NAME)
                        if (index >= 0) cursor.getString(index) else null
                    }
                }
            }.getOrNull()
        return name?.takeIf { it.isNotBlank() } ?: uri.lastPathSegment.orEmpty()
    }

    fun mimeType(fileName: String): String =
        when (fileName.substringAfterLast('.').lowercase()) {
            "vtt" -> "text/vtt"
            "ass", "ssa" -> "application/x-ass"
            "sub" -> "text/x-subrip"
            else -> "application/x-subrip"
        }
}
