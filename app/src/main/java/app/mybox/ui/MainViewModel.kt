package app.mybox.ui

import android.app.Application
import android.content.pm.ApplicationInfo
import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.toArgb
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import app.mybox.core.ConfigBuilder
import app.mybox.core.GeoFiles
import app.mybox.core.GeoReader
import app.mybox.core.LinkParser
import app.mybox.data.NativeVpnProfile
import app.mybox.data.Profile
import app.mybox.data.SplitMode
import app.mybox.data.Store
import app.mybox.data.Subscription
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import libv2ray.Libv2ray
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.atomic.AtomicBoolean

data class AppInfo(val pkg: String, val label: String, val isSystem: Boolean)

/** Key of the group that holds servers added by hand (not from a subscription). */
const val MANUAL_GROUP = "manual"

class MainViewModel(app: Application) : AndroidViewModel(app) {
    private val store = Store(app)

    val profiles = mutableStateListOf<Profile>().apply { addAll(store.profiles) }
    val subscriptions = mutableStateListOf<Subscription>().apply { addAll(store.subscriptions) }

    /** Latency in ms; -1 means the server did not respond. Absent means not tested yet. */
    val pings = mutableStateMapOf<String, Int>()

    /** Profile ids that are being tested right now. */
    val testing = mutableStateListOf<String>()

    /** Top 10 fastest responding servers across all groups, sorted fastest-first. */
    val topFastest = mutableStateListOf<Profile>()
    var scanningFastest by mutableStateOf(false)
        private set
    var hasRunStartupAutoConnect = false

    /** Subscription ids that are being downloaded right now. */
    val updating = mutableStateListOf<String>()

    /** Group keys (subscription id or [MANUAL_GROUP]) that are expanded in the list. */
    val expanded = mutableStateListOf<String>()

    val nativeProfiles = mutableStateListOf<NativeVpnProfile>().apply { addAll(store.nativeProfiles) }
    var selectedNativeId by mutableStateOf(store.activeNativeId)
        private set

    fun saveNativeProfile(p: NativeVpnProfile) {
        val idx = nativeProfiles.indexOfFirst { it.id == p.id }
        if (idx >= 0) nativeProfiles[idx] = p else nativeProfiles.add(p)
        store.nativeProfiles = nativeProfiles.toList()
    }

    fun deleteNativeProfile(p: NativeVpnProfile) {
        nativeProfiles.remove(p)
        if (selectedNativeId == p.id) selectNativeProfile(null)
        store.nativeProfiles = nativeProfiles.toList()
    }

    fun selectNativeProfile(id: String?) {
        selectedNativeId = id
        store.activeNativeId = id
    }

    var selectedId by mutableStateOf(store.selectedId)
        private set
    var message by mutableStateOf<String?>(null)

    /** Recently selected server ids, newest first. */
    val recent = mutableStateListOf<String>().apply { addAll(store.recentIds) }

    /** Which tab of the V2Box home screen is open: 0 Home, 1 Configs, 2 Settings. */
    var homeTab by mutableStateOf(0)

    init {
        if (AppColors.overrides.isEmpty()) {
            // Colour roles of designs that no longer exist are dropped.
            val valid = ColorRole.entries.map { it.name }.toSet()
            AppColors.overrides.putAll(store.colorOverrides.filterKeys { it in valid })
        }
        GlassStyle.enabled = store.glassEnabled
        GlassStyle.blurDp = store.glassBlur
        GlassStyle.alpha = store.glassAlpha
        val sel = profiles.firstOrNull { it.id == selectedId }
        if (sel != null) expanded.add(sel.subscriptionId ?: MANUAL_GROUP)
    }

    fun toggleGroup(key: String) {
        if (!expanded.remove(key)) expanded.add(key)
    }

    fun serversOf(groupKey: String): List<Profile> =
        profiles.filter { (it.subscriptionId ?: MANUAL_GROUP) == groupKey }

    fun linksOf(groupKey: String): List<String> = serversOf(groupKey).map { it.link }

