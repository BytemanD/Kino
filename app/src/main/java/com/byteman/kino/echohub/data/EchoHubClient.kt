package com.byteman.kino.echohub.data

import android.content.Context
import com.byteman.kino.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import org.json.JSONObject
import java.io.IOException
import java.net.ConnectException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import java.util.concurrent.TimeUnit
import javax.net.ssl.SSLException
import kotlin.random.Random

/** 面向用户的在线源错误；message 直接可以显示在界面上。 */
internal class EchoHubException(
    val kind: Kind,
    override val message: String,
    cause: Throwable? = null,
) : Exception(message, cause) {
    enum class Kind {
        CONFIG,
        NETWORK,
        HTTP,
        API,
        PARSE,
    }
}

/**
 * EchoHub HTTP 客户端。
 *
 * 只做三件事：拼接 `<origin>/api`、带上设备/密钥头、把 `{code,msg,data}` 拆开。
 * 解析放在 [EchoHubParser]，业务错误由上层决定怎么展示。
 */
internal class EchoHubClient(
    context: Context,
    private val endpointProvider: suspend () -> EchoHubEndpoint?,
) {
    private val appContext = context.applicationContext
    private val client =
        OkHttpClient.Builder()
            .connectTimeout(10, TimeUnit.SECONDS)
            .readTimeout(20, TimeUnit.SECONDS)
            .writeTimeout(20, TimeUnit.SECONDS)
            .retryOnConnectionFailure(true)
            .build()
    private val prefs by lazy {
        appContext.getSharedPreferences("echohub_device", Context.MODE_PRIVATE)
    }

    @Volatile
    private var cachedDeviceId: String? = null

    suspend fun get(
        path: String,
        params: Map<String, String> = emptyMap(),
    ): Any? =
        withContext(Dispatchers.IO) {
            val endpoint =
                endpointProvider()
                    ?: throw EchoHubException(EchoHubException.Kind.CONFIG, "未配置在线源地址")
            val url =
                (endpoint.apiBase.trimEnd('/') + path).toHttpUrlOrNull()
                    ?: throw EchoHubException(EchoHubException.Kind.CONFIG, "在线源地址格式不正确")
            val urlBuilder = url.newBuilder()
            params.forEach { (key, value) ->
                if (value.isNotBlank()) urlBuilder.addQueryParameter(key, value)
            }

            val deviceId = deviceId()
            val requestBuilder =
                Request.Builder()
                    .url(urlBuilder.build())
                    .header("Accept", "application/json")
                    .header("Content-Type", "application/json")
                    .header("User-Agent", "Kino/${BuildConfig.VERSION_NAME}")
            if (deviceId.isNotBlank()) {
                requestBuilder.header("X-Device-Id", deviceId)
                requestBuilder.header("Device-Id", deviceId)
            }
            if (endpoint.provideKey.isNotBlank()) {
                requestBuilder.header("X-Provide-Key", endpoint.provideKey)
            }

            val response =
                try {
                    client.newCall(requestBuilder.build()).execute()
                } catch (e: UnknownHostException) {
                    throw EchoHubException(
                        EchoHubException.Kind.NETWORK,
                        "无法解析在线源地址，请检查网络或配置",
                        e,
                    )
                } catch (e: SocketTimeoutException) {
                    throw EchoHubException(EchoHubException.Kind.NETWORK, "在线源响应超时，请稍后重试", e)
                } catch (e: ConnectException) {
                    throw EchoHubException(EchoHubException.Kind.NETWORK, "无法连接在线源，请检查网络", e)
                } catch (e: SSLException) {
                    throw EchoHubException(EchoHubException.Kind.NETWORK, "在线源 HTTPS 连接失败", e)
                } catch (e: IOException) {
                    throw EchoHubException(EchoHubException.Kind.NETWORK, "网络请求失败，请检查网络", e)
                }

            response.use { res ->
                val bodyText = res.body?.string().orEmpty()
                val body = runCatching { JSONObject(bodyText) }.getOrNull()
                if (!res.isSuccessful) {
                    val serverMessage = body?.str("msg").orEmpty()
                    val message =
                        when {
                            res.code == 401 || res.code == 403 ->
                                serverMessage.ifBlank { "在线源需要有效密钥（HTTP ${res.code}）" }
                            res.code == 404 ->
                                serverMessage.ifBlank { "在线源接口不存在（HTTP 404）" }
                            res.code in 500..599 ->
                                serverMessage.ifBlank { "在线源暂时不可用（HTTP ${res.code}）" }
                            else ->
                                serverMessage.ifBlank { "在线源请求失败（HTTP ${res.code}）" }
                        }
                    throw EchoHubException(EchoHubException.Kind.HTTP, message)
                }
                if (body == null) {
                    // 个别源在维护时会返回 HTML 或空响应，按不可解析处理
                    throw EchoHubException(EchoHubException.Kind.PARSE, "在线源返回了无法解析的数据")
                }
                val codeValue = body.valueIgnoreCase("code")
                if (codeValue != null && codeValue != JSONObject.NULL) {
                    val code = codeValue.toString().toDoubleOrNull()?.toInt() ?: 0
                    if (code != 0) {
                        val message = body.str("msg").ifBlank { "在线源返回错误码 $code" }
                        throw EchoHubException(EchoHubException.Kind.API, message)
                    }
                }
                body.opt("data").takeUnless { it == null || it == JSONObject.NULL }
            }
        }

    private fun deviceId(): String {
        cachedDeviceId?.let { return it }
        val stored = prefs.getString(KEY_DEVICE_ID, "").orEmpty()
        if (stored.isNotBlank()) {
            cachedDeviceId = stored
            return stored
        }
        val generated =
            "and_${System.currentTimeMillis().toString(36)}_" +
                Random.nextInt().toUInt().toString(36)
        prefs.edit().putString(KEY_DEVICE_ID, generated).apply()
        cachedDeviceId = generated
        return generated
    }

    private companion object {
        const val KEY_DEVICE_ID = "device_id"
    }
}
