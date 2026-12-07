package com.byteman.kino.ui

import android.app.Application
import coil.ImageLoader
import coil.ImageLoaderFactory
import okhttp3.OkHttpClient

/**
 * 全局 Coil 配置。
 *
 * 豆瓣图片直链有防盗链，直接请求会返回 418；给它带上豆瓣 Referer 后才能正常显示。
 * TMDb 等其他域名保持默认请求。
 */
class CineWallApplication : Application(), ImageLoaderFactory {
    override fun newImageLoader(): ImageLoader =
        ImageLoader.Builder(this)
            .okHttpClient {
                OkHttpClient.Builder()
                    .addInterceptor { chain ->
                        val request = chain.request()
                        val host = request.url.host
                        if (host.equals("doubanio.com", ignoreCase = true) ||
                            host.endsWith(".doubanio.com", ignoreCase = true)
                        ) {
                            chain.proceed(
                                request.newBuilder()
                                    .header("Referer", "https://www.douban.com/")
                                    .header("User-Agent", "Mozilla/5.0")
                                    .build(),
                            )
                        } else {
                            chain.proceed(request)
                        }
                    }
                    .build()
            }
            .build()
}