    var design by mutableStateOf(store.design)
        private set

    fun setColor(role: ColorRole, color: androidx.compose.ui.graphics.Color) {
        AppColors.overrides[role.name] = color.toArgb()
        store.colorOverrides = AppColors.overrides.toMap()
    }

    fun resetColor(role: ColorRole) {
        AppColors.overrides.remove(role.name)
        store.colorOverrides = AppColors.overrides.toMap()
    }

    fun applyPreset(design: Design, preset: ColorPreset) {
        ColorRole.entries.filter { it.design == design }.forEach { AppColors.overrides.remove(it.name) }
        preset.colors.forEach { (role, argb) -> AppColors.overrides[role.name] = argb.toInt() }
        store.colorOverrides = AppColors.overrides.toMap()
        chooseDesign(design)
    }

    fun resetColors(design: Design) {
        ColorRole.entries.filter { it.design == design }.forEach { AppColors.overrides.remove(it.name) }
        store.colorOverrides = AppColors.overrides.toMap()
    }

    fun chooseDesign(d: Design) {
        design = d.name
        store.design = d.name
    }

    // ---- smart routing -----------------------------------------------------------------------

    var bypassIran by mutableStateOf(store.bypassIran)
        private set
    var directRules by mutableStateOf(store.directRules)
        private set
    var proxyRules by mutableStateOf(store.proxyRules)
        private set
    var geoTag by mutableStateOf(store.geoTag)
        private set
    var geoBusy by mutableStateOf(false)
        private set

    var hotspotSharing by mutableStateOf(store.hotspotSharing)
        private set
    var hotspotAuth by mutableStateOf(store.hotspotAuth)
        private set
    var hotspotUser by mutableStateOf(store.hotspotUser)
        private set
    var hotspotPass by mutableStateOf(store.hotspotPass)
        private set

    fun chooseHotspot(on: Boolean) {
        hotspotSharing = on
        store.hotspotSharing = on
    }

    fun chooseHotspotAuth(on: Boolean) {
        if (on && (hotspotUser.isEmpty() || hotspotPass.isEmpty())) newHotspotLogin()
        hotspotAuth = on
        store.hotspotAuth = on
    }

    /** A fresh random login for devices that use the hotspot proxy. */
    fun newHotspotLogin() {
        val rnd = java.security.SecureRandom()
        val alphabet = "abcdefghijkmnpqrstuvwxyzABCDEFGHJKLMNPQRSTUVWXYZ23456789"
        fun word(n: Int) = (1..n).map { alphabet[rnd.nextInt(alphabet.length)] }.joinToString("")
        hotspotUser = "box" + word(4)
        hotspotPass = word(10)
        store.hotspotUser = hotspotUser
        store.hotspotPass = hotspotPass
    }

    var killSwitch by mutableStateOf(store.killSwitch)
        private set

    fun chooseKillSwitch(on: Boolean) {
        killSwitch = on
        store.killSwitch = on
    }

    var useDoh by mutableStateOf(store.useDoh)
        private set
    var customDns by mutableStateOf(store.customDns)
        private set
    var fragmentEnabled by mutableStateOf(store.fragmentEnabled)
        private set
    var fragmentPackets by mutableStateOf(store.fragmentPackets)
        private set
    var fragmentLength by mutableStateOf(store.fragmentLength)
        private set
    var fragmentInterval by mutableStateOf(store.fragmentInterval)
        private set
    var autoConnectFastest by mutableStateOf(store.autoConnectFastest)
        private set
    var autoUpdateSubs by mutableStateOf(store.autoUpdateSubs)
        private set
    var language by mutableStateOf(store.language)
        private set
    var glassEnabled by mutableStateOf(store.glassEnabled)
        private set
    var glassBlur by mutableStateOf(store.glassBlur)
        private set
    var glassAlpha by mutableStateOf(store.glassAlpha)
        private set

    fun chooseUseDoh(on: Boolean) {
        useDoh = on
        store.useDoh = on
    }

