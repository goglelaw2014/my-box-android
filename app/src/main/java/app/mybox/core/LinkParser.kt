package app.mybox.core

import android.net.Uri
import android.util.Base64
import org.json.JSONArray
import org.json.JSONObject

/** Result of parsing a share link: a display name and an Xray outbound object tagged "proxy". */
class ParsedLink(val name: String, val outbound: JSONObject, val host: String)

object LinkParser {
    val SCHEMES = listOf("vmess://", "vless://", "trojan://", "ss://")

    fun isSupported(text: String) = SCHEMES.any { text.trim().startsWith(it, ignoreCase = true) }

    fun parse(raw: String): ParsedLink? = runCatching {
        val link = raw.trim()
        when {
            link.startsWith("vmess://", true) -> parseVmess(link)
            link.startsWith("vless://", true) -> parseVless(link)
            link.startsWith("trojan://", true) -> parseTrojan(link)
            link.startsWith("ss://", true) -> parseShadowsocks(link)
            else -> null
        }
    }.getOrNull()

    /** Extracts every supported link from free text (clipboard, subscription body, ...). */
    fun extractLinks(text: String): List<String> {
        val body = decodeSubscription(text)
        return body.lines().map { it.trim() }.filter { isSupported(it) }
    }

    /** Subscriptions are usually base64 of a newline-separated link list; some are plain text. */
    private fun decodeSubscription(text: String): String {
        val t = text.trim()
        if (SCHEMES.any { t.contains(it, ignoreCase = true) }) return t
        return runCatching { String(b64(t)) }.getOrDefault(t)
    }

    // ---- vmess -------------------------------------------------------------------------------

    private fun parseVmess(link: String): ParsedLink {
        val j = JSONObject(String(b64(link.substringAfter("://"))))
        val host = j.getString("add")
        val port = j.get("port").toString().toInt()
        require(port in 1..65535) { "Invalid port" }
        val user = JSONObject()
            .put("id", j.getString("id"))
            .put("alterId", j.optString("aid", "0").toIntOrNull() ?: 0)
            .put("security", j.optString("scy").ifEmpty { "auto" })
        val net = j.optString("net").ifEmpty { "tcp" }
        val tls = j.optString("tls")
        val allowInsecure = j.optBoolean("skip-cert-verify", false) ||
            j.optBoolean("allowInsecure", false) ||
            j.optString("allowInsecure") == "1" ||
            j.optString("insecure") == "1"
        val stream = streamSettings(
            network = net,
            security = if (tls == "tls") "tls" else "none",
            path = j.optString("path"),
            hostHeader = j.optString("host"),
            headerType = j.optString("type"),
            serviceName = j.optString("path"),
            sni = j.optString("sni").ifEmpty { j.optString("host") },
            fingerprint = j.optString("fp"),
            alpn = j.optString("alpn"),
            allowInsecure = allowInsecure,
        )
        val out = outbound("vmess", stream)
            .put("settings", JSONObject().put("vnext", JSONArray().put(
                JSONObject().put("address", host).put("port", port)
                    .put("users", JSONArray().put(user)))))
        return ParsedLink(j.optString("ps").ifEmpty { host }, out, host)
    }

    // ---- vless / trojan ----------------------------------------------------------------------

    private fun parseVless(link: String): ParsedLink {
        val u = Uri.parse(link)
        val host = u.host!!
        val port = u.port
        require(port in 1..65535) { "Invalid port" }
        val q = Query(u)
        val user = JSONObject()
            .put("id", Uri.decode(u.userInfo!!))
            .put("encryption", q["encryption"].ifEmpty { "none" })
        q["flow"].takeIf { it.isNotEmpty() }?.let { user.put("flow", it) }
        val out = outbound("vless", streamFromQuery(q, u))
            .put("settings", JSONObject().put("vnext", JSONArray().put(
                JSONObject().put("address", host).put("port", port)
                    .put("users", JSONArray().put(user)))))
        return ParsedLink(u.fragment?.takeIf { it.isNotBlank() } ?: host, out, host)
    }

    private fun parseTrojan(link: String): ParsedLink {
        val u = Uri.parse(link)
        val host = u.host!!
        val port = if (u.port > 0) u.port else 443
        require(port in 1..65535) { "Invalid port" }
        val q = Query(u)
        // Trojan is TLS by default.
        val out = outbound("trojan", streamFromQuery(q, u, defaultSecurity = "tls"))
            .put("settings", JSONObject().put("servers", JSONArray().put(
                JSONObject().put("address", host).put("port", port)
                    .put("password", Uri.decode(u.userInfo!!)))))
        return ParsedLink(u.fragment?.takeIf { it.isNotBlank() } ?: host, out, host)
    }

    private fun streamFromQuery(q: Query, u: Uri, defaultSecurity: String = "none"): JSONObject =
        streamSettings(
            network = q["type"].ifEmpty { "tcp" },
            security = q["security"].ifEmpty { defaultSecurity },
            path = q["path"],
            hostHeader = q["host"],
            headerType = q["headerType"],
            serviceName = q["serviceName"],
            sni = q["sni"].ifEmpty { q["peer"] },
            fingerprint = q["fp"],
            alpn = q["alpn"],
            allowInsecure = q["allowInsecure"] == "1" || q["insecure"] == "1",
            publicKey = q["pbk"],
            shortId = q["sid"],
            spiderX = q["spx"],
            mode = q["mode"],
            seed = q["seed"],
            serverHost = u.host!!,
        )

