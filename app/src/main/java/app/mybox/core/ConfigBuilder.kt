package app.mybox.core

import org.json.JSONArray
import org.json.JSONObject

object ConfigBuilder {
    private val PRIVATE_CIDRS = listOf(
        "10.0.0.0/8", "172.16.0.0/12", "192.168.0.0/16", "169.254.0.0/16",
        "127.0.0.0/8", "224.0.0.0/4", "fc00::/7", "fe80::/10",
    )

    /** Routing choices made by the user. Manual rules always win over the smart (geo) rules. */
    class Routing(
        val bypassIran: Boolean = false,
        val direct: List<String> = emptyList(),
        val proxy: List<String> = emptyList(),
    )

    /** Hotspot sharing options. [user] and [pass] are null when no login is required. */
    class Lan(val user: String?, val pass: String?)

    /** DNS options: optional DNS-over-HTTPS and custom DNS server. */
    class DnsConfig(val useDoh: Boolean = false, val customServer: String = "")

    /** TLS Fragment options for bypassing DPI. */
    class FragmentConfig(
        val enabled: Boolean = false,
        val packets: String = "tlshello",
        val length: String = "100-200",
        val interval: String = "10-20",
    )

    const val LAN_HTTP_PORT = 10809
    const val LAN_SOCKS_PORT = 10808

    private val IPV4 = Regex("""^\d{1,3}(\.\d{1,3}){3}(/\d{1,2})?$""")
    private val IPV6 = Regex("""^[0-9a-fA-F:]+(/\d{1,3})?$""")
    private val DOMAIN_PREFIXES = listOf("geosite:", "regexp:", "full:", "domain:", "keyword:", "ext:")

    private fun isIpRule(s: String) =
        s.startsWith("geoip:") || IPV4.matches(s) || (':' in s && IPV6.matches(s))

    /** One rule per line; blank lines and lines starting with # are ignored. */
    fun parseRules(text: String): List<String> =
        text.lines().map { it.trim() }.filter { it.isNotEmpty() && !it.startsWith("#") }

    private fun addRules(rules: JSONArray, entries: List<String>, tag: String) {
        val ips = entries.filter { isIpRule(it) }
        val domains = entries.filterNot { isIpRule(it) }
            .mapNotNull { e ->
                if (DOMAIN_PREFIXES.any { e.startsWith(it) }) e
                else {
                    val clean = e.substringAfter("://").substringBefore('/').substringBefore(':').trim()
                    if (clean.isEmpty()) null else "domain:$clean"
                }
            }
        if (domains.isNotEmpty()) {
            rules.put(JSONObject().put("type", "field").put("domain", JSONArray(domains)).put("outboundTag", tag))
        }
        if (ips.isNotEmpty()) {
            rules.put(JSONObject().put("type", "field").put("ip", JSONArray(ips)).put("outboundTag", tag))
        }
    }

