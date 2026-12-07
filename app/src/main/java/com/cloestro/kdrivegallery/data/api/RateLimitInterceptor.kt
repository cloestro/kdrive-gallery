package com.cloestro.kdrivegallery.data.api

import okhttp3.Interceptor
import okhttp3.Response

/**
 * Infomaniak limits API calls to 60 requests/minute. Recursive folder scans can
 * briefly exceed that. Retry a couple of times, honouring `Retry-After`.
 */
class RateLimitInterceptor(private val maxRetries: Int = 2) : Interceptor {
    override fun intercept(chain: Interceptor.Chain): Response {
        var response = chain.proceed(chain.request())
        var attempt = 0
        while (response.code == 429 && attempt < maxRetries) {
            val retryAfterSeconds = response.header("Retry-After")?.toLongOrNull()
            val waitMs = retryAfterSeconds?.coerceIn(1, 30)?.times(1000) ?: (2_000L shl attempt)
            response.close()
            try {
                Thread.sleep(waitMs)
            } catch (interrupted: InterruptedException) {
                Thread.currentThread().interrupt()
                break
            }
            response = chain.proceed(chain.request())
            attempt++
        }
        return response
    }
}