    // ---- shadowsocks -------------------------------------------------------------------------

    private fun parseShadowsocks(link: String): ParsedLink {
        var rest = link.substringAfter("://")
        val name = rest.substringAfter('#', "").let { Uri.decode(it) }
        rest = rest.substringBefore('#').substringBefore('?')
        val method: String
        val password: String
        val host: String
        val port: Int
        if ('@' in rest) {
            val userInfo = rest.substringBeforeLast('@')
            val hostPort = rest.substringAfterLast('@')
            val decoded = if (':' in userInfo) Uri.decode(userInfo) else String(b64(userInfo))
            method = decoded.substringBefore(':')
            password = decoded.substringAfter(':')
            host = hostPort.substringBeforeLast(':')
            port = hostPort.substringAfterLast(':').toInt()
        } else {
            val decoded = String(b64(rest))
            val userInfo = decoded.substringBeforeLast('@')
            val hostPort = decoded.substringAfterLast('@')
            method = userInfo.substringBefore(':')
            password = userInfo.substringAfter(':')
            host = hostPort.substringBeforeLast(':')
            port = hostPort.substringAfterLast(':').toInt()
        }
        require(port in 1..65535) { "Invalid port" }
        val cleanHost = host.trim('[', ']')
        val out = JSONObject().put("tag", "proxy").put("protocol", "shadowsocks")
            .put("settings", JSONObject().put("servers", JSONArray().put(
                JSONObject().put("address", cleanHost).put("port", port)
                    .put("method", method).put("password", password))))
        return ParsedLink(name.ifEmpty { cleanHost }, out, cleanHost)
    }

    // ---- shared helpers ----------------------------------------------------------------------

    private fun outbound(protocol: String, stream: JSONObject) =
        JSONObject().put("tag", "proxy").put("protocol", protocol).put("streamSettings", stream)

    private fun streamSettings(
        network: String,
        security: String,
        path: String = "",
        hostHeader: String = "",
        headerType: String = "",
        serviceName: String = "",
        sni: String = "",
        fingerprint: String = "",
        alpn: String = "",
        allowInsecure: Boolean = false,
        publicKey: String = "",
        shortId: String = "",
        spiderX: String = "",
        mode: String = "",
        seed: String = "",
        serverHost: String = "",
    ): JSONObject {
        val s = JSONObject()
        val net = if (network == "h2") "http" else network
        s.put("network", net)
        when (net) {
            "ws" -> s.put("wsSettings", JSONObject()
                .put("path", path.ifEmpty { "/" })
                .apply { if (hostHeader.isNotEmpty()) put("headers", JSONObject().put("Host", hostHeader)) })
            "grpc" -> s.put("grpcSettings", JSONObject()
                .put("serviceName", serviceName)
                .put("multiMode", mode == "multi"))
            "httpupgrade" -> s.put("httpupgradeSettings", JSONObject()
                .put("path", path.ifEmpty { "/" }).put("host", hostHeader))
            "xhttp", "splithttp" -> {
                s.put("network", "xhttp")
                s.put("xhttpSettings", JSONObject()
                    .put("path", path.ifEmpty { "/" }).put("host", hostHeader)
                    .apply { if (mode.isNotEmpty()) put("mode", mode) })
            }
            "http" -> s.put("httpSettings", JSONObject()
                .put("path", path.ifEmpty { "/" })
                .apply { if (hostHeader.isNotEmpty()) put("host", JSONArray(hostHeader.split(','))) })
            "kcp" -> s.put("kcpSettings", JSONObject()
                .put("header", JSONObject().put("type", headerType.ifEmpty { "none" }))
                .apply { if (seed.isNotEmpty()) put("seed", seed) })
            "tcp" -> if (headerType == "http") {
                s.put("tcpSettings", JSONObject().put("header", JSONObject()
                    .put("type", "http")
                    .put("request", JSONObject()
                        .put("path", JSONArray(path.ifEmpty { "/" }.split(',')))
                        .put("headers", JSONObject().put("Host",
                            JSONArray(hostHeader.split(',').filter { it.isNotEmpty() }))))))
            }
        }
        val serverName = sni.ifEmpty { hostHeader.ifEmpty { serverHost } }
        when (security) {
            "tls" -> s.put("security", "tls").put("tlsSettings", JSONObject()
                .put("allowInsecure", allowInsecure)
                .apply {
                    if (serverName.isNotEmpty()) put("serverName", serverName)
                    if (fingerprint.isNotEmpty()) put("fingerprint", fingerprint)
                    if (alpn.isNotEmpty()) put("alpn", JSONArray(alpn.split(',')))
                })
            "reality" -> s.put("security", "reality").put("realitySettings", JSONObject()
                .put("serverName", serverName)
                .put("fingerprint", fingerprint.ifEmpty { "chrome" })
                .put("publicKey", publicKey)
                .put("shortId", shortId)
                .put("spiderX", spiderX))
        }
        return s
    }

    private class Query(private val uri: Uri) {
        operator fun get(key: String): String = uri.getQueryParameter(key).orEmpty()
    }

    private fun b64(s: String): ByteArray =
        Base64.decode(s.trim().replace('-', '+').replace('_', '/'),
            Base64.DEFAULT or Base64.NO_PADDING or Base64.NO_WRAP)
}
