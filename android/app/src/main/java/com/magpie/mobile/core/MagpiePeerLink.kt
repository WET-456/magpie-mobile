package com.magpie.mobile.core

import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import java.net.URI
import java.net.URLDecoder
import java.net.URLEncoder
import java.nio.charset.StandardCharsets

/**
 * Pure helper for Magpie-to-Magpie peer interconnection (Phone ↔ PC and Phone ↔ Phone).
 *
 * Uses upstream Go core's first-class `remote-magpie` provider preset
 * (`internal/provider/remote_magpie.go`):
 * - Syncs models, routing groups, reasoning levels, prices (`X-Magpie-Prices`),
 *   and peer account quota cards automatically.
 * - Prevents bidirectional routing loops via `X-Magpie-Selves`.
 */
data class ParsedPeerLink(
    val gatewayRoot: String,
    val apiKey: String = "",
    val name: String = "",
)

object MagpiePeerLink {
    const val REMOTE_MAGPIE_PRESET = "remote-magpie"
    private const val SCHEME = "magpie-peer"

    /**
     * Normalizes any typed or shared Magpie gateway address to its bare root URL
     * (`http://192.168.1.20:3425`), matching Go's `magpieRoot`.
     */
    fun normalizeGatewayRoot(raw: String): String {
        val trimmed = raw.trim().trimEnd('/')
        if (trimmed.isEmpty()) return ""
        val withScheme = if (trimmed.startsWith("http://", ignoreCase = true) ||
            trimmed.startsWith("https://", ignoreCase = true)
        ) {
            trimmed
        } else {
            "http://$trimmed"
        }
        val cutSuffixes = listOf(
            "/v1/chat/completions",
            "/v1/responses",
            "/v1/messages",
            "/v1/models",
            "/v1beta",
            "/v1",
        )
        var out = withScheme
        for (suf in cutSuffixes) {
            if (out.endsWith(suf, ignoreCase = true)) {
                out = out.dropLast(suf.length)
                break
            }
        }
        return out.trimEnd('/')
    }

    /** Builds a 1-line shareable pairing string for Phone ↔ Phone / Phone ↔ PC connection. */
    fun buildPeerLink(gatewayUrl: String, apiKey: String, name: String = ""): String {
        val root = normalizeGatewayRoot(gatewayUrl)
        if (root.isEmpty()) return ""
        val sb = StringBuilder("$SCHEME://connect?url=").append(enc(root))
        val cleanKey = apiKey.trim()
        if (cleanKey.isNotEmpty()) sb.append("&key=").append(enc(cleanKey))
        val cleanName = name.trim()
        if (cleanName.isNotEmpty()) sb.append("&name=").append(enc(cleanName))
        return sb.toString()
    }

    /**
     * Parses any of:
     * 1. `magpie-peer://connect?url=...&key=...&name=...`
     * 2. Multi-line text containing a URL line (`http(s)://...`) and a `sk-magpie-...` key line
     * 3. Plain `http://192.168.1.20:3425` or `192.168.1.20:3425/v1`
     */
    fun parsePeerInput(raw: String): ParsedPeerLink? {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return null

        // 1. Explicit magpie-peer:// URI (even if embedded inside copied multi-line text)
        val peerUriMatch = Regex("""magpie-peer://\S+""", RegexOption.IGNORE_CASE).find(trimmed)
        if (peerUriMatch != null) {
            val uri = runCatching { URI(peerUriMatch.value) }.getOrNull() ?: return null
            val params = parseQuery(uri.rawQuery.orEmpty())
            val root = normalizeGatewayRoot(params["url"].orEmpty())
            if (root.isEmpty()) return null
            return ParsedPeerLink(
                gatewayRoot = root,
                apiKey = params["key"].orEmpty().trim(),
                name = params["name"].orEmpty().trim(),
            )
        }

        // 2. Plain URL + optional key in multi-line / space-separated paste
        val urlMatch = Regex("""https?://[^\s,;"']+""", RegexOption.IGNORE_CASE).find(trimmed)
        val keyMatch = Regex("""sk-magpie-[A-Za-z0-9._-]+""").find(trimmed)
        if (urlMatch != null) {
            val root = normalizeGatewayRoot(urlMatch.value)
            if (root.isEmpty()) return null
            return ParsedPeerLink(
                gatewayRoot = root,
                apiKey = keyMatch?.value.orEmpty(),
            )
        }

        // 3. Bare host:port (e.g. "192.168.1.20:3425" or "100.64.0.5:3425/v1")
        val bareHost = Regex("""^[A-Za-z0-9.-]+:\d{2,5}(?:/\S*)?$""").find(trimmed)
        if (bareHost != null) {
            val root = normalizeGatewayRoot(bareHost.value)
            if (root.isNotEmpty()) return ParsedPeerLink(gatewayRoot = root)
        }

        return null
    }