    fun editCustomDns(text: String) {
        customDns = text
        store.customDns = text
    }

    fun chooseFragment(on: Boolean) {
        fragmentEnabled = on
        store.fragmentEnabled = on
    }

    fun editFragmentPackets(text: String) {
        fragmentPackets = text
        store.fragmentPackets = text
    }

    fun editFragmentLength(text: String) {
        fragmentLength = text
        store.fragmentLength = text
    }

    fun editFragmentInterval(text: String) {
        fragmentInterval = text
        store.fragmentInterval = text
    }

    fun chooseAutoConnectFastest(on: Boolean) {
        autoConnectFastest = on
        store.autoConnectFastest = on
    }

    fun chooseAutoUpdateSubs(on: Boolean) {
        autoUpdateSubs = on
        store.autoUpdateSubs = on
    }

    fun chooseLanguage(lang: String) {
        language = lang
        store.language = lang
    }

    fun chooseGlassEnabled(on: Boolean) {
        glassEnabled = on
        store.glassEnabled = on
        GlassStyle.enabled = on
    }

    fun updateGlassBlur(dp: Float) {
        val v = dp.coerceIn(0f, 32f)
        glassBlur = v
        store.glassBlur = v
        GlassStyle.blurDp = v
    }

    fun updateGlassAlpha(alpha: Float) {
        val v = alpha.coerceIn(0.08f, 0.85f)
        glassAlpha = v
        store.glassAlpha = v
        GlassStyle.alpha = v
    }

    fun resetGlass() {
        chooseGlassEnabled(true)
        updateGlassBlur(18f)
        updateGlassAlpha(0.26f)
    }

    fun chooseBypass(on: Boolean) {
        bypassIran = on
        store.bypassIran = on
    }

    fun editDirectRules(text: String) {
        directRules = text
        store.directRules = text
    }

    fun editProxyRules(text: String) {
        proxyRules = text
        store.proxyRules = text
    }

    fun updateGeo() {
        if (geoBusy) return
        viewModelScope.launch {
            geoBusy = true
            try {
                val app = getApplication<Application>()
                fun counts() = runCatching {
                    (GeoReader.read(app, GeoReader.Kind.IP, "ir")?.size ?: 0) to
                        (GeoReader.read(app, GeoReader.Kind.SITE, "category-ir")?.size ?: 0)
                }.getOrNull()
                val (tag, before, after) = withContext(Dispatchers.IO) {
                    val b = counts()
                    val t = GeoFiles.update(app)
                    Triple(t, b, counts())
                }
                geoTag = tag
                store.geoTag = tag
                fun delta(a: Int, b: Int) = if (a == b) "$b" else "$b (${if (b > a) "+" else ""}${b - a})"
                message = if (before != null && after != null) {
                    "Updated to $tag: IP ranges ${delta(before.first, after.first)}, " +
                        "sites ${delta(before.second, after.second)}. Applies on next connect."
                } else {
                    "Updated to $tag. Applies on next connect."
                }
            } catch (t: Throwable) {
                message = "Geo update failed: ${t.message}"
            } finally {
                geoBusy = false
            }
        }
    }

    // ---- per-app VPN -------------------------------------------------------------------------

    var splitMode by mutableStateOf(store.splitMode)
        private set
    val splitPackages = mutableStateListOf<String>().apply { addAll(store.splitPackages) }
    var apps by mutableStateOf<List<AppInfo>>(emptyList())
        private set

    fun chooseSplitMode(mode: SplitMode) {
        splitMode = mode
        store.splitMode = mode
    }

    fun togglePackage(pkg: String) {
        if (!splitPackages.remove(pkg)) splitPackages.add(pkg)
        store.splitPackages = splitPackages.toSet()
    }

    fun clearPackages() {
        splitPackages.clear()
        store.splitPackages = emptySet()
    }

