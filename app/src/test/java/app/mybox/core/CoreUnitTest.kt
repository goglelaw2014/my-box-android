package app.mybox.core

import android.util.Base64
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class CoreUnitTest {

    @Test
    fun parseVlessAndBlankFragment() {
        val link = "vless://11111111-1111-1111-1111-111111111111@1.example.com:443?security=tls&type=ws&path=%2Fws#"
        val parsed = LinkParser.parse(link)
        assertNotNull(parsed)
        assertEquals("1.example.com", parsed!!.name)
        assertEquals("1.example.com", parsed.host)
        assertEquals("vless", parsed.outbound.getString("protocol"))
    }

    @Test
    fun rejectMissingVlessPort() {
        val link = "vless://11111111-1111-1111-1111-111111111111@example.com?security=none"
        assertNull(LinkParser.parse(link))
    }

    @Test
    fun parseVmessCaseInsensitiveAndAllowInsecure() {
        val payload = JSONObject()
            .put("add", "4g.example.org")
            .put("port", 443)
            .put("id", "22222222-2222-2222-2222-222222222222")
            .put("net", "ws")
            .put("tls", "tls")
            .put("allowInsecure", "1")
            .put("ps", "MyVmess")
            .toString()
        val b64 = Base64.encodeToString(payload.toByteArray(), Base64.NO_WRAP)
        val parsed = LinkParser.parse("Vmess://$b64")
        assertNotNull(parsed)
        assertEquals("MyVmess", parsed!!.name)
        assertTrue(parsed.outbound.getJSONObject("streamSettings").getJSONObject("tlsSettings").getBoolean("allowInsecure"))
    }

    @Test
    fun parseTrojanDefaultPortAndShadowsocksIpv6() {
        val trojan = LinkParser.parse("trojan://secret@example.net?sni=example.net#TR")
        assertNotNull(trojan)
        assertEquals(443, trojan!!.outbound.getJSONObject("settings").getJSONArray("servers").getJSONObject(0).getInt("port"))

        val ss = LinkParser.parse("Ss://YWVzLTI1Ni1nY206cGFzcw==@[2001:db8::1]:8388#SS6")
        assertNotNull(ss)
        assertEquals("2001:db8::1", ss!!.host)
        assertEquals("SS6", ss.name)
    }

    @Test
    fun configBuilderDnsFragmentAndRules() {
        val parsed = LinkParser.parse("vless://11111111-1111-1111-1111-111111111111@1.myhost.com:443?security=tls#S1")!!
        val cfg = JSONObject(
            ConfigBuilder.vpnConfig(
                link = parsed,
                socksPort = 10810,
                socksUser = "u",
                socksPass = "p",
                routing = ConfigBuilder.Routing(
                    bypassIran = true,
                    direct = listOf("https://example.com:443/path", "2001:db8::/32"),
                ),
                dns = ConfigBuilder.DnsConfig(useDoh = true, customServer = "https://dns.quad9.net/dns-query"),
                fragment = ConfigBuilder.FragmentConfig(enabled = true, packets = "tlshello", length = "50-100", interval = "5-10"),
            ),
        )

        val dnsArray = cfg.getJSONObject("dns").getJSONArray("servers")
        val dnsItems = (0 until dnsArray.length()).map { dnsArray.get(it).toString() }
        assertTrue(dnsItems.any { it.contains("full:1.myhost.com") })
        assertTrue(dnsItems.contains("https://dns.quad9.net/dns-query"))
        assertTrue(dnsItems.contains("https://1.1.1.1/dns-query"))

        val outbounds = cfg.getJSONArray("outbounds")
        assertEquals("fragment", outbounds.getJSONObject(0).getJSONObject("streamSettings").getJSONObject("sockopt").getString("dialerProxy"))
        assertEquals("fragment", outbounds.getJSONObject(3).getString("tag"))

        val rulesStr = cfg.getJSONObject("routing").getJSONArray("rules").toString()
        assertTrue(rulesStr.contains("domain:example.com"))
        assertFalse(rulesStr.contains("https://"))
    }
}