    /** Generates a clean provider ID slug for a remote Magpie peer. */
    fun deriveProviderId(name: String, gatewayRoot: String): String {
        val raw = name.trim().ifBlank {
            runCatching { URI(gatewayRoot).host.orEmpty() }.getOrDefault("")
        }
        val slug = raw.lowercase()
            .replace(Regex("[^a-z0-9]+"), "-")
            .trim('-')
            .take(28)
        return when {
            slug.isBlank() -> "peer-magpie"
            slug == REMOTE_MAGPIE_PRESET -> "peer-magpie"
            else -> "peer-$slug"
        }
    }

    /** Builds the exact `POST /api/providers/save` JSON payload for Go's `RemoteMagpiePreset`. */
    fun buildRemoteMagpiePayload(
        name: String,
        gatewayUrl: String,
        apiKey: String,
        customId: String = "",
    ): JsonObject {
        val root = normalizeGatewayRoot(gatewayUrl)
        val displayName = name.trim().ifBlank {
            runCatching { URI(root).host }.getOrNull()?.takeIf { it.isNotBlank() }?.let { "Magpie ($it)" }
                ?: "Remote Magpie"
        }
        val id = customId.trim().ifBlank { deriveProviderId(displayName, root) }
        return buildJsonObject {
            put("new", true)
            put("id", id)
            put("name", displayName)
            put("preset", REMOTE_MAGPIE_PRESET)
            put("chat", "$root/v1")
            if (apiKey.isNotBlank()) put("key", apiKey.trim())
        }
    }

    /**
     * Converts Go's LAN gateway URLs (`http://192.168.1.20:3425`) into copyable
     * remote Web Control Panel links (`http://192.168.1.20:3430/?k=<webKey>`)
     * for PC or another Phone's `RunMode.REMOTE`.
     */
    fun peerWebControlUrls(lanGatewayUrls: List<String>, webPort: Int, webKey: String): List<String> {
        if (lanGatewayUrls.isEmpty() || webPort !in 1..65535) return emptyList()
        return lanGatewayUrls.mapNotNull { raw ->
            runCatching {
                val u = URI(raw.trim())
                val host = u.host?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
                val scheme = u.scheme?.takeIf { it == "http" || it == "https" } ?: "http"
                val hostPart = if (host.contains(':') && !host.startsWith("[")) "[$host]" else host
                val keyPart = if (webKey.isNotBlank()) "/?k=${enc(webKey)}" else ""
                "$scheme://$hostPart:$webPort$keyPart"
            }.getOrNull()
        }.distinct()
    }

    private fun enc(s: String): String = URLEncoder.encode(s, StandardCharsets.UTF_8.name())

    private fun parseQuery(rawQuery: String): Map<String, String> {
        if (rawQuery.isBlank()) return emptyMap()
        val out = LinkedHashMap<String, String>()
        rawQuery.split('&').forEach { pair ->
            val idx = pair.indexOf('=')
            if (idx > 0) {
                val k = URLDecoder.decode(pair.substring(0, idx), StandardCharsets.UTF_8.name())
                val v = URLDecoder.decode(pair.substring(idx + 1), StandardCharsets.UTF_8.name())
                out[k] = v
            }
        }
        return out
    }
}