    fun loadApps() {
        if (apps.isNotEmpty()) return
        viewModelScope.launch {
            apps = withContext(Dispatchers.IO) {
                val pm = getApplication<Application>().packageManager
                val own = getApplication<Application>().packageName
                pm.getInstalledApplications(0)
                    .filter { it.packageName != own }
                    .map {
                        AppInfo(
                            pkg = it.packageName,
                            label = pm.getApplicationLabel(it).toString(),
                            isSystem = it.flags and ApplicationInfo.FLAG_SYSTEM != 0,
                        )
                    }
                    .sortedBy { it.label.lowercase() }
            }
        }
    }

    // ---- servers -----------------------------------------------------------------------------

    fun select(id: String) {
        selectedId = id
        store.selectedId = id
        recent.remove(id)
        recent.add(0, id)
        while (recent.size > 5) recent.removeAt(recent.lastIndex)
        store.recentIds = recent.toList()
    }

    fun delete(p: Profile) {
        profiles.remove(p)
        pings.remove(p.id)
        topFastest.remove(p)
        persistProfiles()
        pruneRecent()
        fixSelection()
    }

    /** Removes every server of the group that failed its last test. */
    fun deleteDead(groupKey: String): Int {
        val dead = serversOf(groupKey).filter { (pings[it.id] ?: 0) < 0 }
        profiles.removeAll(dead)
        topFastest.removeAll(dead.toSet())
        dead.forEach { pings.remove(it.id) }
        persistProfiles()
        pruneRecent()
        fixSelection()
        return dead.size
    }

    /** Adds every supported link found in [text] as manual servers. Returns how many were new. */
    fun addFromText(text: String): Int {
        val known = serversOf(MANUAL_GROUP).map { it.link }.toSet()
        var added = 0
        for (link in LinkParser.extractLinks(text).distinct()) {
            if (link in known) continue
            val parsed = LinkParser.parse(link) ?: continue
            profiles.add(Profile(name = parsed.name, link = link))
            added++
        }
        persistProfiles()
        fixSelection()
        return added
    }

    private fun persistProfiles() {
        store.profiles = profiles.toList()
    }

    private fun pruneRecent() {
        val valid = profiles.mapTo(HashSet()) { it.id }
        if (recent.removeAll { it !in valid }) {
            store.recentIds = recent.toList()
        }
    }

    private fun fixSelection() {
        if (profiles.none { it.id == selectedId }) {
            selectedId = profiles.firstOrNull()?.id
            store.selectedId = selectedId
        }
    }

    // ---- subscriptions -----------------------------------------------------------------------

    fun addSubscription(name: String, url: String) {
        val sub = Subscription(name = name.ifBlank { Uri.parse(url).host ?: "Subscription" }, url = url)
        subscriptions.add(sub)
        store.subscriptions = subscriptions.toList()
        expanded.add(sub.id)
        updateSubscription(sub)
    }

    fun updateSubscription(sub: Subscription) {
        viewModelScope.launch {
            if (downloadInto(sub)) {
                pingGroup(sub.id)
            }
        }
    }

    fun updateAll() {
        viewModelScope.launch {
            subscriptions.toList().forEach { if (downloadInto(it)) pingGroup(it.id) }
        }
    }

    fun deleteSubscription(sub: Subscription) {
        subscriptions.remove(sub)
        store.subscriptions = subscriptions.toList()
        expanded.remove(sub.id)
        val own = serversOf(sub.id)
        profiles.removeAll(own)
        topFastest.removeAll(own.toSet())
        own.forEach { pings.remove(it.id) }
        persistProfiles()
        pruneRecent()
        fixSelection()
    }

