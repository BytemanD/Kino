package com.byteman.kino.echohub.data

import org.json.JSONArray
import org.json.JSONObject

/**
 * 宽松 JSON 读取工具。
 *
 * EchoHub 不同版本、不同源站返回的字段大小写和类型并不完全一致
 * （id 可能是数字也可能是字符串，year 可能是字符串），
 * 这里统一按「大小写不敏感 + 字符串兜底」的方式读取，避免解析层到处写 if。
 */
internal fun JSONObject.valueIgnoreCase(key: String): Any? {
    if (has(key)) return opt(key)
    val names = keys()
    while (names.hasNext()) {
        val name = names.next()
        if (name.equals(key, ignoreCase = true)) return opt(name)
    }
    return null
}

internal fun JSONObject.str(vararg keys: String): String {
    for (key in keys) {
        val value = valueIgnoreCase(key) ?: continue
        if (value == JSONObject.NULL) continue
        val text = value.toString().trim()
        if (text.isNotEmpty()) return text
    }
    return ""
}

internal fun JSONObject.int(vararg keys: String): Int {
    for (key in keys) {
        val value = valueIgnoreCase(key) ?: continue
        if (value == JSONObject.NULL) continue
        value.toString().trim().toDoubleOrNull()?.let { return it.toInt() }
    }
    return 0
}

internal fun JSONObject.double(vararg keys: String): Double {
    for (key in keys) {
        val value = valueIgnoreCase(key) ?: continue
        if (value == JSONObject.NULL) continue
        value.toString().trim().toDoubleOrNull()?.let { return it }
    }
    return 0.0
}

internal fun JSONObject.bool(
    key: String,
    default: Boolean = false,
): Boolean {
    val value = valueIgnoreCase(key) ?: return default
    if (value == JSONObject.NULL) return default
    return when (value) {
        is Boolean -> value
        is Number -> value.toInt() != 0
        else ->
            when (value.toString().trim().lowercase()) {
                "true", "1", "yes" -> true
                "false", "0", "no" -> false
                else -> default
            }
    }
}

internal fun JSONObject.obj(vararg keys: String): JSONObject? {
    for (key in keys) {
        val value = valueIgnoreCase(key) ?: continue
        value.asJsonObject()?.let { return it }
    }
    return null
}

internal fun JSONObject.arr(vararg keys: String): JSONArray? {
    for (key in keys) {
        val value = valueIgnoreCase(key) ?: continue
        value.asJsonArray()?.let { return it }
    }
    return null
}

internal fun Any?.asJsonObject(): JSONObject? =
    when (this) {
        is JSONObject -> this
        is String -> runCatching { JSONObject(this) }.getOrNull()
        else -> null
    }

internal fun Any?.asJsonArray(): JSONArray? =
    when (this) {
        is JSONArray -> this
        is String -> runCatching { JSONArray(this) }.getOrNull()
        else -> null
    }

internal fun JSONArray.objects(): List<JSONObject> = (0 until length()).mapNotNull { optJSONObject(it) }

internal fun JSONArray.strings(): List<String> = (0 until length()).mapNotNull { optString(it) }
