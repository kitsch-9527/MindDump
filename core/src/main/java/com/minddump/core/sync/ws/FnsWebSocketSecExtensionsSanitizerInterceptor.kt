package com.minddump.core.sync.ws

import okhttp3.Interceptor
import okhttp3.Response

/**
 * Removes the `Sec-WebSocket-Extensions` header from WebSocket upgrade requests.
 *
 * OkHttp 4.12.0 sends `permessage-deflate` by default, which some reverse proxies /
 * packet inspectors cannot handle, causing handshake failures.
 *
 * This interceptor strips the header so WebSocket connections succeed even behind
 * restrictive proxies. Applied as a network interceptor in [RepositoryModule].
 */
class FnsWebSocketSecExtensionsSanitizerInterceptor : Interceptor {

    override fun intercept(chain: Interceptor.Chain): Response {
        val request = chain.request()
        val connection = request.header("Connection")
        val upgrade = request.header("Upgrade")
        val isWebSocketUpgrade =
            connection != null &&
                connection.equals("Upgrade", ignoreCase = true) &&
                upgrade != null &&
                upgrade.equals("websocket", ignoreCase = true)

        if (isWebSocketUpgrade) {
            val sanitized =
                request.newBuilder()
                    .removeHeader("Sec-WebSocket-Extensions")
                    .build()
            return chain.proceed(sanitized)
        }
        return chain.proceed(request)
    }
}