    /**
     * Downloads the subscription and swaps its server list. Servers whose link is unchanged keep
     * their id (so selection and latency results survive an update).
     */
    private suspend fun downloadInto(sub: Subscription): Boolean {
        if (sub.id in updating) return false
        updating.add(sub.id)
        try {
            val (body, userInfo) = withContext(Dispatchers.IO) { download(sub.url) }
            if (subscriptions.none { it.id == sub.id }) return false
            applyUsage(sub, userInfo)
            val links = LinkParser.extractLinks(body).distinct()
            if (links.isEmpty()) {
                message = "\"${sub.name}\": no servers found in the response"
                return false
            }
            val old = serversOf(sub.id).associateBy { it.link }
            val fresh = links.mapNotNull { link ->
                old[link] ?: LinkParser.parse(link)?.let {
                    Profile(name = it.name, link = link, subscriptionId = sub.id)
                }
            }
            profiles.removeAll(old.values.toSet())
            profiles.addAll(fresh)
            persistProfiles()
            pruneRecent()
            fixSelection()
            message = "\"${sub.name}\": ${fresh.size} servers"
            return true
        } catch (t: Throwable) {
            message = "Update failed for \"${sub.name}\": ${t.message}"
            return false
        } finally {
            updating.remove(sub.id)
        }
    }

    /** Returns the response body and the provider's `subscription-userinfo` header (if any). */
    private fun download(url: String): Pair<String, String?> {
        var current = URL(url)
        repeat(6) {
            require(current.protocol.equals("http", true) || current.protocol.equals("https", true)) {
                "Unsupported URL scheme: ${current.protocol}"
            }
            val c = current.openConnection() as HttpURLConnection
            c.instanceFollowRedirects = false
            c.connectTimeout = 15_000
            c.readTimeout = 20_000
            c.setRequestProperty("User-Agent", "MyV2Box/1.0")
            try {
                val code = c.responseCode
                if (code in 301..303 || code == 307 || code == 308) {
                    val loc = c.getHeaderField("Location") ?: error("Redirect without Location")
                    current = URL(current, loc)
                    return@repeat
                }
                require(code in 200..299) { "HTTP $code" }
                val body = c.inputStream.bufferedReader().use { it.readText() }
                return body to c.getHeaderField("subscription-userinfo")
            } finally {
                c.disconnect()
            }
        }
        error("Too many redirects")
    }

    /**
     * Stores remaining data and expiry. Header format:
     * `upload=1; download=2; total=3; expire=1700000000` (all optional).
     */
    private fun applyUsage(sub: Subscription, header: String?) {
        if (header.isNullOrBlank()) return
        val m = header.split(';').map { it.trim() }.filter { '=' in it }
            .associate { it.substringBefore('=').trim().lowercase() to it.substringAfter('=').trim() }
        fun num(key: String): Long? = m[key]?.let { it.toLongOrNull() ?: it.toDoubleOrNull()?.toLong() }
        val up = num("upload")
        val down = num("download")
        val used = if (up != null || down != null) (up ?: 0) + (down ?: 0) else -1L
        val total = num("total") ?: -1L
        val expire = if ("expire" in m) (num("expire") ?: 0L) else -1L
        val i = subscriptions.indexOfFirst { it.id == sub.id }
        if (i < 0) return
        subscriptions[i] = subscriptions[i].copy(usedBytes = used, totalBytes = total, expireAt = expire)
        store.subscriptions = subscriptions.toList()
    }

    // ---- latency test + sorting --------------------------------------------------------------

