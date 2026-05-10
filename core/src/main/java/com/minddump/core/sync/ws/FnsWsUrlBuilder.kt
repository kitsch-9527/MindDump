package com.minddump.core.sync.ws

import okhttp3.HttpUrl.Companion.toHttpUrlOrNull

/**
 * Builds the FNS WebSocket sync endpoint from an HTTP(S) service base URL.
 *
 * Rules: `http` → `ws`, `https` → `wss`; preserves existing path prefix (e.g. `/fns`);
 * appends `/api/user/sync` and query `vault`.
 *
 * Implementation note: OkHttp [HttpUrl.Builder] only allows `http`/`https`, so the built URL uses
 * HTTP(S) internally and the scheme is replaced in the final string (`ws` / `wss`).
 */
object FnsWsUrlBuilder {
    fun buildSyncWebSocketUrl(httpBaseUrl: String, vault: String): String {
        val trimmed = httpBaseUrl.trim()
        val http = trimmed.toHttpUrlOrNull() ?: throw IllegalArgumentException("invalid_fns_server_url")
        val wsScheme =
            when (http.scheme) {
                "https" -> "wss"
                "http" -> "ws"
                else -> throw IllegalArgumentException("unsupported_scheme:${http.scheme}")
            }
        val basePath = http.encodedPath.trimEnd('/').trimStart('/')
        val syncSegment = "api/user/sync"
        val newPath =
            if (basePath.isEmpty()) {
                "/$syncSegment"
            } else {
                "/$basePath/$syncSegment"
            }
        val httpUrl =
            http
                .newBuilder()
                .encodedPath(newPath)
                .query(null)
                .fragment(null)
                .addQueryParameter("vault", vault)
                .build()
        val asString = httpUrl.toString()
        val sep = asString.indexOf("://")
        require(sep >= 0) { "invalid_url_build" }
        return wsScheme + asString.substring(sep)
    }
}
