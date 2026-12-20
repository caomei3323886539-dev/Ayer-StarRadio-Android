package com.ayer.starradio.data

import coil.intercept.Interceptor
import coil.request.ImageResult

/**
 * 把任意镜像封面 URL 归一到稳定的 Coil 缓存键。
 *
 * 升级前封面按 `https://caomei3323886539-dev.github.io/Ayer-StarRadio/covers/...`
 * 写入磁盘缓存；继续使用该官方 URL 作为 memory/disk key，设置页迷你播放条、
 * 资料库列表和播放页都能直接命中旧缓存，未命中时再走多 CDN 故障转移。
 */
class StarRadioCoverCacheInterceptor : Interceptor {
    override suspend fun intercept(chain: Interceptor.Chain): ImageResult {
        val request = chain.request
        val url = request.data?.toString().orEmpty()
        if (url.isBlank() || !StarRadioMirrorRouter.isMirrorUrl(url)) {
            return chain.proceed(request)
        }
        val cacheKey = StarRadioMirrorRouter.coilCacheKey(url)
        val keyed = request.newBuilder()
            .memoryCacheKey(cacheKey)
            .diskCacheKey(cacheKey)
            .build()
        return chain.proceed(keyed)
    }
}