    /** Tests every server of all groups, builds the Top 10 fastest list, and optionally connects to #1. */
    fun scanFastest(autoConnect: Boolean = false, onReadyToConnect: (() -> Unit)? = null) {
        if (scanningFastest) return
        viewModelScope.launch {
            scanningFastest = true
            try {
                if (autoUpdateSubs && subscriptions.isNotEmpty()) {
                    val elapsed = System.currentTimeMillis() - store.lastSubUpdateAt
                    if (elapsed >= 24L * 60 * 60 * 1000) {
                        subscriptions.toList().forEach { downloadInto(it) }
                        store.lastSubUpdateAt = System.currentTimeMillis()
                    }
                }
                val all = profiles.toList()
                if (all.isEmpty()) {
                    topFastest.clear()
                    message = "Add a server first"
                    return@launch
                }
                val gate = Semaphore(6)
                coroutineScope {
                    all.map { p -> async { gate.withPermit { ping(p) } } }.awaitAll()
                }
                val groups = listOf(MANUAL_GROUP) + subscriptions.map { it.id }
                groups.forEach { sortGroup(it) }
                val best = profiles
                    .filter { (pings[it.id] ?: -1) >= 0 }
                    .sortedBy { pings[it.id] ?: Int.MAX_VALUE }
                    .take(10)
                topFastest.clear()
                topFastest.addAll(best)
                if (best.isNotEmpty()) {
                    val first = best.first()
                    if (autoConnect) {
                        select(first.id)
                        onReadyToConnect?.invoke()
                        message = "Fastest: ${first.name} (${pings[first.id]} ms)"
                    } else {
                        message = "Found ${best.size} fastest server(s)"
                    }
                } else {
                    message = "No responding servers found"
                }
            } finally {
                scanningFastest = false
            }
        }
    }

    /** Refreshes subscriptions automatically if enabled and more than 24h have passed. */
    fun checkAutoUpdateSubs() {
        if (!autoUpdateSubs || subscriptions.isEmpty()) return
        val elapsed = System.currentTimeMillis() - store.lastSubUpdateAt
        if (elapsed < 24L * 60 * 60 * 1000) return
        viewModelScope.launch {
            subscriptions.toList().forEach { downloadInto(it) }
            store.lastSubUpdateAt = System.currentTimeMillis()
        }
    }

    fun pingAll() {
        viewModelScope.launch {
            val groups = listOf(MANUAL_GROUP) + subscriptions.map { it.id }
            groups.forEach { pingGroup(it) }
        }
    }

    fun pingGroupAsync(groupKey: String) {
        viewModelScope.launch { pingGroup(groupKey) }
    }

    fun pingOne(p: Profile) {
        viewModelScope.launch { ping(p) }
    }

    /** Tests every server of a group (a few at a time), then sorts it fastest-first. */
    private suspend fun pingGroup(groupKey: String) {
        val list = serversOf(groupKey)
        if (list.isEmpty()) return
        val gate = Semaphore(6)
        coroutineScope {
            list.map { p -> async { gate.withPermit { ping(p) } } }.awaitAll()
        }
        sortGroup(groupKey)
    }

    private val coreEnvReady = AtomicBoolean(false)

    private fun ensureCoreEnv() {
        if (coreEnvReady.get()) return
        synchronized(coreEnvReady) {
            if (coreEnvReady.get()) return
            val app = getApplication<Application>()
            GeoFiles.ensure(app)
            Libv2ray.initCoreEnv(app.filesDir.absolutePath, "")
            coreEnvReady.set(true)
        }
    }

    private suspend fun ping(p: Profile) {
        if (p.id in testing) return
        testing.add(p.id)
        try {
            val ms = withContext(Dispatchers.IO) {
                runCatching {
                    ensureCoreEnv()
                    val parsed = LinkParser.parse(p.link) ?: return@runCatching -1
                    Libv2ray.measureOutboundDelay(
                        ConfigBuilder.testConfig(parsed), "https://www.gstatic.com/generate_204",
                    ).toInt()
                }.getOrDefault(-1)
            }
            if (profiles.any { it.id == p.id }) {
                pings[p.id] = ms
            }
        } finally {
            testing.remove(p.id)
        }
    }

    /** Fastest first, untested next, dead servers last. */
    private fun sortGroup(groupKey: String) {
        fun rank(id: String): Int = when (val v = pings[id]) {
            null -> Int.MAX_VALUE - 1
            else -> if (v < 0) Int.MAX_VALUE else v
        }
        val slots = profiles.indices.filter { (profiles[it].subscriptionId ?: MANUAL_GROUP) == groupKey }
        val sorted = slots.map { profiles[it] }.sortedBy { rank(it.id) }
        slots.forEachIndexed { i, slot -> profiles[slot] = sorted[i] }
        persistProfiles()
    }
}
