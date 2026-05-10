package com.minddump.core.sync.ws

/**
 * Payload for FNS WebSocket `ClientInfo` (see fast-note-sync-service `ws_api.md` §2.2).
 * [clientPluginType] is sent as JSON field `type` (e.g. `obsidianPlugin` for the Obsidian client).
 */
data class FnsWsClientIdentity(
    val displayName: String,
    val appVersion: String,
    val clientPluginType: String = FNS_CLIENT_PLUGIN_TYPE,
) {
    companion object {
        /** Declared client kind for MindDump so the service can distinguish from Obsidian. */
        const val FNS_CLIENT_PLUGIN_TYPE: String = "MindDumpPlugin"
    }
}
