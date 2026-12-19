package app.mybox.data

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

data class Profile(
    val id: String = UUID.randomUUID().toString(),
    val name: String,
    val link: String,
    val subscriptionId: String? = null,
)

/**
 * [usedBytes], [totalBytes] and [expireAt] come from the provider's `subscription-userinfo`
 * header. -1 = the provider did not say; total 0 = unlimited; expireAt 0 = never expires
 * (otherwise unix seconds).
 */
data class Subscription(
    val id: String = UUID.randomUUID().toString(),
    val name: String,
    val url: String,
    val usedBytes: Long = -1,
    val totalBytes: Long = -1,
    val expireAt: Long = -1,
)

/** How the per-app VPN filter behaves. */
enum class SplitMode {
    /** Every app goes through the VPN. */
    ALL,

    /** Only the selected apps go through the VPN. */
    ONLY_SELECTED,

    /** Every app goes through the VPN except the selected ones. */
    EXCEPT_SELECTED,
}

enum class NativeVpnType(val label: String) {
    IKEV2("IKEv2"),
    IPSEC("IPsec"),
    L2TP("L2TP/IPsec"),
}

data class NativeVpnProfile(
    val id: String = UUID.randomUUID().toString(),
    val name: String,
    val type: NativeVpnType,
    val server: String,
    val identity: String = "",
    val username: String = "",
    val password: String = "",
    val presharedKey: String = "",
    val l2tpSecret: String = "",
    val mtu: Int = 1360,
)