    /**
     * Full config used while the VPN is up. Packets arrive through Xray's own `tun` inbound.
     * A loopback-only SOCKS inbound on [socksPort] lets the app look up its exit IP through the
     * proxy (the app itself is excluded from the tunnel).
     */
    fun vpnConfig(
        link: ParsedLink,
        socksPort: Int,
        socksUser: String,
        socksPass: String,
        routing: Routing = Routing(),
        lan: Lan? = null,
        dns: DnsConfig = DnsConfig(),
        fragment: FragmentConfig = FragmentConfig(),
    ): String {
        val dnsServers = JSONArray()
        // Iranian names are resolved by the local resolver so they get local (nearby) answers.
        if (routing.bypassIran) {
            dnsServers.put(JSONObject().put("address", "localhost")
                .put("domains", JSONArray().put("geosite:category-ir").put("regexp:\\.ir$")))
        }
        // The proxy server's own hostname must be resolved outside the tunnel (this app is
        // excluded from the VPN, so the system resolver goes out directly).
        val cleanHost = link.host.trim('[', ']')
        if (cleanHost.isNotEmpty() && !IPV4.matches(cleanHost) && ':' !in cleanHost) {
            dnsServers.put(JSONObject().put("address", "localhost")
                .put("domains", JSONArray().put("full:$cleanHost")))
        }
        val customDns = dns.customServer.trim()
        if (customDns.isNotEmpty()) {
            dnsServers.put(customDns)
        }
        if (dns.useDoh) {
            dnsServers.put("https://1.1.1.1/dns-query").put("https://8.8.8.8/dns-query")
        } else {
            dnsServers.put("1.1.1.1").put("8.8.8.8")
        }

        val sniffing = JSONObject()
            .put("enabled", true)
            .put("destOverride", JSONArray().put("http").put("tls").put("quic"))

        // Rule order = priority: LAN, then the user's manual rules, then the smart geo rules.
        val rules = JSONArray()
        rules.put(JSONObject().put("type", "field").put("ip", JSONArray(PRIVATE_CIDRS)).put("outboundTag", "direct"))
        addRules(rules, routing.proxy, "proxy")
        addRules(rules, routing.direct, "direct")
        if (routing.bypassIran) {
            addRules(rules, listOf("geosite:category-ir", "regexp:\\.ir$"), "direct")
            addRules(rules, listOf("geoip:ir"), "direct")
        }

        val inbounds = JSONArray()
            .put(JSONObject()
                .put("tag", "tun")
                .put("protocol", "tun")
                .put("settings", JSONObject()
                    .put("name", "xray0")
                    .put("MTU", 1500)
                    .put("userLevel", 8))
                .put("sniffing", sniffing))
            .put(JSONObject()
                .put("tag", "socks-local")
                .put("listen", "127.0.0.1")
                .put("port", socksPort)
                .put("protocol", "socks")
                .put("settings", JSONObject()
                    .put("auth", "password")
                    .put("accounts", JSONArray().put(JSONObject().put("user", socksUser).put("pass", socksPass)))
                    .put("udp", false)))
        // Hotspot sharing: phones tethered to this phone do not go through the VPN tunnel by
        // themselves, so they are offered an HTTP and a SOCKS5 proxy on the hotspot network.
        if (lan != null) {
            val accounts = JSONArray()
            if (lan.user != null && lan.pass != null) {
                accounts.put(JSONObject().put("user", lan.user).put("pass", lan.pass))
            }
            val http = JSONObject().put("allowTransparent", false)
            if (accounts.length() > 0) http.put("accounts", accounts)
            inbounds.put(JSONObject()
                .put("tag", "http-lan").put("listen", "0.0.0.0").put("port", LAN_HTTP_PORT)
                .put("protocol", "http").put("settings", http).put("sniffing", sniffing))
            val socks = JSONObject().put("udp", false)
            if (accounts.length() > 0) socks.put("auth", "password").put("accounts", accounts)
            else socks.put("auth", "noauth")
            inbounds.put(JSONObject()
                .put("tag", "socks-lan").put("listen", "0.0.0.0").put("port", LAN_SOCKS_PORT)
                .put("protocol", "socks").put("settings", socks).put("sniffing", sniffing))
        }

        val proxyOutbound = JSONObject(link.outbound.toString())
        val outbounds = JSONArray()
        if (fragment.enabled) {
            val stream = proxyOutbound.optJSONObject("streamSettings")
                ?: JSONObject().also { proxyOutbound.put("streamSettings", it) }
            val sockopt = stream.optJSONObject("sockopt")
                ?: JSONObject().also { stream.put("sockopt", it) }
            sockopt.put("dialerProxy", "fragment")
        }
        outbounds.put(proxyOutbound)
            .put(JSONObject().put("tag", "direct").put("protocol", "freedom"))
            .put(JSONObject().put("tag", "block").put("protocol", "blackhole"))
        if (fragment.enabled) {
            outbounds.put(
                JSONObject()
                    .put("tag", "fragment")
                    .put("protocol", "freedom")
                    .put(
                        "settings",
                        JSONObject().put(
                            "fragment",
                            JSONObject()
                                .put("packets", fragment.packets.ifBlank { "tlshello" })
                                .put("length", fragment.length.ifBlank { "100-200" })
                                .put("interval", fragment.interval.ifBlank { "10-20" }),
                        ),
                    ),
            )
        }

        val config = JSONObject()
            .put("log", JSONObject().put("loglevel", "warning"))
            .put("stats", JSONObject())
            .put("policy", JSONObject().put("system", JSONObject()
                .put("statsOutboundUplink", true)
                .put("statsOutboundDownlink", true)))
            .put("dns", JSONObject().put("servers", dnsServers))
            .put("inbounds", inbounds)
            .put("outbounds", outbounds)
            .put("routing", JSONObject()
                // With IPIfNonMatch a domain that matches no domain rule is resolved and checked
                // against the IP rules too (this is what lets geoip:ir catch Iranian IPs).
                .put("domainStrategy", if (routing.bypassIran) "IPIfNonMatch" else "AsIs")
                .put("rules", rules))
        return config.toString()
    }

    /** Minimal config used only to measure latency of a single outbound. */
    fun testConfig(link: ParsedLink): String = JSONObject()
        .put("log", JSONObject().put("loglevel", "none"))
        .put("outbounds", JSONArray().put(link.outbound))
        .toString()
}
