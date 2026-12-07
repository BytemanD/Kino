package com.byteman.kino.utils

import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import androidx.documentfile.provider.DocumentFile
import java.io.File

/**
 * 查找与视频同名字幕（不区分扩展名大小写）。
 * 同时支持普通文件路径和 SAF 授权树里的 content Uri。
 */
object SubtitleFinder {
    data class Found(val uri: Uri, val mimeType: String)

    private val EXTENSIONS = setOf("srt", "ass", "ssa", "vtt", "sub")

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
        val file =
            dir?.listFiles { candidate ->
                candidate.isFile && matches(candidate.name, base)
            }?.firstOrNull() ?: return null
        return Found(Uri.fromFile(file), mimeType(file.name))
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
        val subtitle =
            dir.listFiles().firstOrNull { file ->
                file.isFile && file.name?.let { matches(it, base) } == true
            } ?: return null
        return Found(subtitle.uri, mimeType(subtitle.name.orEmpty()))
    }

    private fun matches(
        fileName: String,
        base: String,
    ): Boolean {
        val dot = fileName.lastIndexOf('.')
        if (dot <= 0) return false
        val extension = fileName.substring(dot + 1).lowercase()
        return extension in EXTENSIONS && fileName.substring(0, dot).equals(base, ignoreCase = true)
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