/** Simple SharedPreferences-backed persistence. */
class Store(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences("mybox", Context.MODE_PRIVATE)

    var profiles: List<Profile>
        get() = readArray("profiles").map {
            Profile(
                id = it.getString("id"),
                name = it.getString("name"),
                link = it.getString("link"),
                subscriptionId = it.optString("sub").ifEmpty { null },
            )
        }
        set(value) = writeArray("profiles", value.map {
            JSONObject().put("id", it.id).put("name", it.name).put("link", it.link)
                .put("sub", it.subscriptionId ?: "")
        })

    var subscriptions: List<Subscription>
        get() = readArray("subs").map {
            Subscription(
                it.getString("id"), it.getString("name"), it.getString("url"),
                usedBytes = it.optLong("used", -1),
                totalBytes = it.optLong("total", -1),
                expireAt = it.optLong("expire", -1),
            )
        }
        set(value) = writeArray("subs", value.map {
            JSONObject().put("id", it.id).put("name", it.name).put("url", it.url)
                .put("used", it.usedBytes).put("total", it.totalBytes).put("expire", it.expireAt)
        })

    var selectedId: String?
        get() = prefs.getString("selected", null)
        set(value) = prefs.edit().putString("selected", value).apply()

    var splitMode: SplitMode
        get() = runCatching { SplitMode.valueOf(prefs.getString("split_mode", null)!!) }
            .getOrDefault(SplitMode.ALL)
        set(value) = prefs.edit().putString("split_mode", value.name).apply()

    /** Name of the selected home-screen design (see app.mybox.ui.Design). */
    var design: String
        get() = prefs.getString("design", null) ?: "V2BOX"
        set(value) = prefs.edit().putString("design", value).apply()

    /** Share the VPN with devices connected to this phone's hotspot (through a proxy). */
    var hotspotSharing: Boolean
        get() = prefs.getBoolean("hotspot", false)
        set(value) = prefs.edit().putBoolean("hotspot", value).apply()

    /** Require a username and password on the hotspot proxy. */
    var hotspotAuth: Boolean
        get() = prefs.getBoolean("hotspot_auth", false)
        set(value) = prefs.edit().putBoolean("hotspot_auth", value).apply()

    var hotspotUser: String
        get() = prefs.getString("hotspot_user", "") ?: ""
        set(value) = prefs.edit().putString("hotspot_user", value).apply()

    var hotspotPass: String
        get() = prefs.getString("hotspot_pass", "") ?: ""
        set(value) = prefs.edit().putString("hotspot_pass", value).apply()

    /** Kill switch: if the proxy core dies, keep the tunnel up so traffic is blocked, not leaked. */
    var killSwitch: Boolean
        get() = prefs.getBoolean("kill_switch", false)
        set(value) = prefs.edit().putBoolean("kill_switch", value).apply()

    /** True from the moment the user connects until they disconnect (survives the service being killed). */
    var wantConnected: Boolean
        get() = prefs.getBoolean("want_connected", false)
        set(value) = prefs.edit().putBoolean("want_connected", value).apply()

    /** Most recently selected servers, newest first (used by the V2Box home screen). */
    var recentIds: List<String>
        get() = (prefs.getString("recent", "") ?: "").split(',').filter { it.isNotEmpty() }
        set(value) = prefs.edit().putString("recent", value.joinToString(",")).apply()

    /** Smart routing: send Iranian sites and IPs directly instead of through the proxy. */
    var bypassIran: Boolean
        get() = prefs.getBoolean("bypass_iran", false)
        set(value) = prefs.edit().putBoolean("bypass_iran", value).apply()

    /** One rule per line: domains/IPs that must always connect directly (manual override). */
    var directRules: String
        get() = prefs.getString("rules_direct", "") ?: ""
        set(value) = prefs.edit().putString("rules_direct", value).apply()

    /** One rule per line: domains/IPs that must always go through the VPN (manual override). */
    var proxyRules: String
        get() = prefs.getString("rules_proxy", "") ?: ""
        set(value) = prefs.edit().putString("rules_proxy", value).apply()

    /** Release tag of the geo files currently in use. */
    var geoTag: String
        get() = prefs.getString("geo_tag", null) ?: app.mybox.core.GeoFiles.BUNDLED_TAG
        set(value) = prefs.edit().putString("geo_tag", value).apply()

    /** User colour overrides: role name -> ARGB int. */
    var colorOverrides: Map<String, Int>
        get() {
            val o = runCatching { JSONObject(prefs.getString("colors", "{}")!!) }.getOrDefault(JSONObject())
            return o.keys().asSequence().associateWith { o.getInt(it) }
        }
        set(value) {
            val o = JSONObject()
            value.forEach { (k, v) -> o.put(k, v) }
            prefs.edit().putString("colors", o.toString()).apply()
        }

    var splitPackages: Set<String>
        get() = prefs.getStringSet("split_pkgs", emptySet()) ?: emptySet()
        set(value) = prefs.edit().putStringSet("split_pkgs", value.toSet()).apply()

    var useDoh: Boolean
        get() = prefs.getBoolean("use_doh", false)
        set(value) = prefs.edit().putBoolean("use_doh", value).apply()

    var customDns: String
        get() = prefs.getString("custom_dns", "") ?: ""
        set(value) = prefs.edit().putString("custom_dns", value).apply()

    var fragmentEnabled: Boolean
        get() = prefs.getBoolean("frag_on", false)
        set(value) = prefs.edit().putBoolean("frag_on", value).apply()

    var fragmentPackets: String
        get() = prefs.getString("frag_packets", "tlshello") ?: "tlshello"
        set(value) = prefs.edit().putString("frag_packets", value).apply()

    var fragmentLength: String
        get() = prefs.getString("frag_len", "100-200") ?: "100-200"
        set(value) = prefs.edit().putString("frag_len", value).apply()

    var fragmentInterval: String
        get() = prefs.getString("frag_int", "10-20") ?: "10-20"
        set(value) = prefs.edit().putString("frag_int", value).apply()

    var autoConnectFastest: Boolean
        get() = prefs.getBoolean("auto_fastest", false)
        set(value) = prefs.edit().putBoolean("auto_fastest", value).apply()

    var autoUpdateSubs: Boolean
        get() = prefs.getBoolean("auto_update_subs", false)
        set(value) = prefs.edit().putBoolean("auto_update_subs", value).apply()

    var lastSubUpdateAt: Long
        get() = prefs.getLong("last_sub_update", 0L)
        set(value) = prefs.edit().putLong("last_sub_update", value).apply()

    var language: String
        get() = prefs.getString("lang", "system") ?: "system"
        set(value) = prefs.edit().putString("lang", value).apply()

    var glassEnabled: Boolean
        get() = prefs.getBoolean("glass_on", true)
        set(value) = prefs.edit().putBoolean("glass_on", value).apply()

    var glassBlur: Float
        get() = prefs.getFloat("glass_blur", 18f)
        set(value) = prefs.edit().putFloat("glass_blur", value).apply()

    var glassAlpha: Float
        get() = prefs.getFloat("glass_alpha", 0.26f)
        set(value) = prefs.edit().putFloat("glass_alpha", value).apply()

    var nativeProfiles: List<NativeVpnProfile>
        get() = readArray("native_vpns").mapNotNull { o ->
            val type = runCatching { NativeVpnType.valueOf(o.optString("type")) }.getOrNull() ?: return@mapNotNull null
            NativeVpnProfile(
                id = o.optString("id").ifEmpty { UUID.randomUUID().toString() },
                name = o.optString("name"),
                type = type,
                server = o.optString("server"),
                identity = o.optString("identity"),
                username = o.optString("username"),
                password = o.optString("password"),
                presharedKey = o.optString("psk"),
                l2tpSecret = o.optString("l2tpSecret"),
                mtu = o.optInt("mtu", 1360),
            )
        }
        set(value) = writeArray("native_vpns", value.map { p ->
            JSONObject()
                .put("id", p.id)
                .put("name", p.name)
                .put("type", p.type.name)
                .put("server", p.server)
                .put("identity", p.identity)
                .put("username", p.username)
                .put("password", p.password)
                .put("psk", p.presharedKey)
                .put("l2tpSecret", p.l2tpSecret)
                .put("mtu", p.mtu)
        })

    var activeNativeId: String?
        get() = prefs.getString("active_native_vpn", null)
        set(value) = prefs.edit().putString("active_native_vpn", value).apply()

    private fun readArray(key: String): List<JSONObject> {
        val arr = runCatching { JSONArray(prefs.getString(key, "[]")) }.getOrDefault(JSONArray())
        return List(arr.length()) { arr.getJSONObject(it) }
    }

    private fun writeArray(key: String, items: List<JSONObject>) {
        prefs.edit().putString(key, JSONArray(items).toString()).apply()
    }
}
