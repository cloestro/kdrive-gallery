package com.cloestro.kdrivegallery.data.api

import retrofit2.HttpException
import java.io.IOException

/**
 * Turns low-level API failures into short, actionable messages for the UI.
 * Never include the bearer token (it is never part of these messages anyway).
 */
fun Throwable.userMessage(): String = when (this) {
    is HttpException -> when (code()) {
        400, 422 -> "kDrive rejected the request (HTTP ${code()}).${bodySnippet()}"
        401 -> "Invalid or expired token. Create a new token with the \"drive\" scope."
        403 -> "This token is missing the \"drive\" scope, or you do not have access to this drive."
        404 -> "Drive or folder not found. Try rediscovering folders in settings."
        429 -> "Infomaniak rate limit reached. Wait a minute, then refresh."
        else -> "kDrive request failed (HTTP ${code()}).${bodySnippet()}"
    }
    is IOException -> "Network error: ${message ?: "check your connection"}"
    else -> message?.takeIf { it.isNotBlank() } ?: "Unexpected error (${this::class.simpleName})."
}

private fun HttpException.bodySnippet(): String {
    val body = runCatching { response()?.errorBody()?.string() }.getOrNull()
    return body
        ?.replace(Regex("\\s+"), " ")
        ?.take(240)
        ?.takeIf { it.isNotBlank() }
        ?.let { " $it" }
        ?: ""
}
