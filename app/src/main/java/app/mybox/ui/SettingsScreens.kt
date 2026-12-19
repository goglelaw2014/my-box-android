package app.mybox.ui

import android.content.Intent
import android.provider.Settings
import androidx.compose.foundation.clickable
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Switch
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Dashboard
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Dns
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Route
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.VpnKey
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.RadioButton
import androidx.compose.material3.TextButton
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.ui.graphics.Color
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import app.mybox.R
import app.mybox.core.AppLog
import app.mybox.core.GeoReader
import app.mybox.data.Profile
import app.mybox.vpn.VpnState
import app.mybox.vpn.VpnStatus
import androidx.compose.material3.OutlinedButton
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.produceState
import app.mybox.data.SplitMode
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

internal fun splitSummary(vm: MainViewModel) = when (vm.splitMode) {
    SplitMode.ALL -> "All apps use the VPN"
    SplitMode.ONLY_SELECTED -> "Only ${vm.splitPackages.size} selected app(s) use the VPN"
    SplitMode.EXCEPT_SELECTED -> "${vm.splitPackages.size} app(s) bypass the VPN"
}

// =================================================================================================
// Settings hub
// =================================================================================================

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun SettingsScreen(vm: MainViewModel, onBack: () -> Unit, open: (String) -> Unit) {
    Scaffold(
        containerColor = Color.Transparent,
        topBar = {
            TopAppBar(
                title = { Text(tr(R.string.tab_settings)) },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent),
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, tr(R.string.back)) } },
            )
        },
    ) { pad ->
        Column(Modifier.padding(pad).fillMaxSize().verticalScroll(rememberScrollState())) { SettingsList(vm, open) }
    }
}

/** The rows of the settings page. */
@Composable
internal fun SettingsList(vm: MainViewModel, open: (String) -> Unit) {
    var pickDesign by remember { mutableStateOf(false) }
    var pickLang by remember { mutableStateOf(false) }
    SettingsRow(Icons.Default.Bolt, tr(R.string.auto_connect_title), tr(R.string.auto_connect_sub)) { open("autoconnect") }
    HorizontalDivider()
    SettingsRow(Icons.Default.VpnKey, tr(R.string.native_vpn_title), tr(R.string.native_vpn_sub)) { open("native_vpn") }
    HorizontalDivider()
    SettingsRow(Icons.Default.Dns, tr(R.string.network_title), tr(R.string.network_sub)) { open("network") }
    HorizontalDivider()
    SettingsRow(Icons.Default.Tune, tr(R.string.settings_apps), splitSummary(vm)) { open("apps") }
    HorizontalDivider()
    SettingsRow(
        Icons.Default.Route, tr(R.string.settings_routing),
        (if (vm.bypassIran) "Bypass Iran is on" else "Bypass Iran is off") + " - lists ${vm.geoTag}",
    ) { open("routing") }
    HorizontalDivider()
    SettingsRow(
        Icons.Default.Wifi, tr(R.string.settings_hotspot),
        if (vm.hotspotSharing) "On - other devices can use the VPN through a proxy" else "Off",
    ) { open("hotspot") }
    HorizontalDivider()
    SettingsRow(
        Icons.Default.Shield, tr(R.string.settings_killswitch),
        if (vm.killSwitch) "On - traffic is blocked if the VPN drops" else "Off",
    ) { open("killswitch") }
    HorizontalDivider()
    SettingsRow(Icons.Default.Description, tr(R.string.logs_title), tr(R.string.logs_sub)) { open("logs") }
    HorizontalDivider()
    SettingsRow(
        Icons.Default.Language, tr(R.string.language_title),
        when (vm.language) {
            "fa" -> tr(R.string.lang_fa)
            "en" -> tr(R.string.lang_en)
            else -> tr(R.string.lang_system)
        },
    ) { pickLang = true }
    HorizontalDivider()
    SettingsRow(Icons.Default.Dashboard, tr(R.string.settings_design), Design.from(vm.design).label) { pickDesign = true }
    HorizontalDivider()
    SettingsRow(Icons.Default.Palette, tr(R.string.settings_colors), "Change every color of the current design") { open("colors") }
    HorizontalDivider()

    if (pickDesign) {
        AlertDialog(
            onDismissRequest = { pickDesign = false },
            title = { Text(tr(R.string.settings_design)) },
            text = {
                Column {
                    Design.entries.forEach { d ->
                        Row(
                            Modifier.fillMaxWidth().clickable { vm.chooseDesign(d); pickDesign = false },
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            RadioButton(Design.from(vm.design) == d, { vm.chooseDesign(d); pickDesign = false })
                            Text(d.label)
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { pickDesign = false }) { Text(tr(R.string.close)) } },
        )
    }

    if (pickLang) {
        val options = listOf("system" to tr(R.string.lang_system), "en" to tr(R.string.lang_en), "fa" to tr(R.string.lang_fa))
        AlertDialog(
            onDismissRequest = { pickLang = false },
            title = { Text(tr(R.string.language_title)) },
            text = {
                Column {
                    options.forEach { (code, label) ->
                        Row(
                            Modifier.fillMaxWidth().clickable { vm.chooseLanguage(code); pickLang = false },
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            RadioButton(vm.language == code, { vm.chooseLanguage(code); pickLang = false })
                            Text(label)
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { pickLang = false }) { Text(tr(R.string.close)) } },
        )
    }
}

@Composable
private fun SettingsRow(icon: androidx.compose.ui.graphics.vector.ImageVector, title: String, subtitle: String, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 4.dp)
            .glassCard(tint = AppColors[ColorRole.V2_CARD], accent = AppColors[ColorRole.V2_ACCENT])
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, null, tint = MaterialTheme.colorScheme.primary)
        Spacer(Modifier.size(16.dp))
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

// =================================================================================================
// Hotspot sharing
// =================================================================================================

/** Sends one plain-HTTP proxy request (to a tiny Google page) and describes the result. */
private fun probeHttpProxy(ip: String, port: Int): String = runCatching {
    val started = System.nanoTime()
    java.net.Socket().use { s ->
        s.connect(java.net.InetSocketAddress(ip, port), 4000)
        s.soTimeout = 10_000
        s.getOutputStream().apply {
            write(
                ("GET http://www.gstatic.com/generate_204 HTTP/1.1\r\nHost: www.gstatic.com\r\n" +
                    "Connection: close\r\n\r\n").toByteArray(),
            )
            flush()
        }
        val line = s.getInputStream().bufferedReader().readLine() ?: error("closed without an answer")
        val ms = (System.nanoTime() - started) / 1_000_000
        when {
            " 204" in line -> "OK ($ms ms)"
            " 407" in line -> "proxy answers and needs a login (listener works)"
            else -> "answered: ${line.take(60)}"
        }
    }
}.getOrElse { "FAILED: ${it.message ?: it.javaClass.simpleName}" }

private class LocalAddress(val iface: String, val ip: String, val likelyHotspot: Boolean)

/** IPv4 addresses of this phone, so the user can pick the one the hotspot devices should use. */
private fun localAddresses(): List<LocalAddress> = runCatching {
    val hotspotName = Regex("^(ap\\d*|swlan\\d*|softap\\d*|wlan[1-9]\\d*|rndis\\d*|ncm\\d*|usb\\d*|bt-pan|eth\\d*)$")
    java.net.NetworkInterface.getNetworkInterfaces().toList()
        .filter { it.isUp && !it.isLoopback && !it.name.startsWith("tun") && !it.name.startsWith("dummy") }
        .flatMap { nif ->
            nif.inetAddresses.toList().filterIsInstance<java.net.Inet4Address>().map {
                LocalAddress(nif.name, it.hostAddress.orEmpty(), hotspotName.matches(nif.name))
            }
        }
        .sortedByDescending { it.likelyHotspot }
}.getOrDefault(emptyList())

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun HotspotScreen(vm: MainViewModel, onBack: () -> Unit) {
    val ctx = LocalContext.current
    val status by VpnState.status.collectAsState()
    val sharing by VpnState.sharing.collectAsState()
    var refresh by remember { mutableStateOf(0) }
    val addresses by produceState<List<LocalAddress>>(emptyList(), refresh, status) {
        value = withContext(Dispatchers.IO) { localAddresses() }
    }
    val connected = status is VpnStatus.Connected
    val scope = rememberCoroutineScope()
    var testing by remember { mutableStateOf(false) }
    var testResults by remember { mutableStateOf(emptyList<String>()) }

    Scaffold(
        containerColor = Color.Transparent,
        topBar = {
            TopAppBar(
                title = { Text("Hotspot sharing") },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent),
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") } },
            )
        },
    ) { pad ->
        Column(
            Modifier.padding(pad).fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Share the VPN with other devices", style = MaterialTheme.typography.titleMedium)
                    Text(
                        "While MY BOX is connected, phones and computers on your hotspot can use the same " +
                            "unfiltered connection through a proxy on this phone.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Spacer(Modifier.size(12.dp))
                Switch(vm.hotspotSharing, vm::chooseHotspot)
            }

            // Live status
            val s = sharing
            val statusText = when {
                !vm.hotspotSharing -> null
                !connected -> "Connect to start sharing."
                s != null -> s.message
                else -> "Reconnect to apply this setting."
            }
            if (statusText != null) {
                Text(
                    statusText,
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (s != null && !s.active) MaterialTheme.colorScheme.error
                    else MaterialTheme.colorScheme.primary,
                )
            }
            Text(
                "Changes apply the next time you connect.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            HorizontalDivider()

            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Require a login", style = MaterialTheme.typography.titleMedium)
                    Text(
                        "Safer, but Android's Wi-Fi proxy setting cannot send a login; browsers will ask for it, " +
                            "iPhones and Windows can store it.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Spacer(Modifier.size(12.dp))
                Switch(vm.hotspotAuth, vm::chooseHotspotAuth)
            }
            if (vm.hotspotAuth) {
                Text("User: ${vm.hotspotUser}", fontFamily = FontFamily.Monospace)
                Text("Password: ${vm.hotspotPass}", fontFamily = FontFamily.Monospace)
                OutlinedButton(onClick = vm::newHotspotLogin) { Text("New login") }
            } else {
                Text(
                    "Without a login, anyone who can reach this phone on a network can use your VPN while " +
                        "sharing is on. Turn sharing off before joining a public Wi-Fi.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                )
            }

            HorizontalDivider()

            Text("On the other device", style = MaterialTheme.typography.titleMedium)
            Text(
                "1. Turn on the hotspot on this phone (Android settings) and connect the other device to it.\n" +
                    "2. On the other device open the Wi-Fi settings of that hotspot and set the proxy to Manual.\n" +
                    "3. Host: the hotspot address below.  Port: ${app.mybox.core.ConfigBuilder.LAN_HTTP_PORT}\n" +
                    "For apps that ask for a SOCKS5 proxy, use port ${app.mybox.core.ConfigBuilder.LAN_SOCKS_PORT}.",
                style = MaterialTheme.typography.bodyMedium,
            )
            Text(
                "Only apps that follow the Wi-Fi proxy are covered (browsers and most apps). Some apps, " +
                    "games and anything that uses UDP ignore it.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("This phone's addresses", Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                OutlinedButton(onClick = { refresh++ }) { Text("Refresh") }
            }
            if (addresses.isEmpty()) {
                Text("No network address found.", color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            addresses.forEach { a ->
                Text(
                    "${a.iface}   ${a.ip}" + if (a.likelyHotspot) "   <- likely the hotspot" else "",
                    fontFamily = FontFamily.Monospace,
                    color = if (a.likelyHotspot) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                )
            }
            Text(
                "The hotspot address only appears while the hotspot is on, and usually ends in .1 " +
                    "(for example 192.168.43.1).",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            HorizontalDivider()

            // Self-test: asks the proxy on this phone for a tiny page, first through 127.0.0.1 and then
            // through each of this phone's addresses. It shows which step fails.
            Text("Test the proxy on this phone", style = MaterialTheme.typography.titleMedium)
            Text(
                "Connect first and turn sharing on. If 127.0.0.1 works but the hotspot address fails, the other " +
                    "device cannot reach this phone. If both work, check the address and port on the other device.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Button(
                onClick = {
                    testing = true
                    scope.launch {
                        val port = app.mybox.core.ConfigBuilder.LAN_HTTP_PORT
                        val targets = listOf("127.0.0.1") + addresses.map { it.ip }.distinct()
                        val header = listOf(
                            "[VPN] " + when (val st = status) {
                                is VpnStatus.Connected -> "connected"
                                is VpnStatus.Connecting -> "still connecting"
                                is VpnStatus.Blocked -> "blocked by the kill switch"
                                is VpnStatus.Error -> "error: ${st.message}"
                                is VpnStatus.Disconnected -> "NOT connected through MY BOX"
                            },
                            "[Sharing switch] " + if (vm.hotspotSharing) "ON" else "OFF - turn it on, then disconnect and connect again",
                            "[Core] " + (sharing?.message
                                ?: "no hotspot proxy was started for this connection (disconnect and connect again)"),
                        )
                        testResults = header + withContext(Dispatchers.IO) {
                            targets.map { ip -> "$ip:$port   " + probeHttpProxy(ip, port) }
                        }
                        testing = false
                    }
                },
                enabled = !testing,
            ) { Text(if (testing) "Testing…" else "Run test") }
            testResults.forEach { line ->
                Text(
                    line, fontFamily = FontFamily.Monospace, style = MaterialTheme.typography.bodySmall,
                    color = when {
                        line.startsWith("[") -> MaterialTheme.colorScheme.onSurface
                        "OK" in line || "login" in line -> MaterialTheme.colorScheme.primary
                        else -> MaterialTheme.colorScheme.error
                    },
                )
            }

            Button(onClick = {
                val intents = listOf(Intent("android.settings.TETHER_SETTINGS"), Intent(Settings.ACTION_WIRELESS_SETTINGS))
                for (i in intents) {
                    if (runCatching { ctx.startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }.isSuccess) break
                }
            }) { Text("Open hotspot settings") }
            Spacer(Modifier.size(24.dp))
        }
    }
}

// =================================================================================================
// Kill switch
// =================================================================================================

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun KillSwitchScreen(vm: MainViewModel, onBack: () -> Unit) {
    val ctx = LocalContext.current
    Scaffold(
        containerColor = Color.Transparent,
        topBar = {
            TopAppBar(
                title = { Text("Kill switch") },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent),
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") } },
            )
        },
    ) { pad ->
        Column(
            Modifier.padding(pad).fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Block traffic if the VPN drops", style = MaterialTheme.typography.titleMedium)
                    Text(
                        "If the connection to the proxy breaks, the app keeps the tunnel open and drops all traffic " +
                            "instead of letting it go out on your normal connection. It reconnects automatically. " +
                            "Press Disconnect to release the block.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Spacer(Modifier.size(12.dp))
                Switch(vm.killSwitch, vm::chooseKillSwitch)
            }
            Text(
                "Apps that you excluded in App selection are not blocked, because they never use the VPN.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            HorizontalDivider()

            Text("Stronger protection from Android", style = MaterialTheme.typography.titleMedium)
            Text(
                "The in-app switch cannot help while this app is closed, before you connect, or after a restart. " +
                    "Android has its own lock for that, and only you can turn it on:",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                "1. Tap the button below to open the VPN settings.\n" +
                    "2. Tap the gear next to MY BOX.\n" +
                    "3. Turn on \"Always-on VPN\".\n" +
                    "4. Turn on \"Block connections without VPN\".",
                style = MaterialTheme.typography.bodyMedium,
            )
            Text(
                "With this lock on, Android blocks the internet whenever the VPN is not running, " +
                    "so you must connect from this app (or leave it connected) to get online.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Button(onClick = {
                ctx.startActivity(Intent(Settings.ACTION_VPN_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            }) { Text("Open VPN settings") }
            Spacer(Modifier.size(24.dp))
        }
    }
}

// =================================================================================================
// Browse the country lists that were downloaded
// =================================================================================================

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun GeoViewerScreen(vm: MainViewModel, onBack: () -> Unit) {
    val ctx = LocalContext.current
    var kind by remember { mutableStateOf(GeoReader.Kind.IP) }
    var codeField by remember { mutableStateOf("ir") }
    var loadedCode by remember { mutableStateOf("ir") }
    var search by remember { mutableStateOf("") }
    var loading by remember { mutableStateOf(true) }
    var entries by remember { mutableStateOf<List<String>?>(null) }
    var error by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(kind, loadedCode, vm.geoTag) {
        loading = true
        error = null
        try {
            entries = withContext(Dispatchers.IO) { GeoReader.read(ctx, kind, loadedCode) }
        } catch (t: Throwable) {
            entries = null
            error = t.message ?: t.javaClass.simpleName
        }
        loading = false
    }

    val shown = remember(entries, search) {
        val list = entries.orEmpty()
        if (search.isBlank()) list else list.filter { it.contains(search.trim(), ignoreCase = true) }
    }

    Scaffold(
        containerColor = Color.Transparent,
        topBar = {
            TopAppBar(
                title = { Text("Country lists") },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent),
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") } },
            )
        },
    ) { pad ->
        Column(Modifier.padding(pad).fillMaxSize()) {
            Row(Modifier.padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(kind == GeoReader.Kind.IP, {
                    kind = GeoReader.Kind.IP; codeField = "ir"; loadedCode = "ir"; search = ""
                }, label = { Text("IP ranges") })
                FilterChip(kind == GeoReader.Kind.SITE, {
                    kind = GeoReader.Kind.SITE; codeField = "category-ir"; loadedCode = "category-ir"; search = ""
                }, label = { Text("Sites") })
            }
            Row(
                Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                OutlinedTextField(
                    codeField, { codeField = it }, Modifier.weight(1f), singleLine = true,
                    label = { Text(if (kind == GeoReader.Kind.IP) "List (geoip:)" else "List (geosite:)") },
                )
                Spacer(Modifier.size(8.dp))
                Button(onClick = { loadedCode = codeField.trim() }, enabled = codeField.isNotBlank()) { Text("Load") }
            }
            OutlinedTextField(
                search, { search = it }, Modifier.fillMaxWidth().padding(horizontal = 16.dp), singleLine = true,
                label = { Text("Search in this list") },
            )
            Text(
                when {
                    loading -> "Loading…"
                    error != null -> "Could not read the list: $error"
                    entries == null -> "No list named \"$loadedCode\" in these files."
                    else -> "${entries!!.size} entries" +
                        (if (search.isNotBlank()) ", ${shown.size} match" else "") +
                        " - version ${vm.geoTag}"
                },
                Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (loading) {
                CircularProgressIndicator(Modifier.padding(16.dp).size(24.dp), strokeWidth = 2.dp)
            }
            LazyColumn(Modifier.fillMaxSize()) {
                items(shown) { e ->
                    Text(
                        e, Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 5.dp),
                        fontFamily = FontFamily.Monospace, style = MaterialTheme.typography.bodyMedium,
                    )
                }
            }
        }
    }
}

// =================================================================================================
// Auto-connect & Top 10 fastest servers
// =================================================================================================

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun AutoConnectScreen(
    vm: MainViewModel,
    onBack: () -> Unit,
    onPickFastest: (Profile) -> Unit,
    onScanAndConnect: () -> Unit,
) {
    Scaffold(
        containerColor = Color.Transparent,
        topBar = {
            TopAppBar(
                title = { Text(tr(R.string.auto_connect_title)) },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent),
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, tr(R.string.back)) } },
            )
        },
    ) { pad ->
        LazyColumn(
            Modifier.padding(pad).fillMaxSize(),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(tr(R.string.auto_connect_switch), style = MaterialTheme.typography.titleMedium)
                        Text(
                            tr(R.string.auto_connect_desc),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Spacer(Modifier.size(12.dp))
                    Switch(vm.autoConnectFastest, vm::chooseAutoConnectFastest)
                }
            }
            item {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(tr(R.string.auto_update_subs), style = MaterialTheme.typography.titleMedium)
                        Text(
                            tr(R.string.auto_update_subs_desc),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Spacer(Modifier.size(12.dp))
                    Switch(vm.autoUpdateSubs, vm::chooseAutoUpdateSubs)
                }
            }
            item {
                HorizontalDivider()
                Spacer(Modifier.size(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Button(onClick = onScanAndConnect, enabled = !vm.scanningFastest) {
                        Text(if (vm.scanningFastest) tr(R.string.scanning) else tr(R.string.scan_and_connect))
                    }
                    OutlinedButton(onClick = { vm.scanFastest(autoConnect = false) }, enabled = !vm.scanningFastest) {
                        Text(tr(R.string.scan_top10))
                    }
                    if (vm.scanningFastest) {
                        CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
                    }
                }
            }
            item {
                Text(tr(R.string.fastest_top10), style = MaterialTheme.typography.titleMedium)
                if (vm.topFastest.isEmpty()) {
                    Text(
                        tr(R.string.no_fastest_yet),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            items(vm.topFastest.withIndex().toList(), key = { it.value.id }) { (idx, p) ->
                val ms = vm.pings[p.id]
                val selected = p.id == vm.selectedId
                Row(
                    Modifier.fillMaxWidth().clickable { onPickFastest(p) }.padding(vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        "#${idx + 1}",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(width = 32.dp, height = 20.dp),
                    )
                    Text(
                        p.name,
                        Modifier.weight(1f),
                        color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        pingLabel(ms),
                        fontFamily = FontFamily.Monospace,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
                HorizontalDivider()
            }
        }
    }
}

// =================================================================================================
// DNS (DoH / Custom) & TLS Fragment
// =================================================================================================

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun NetworkScreen(vm: MainViewModel, onBack: () -> Unit) {
    Scaffold(
        containerColor = Color.Transparent,
        topBar = {
            TopAppBar(
                title = { Text(tr(R.string.network_title)) },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent),
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, tr(R.string.back)) } },
            )
        },
    ) { pad ->
        Column(
            Modifier.padding(pad).fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(tr(R.string.use_doh), style = MaterialTheme.typography.titleMedium)
                    Text(tr(R.string.use_doh_desc), style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Spacer(Modifier.size(12.dp))
                Switch(vm.useDoh, vm::chooseUseDoh)
            }
            OutlinedTextField(
                vm.customDns, vm::editCustomDns, Modifier.fillMaxWidth(), singleLine = true,
                label = { Text(tr(R.string.custom_dns)) },
                placeholder = { Text("https://1.1.1.1/dns-query") },
            )
            HorizontalDivider()
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(tr(R.string.fragment_enable), style = MaterialTheme.typography.titleMedium)
                    Text(tr(R.string.fragment_desc), style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Spacer(Modifier.size(12.dp))
                Switch(vm.fragmentEnabled, vm::chooseFragment)
            }
            if (vm.fragmentEnabled) {
                OutlinedTextField(
                    vm.fragmentPackets, vm::editFragmentPackets, Modifier.fillMaxWidth(), singleLine = true,
                    label = { Text(tr(R.string.fragment_packets)) },
                )
                OutlinedTextField(
                    vm.fragmentLength, vm::editFragmentLength, Modifier.fillMaxWidth(), singleLine = true,
                    label = { Text(tr(R.string.fragment_length)) },
                )
                OutlinedTextField(
                    vm.fragmentInterval, vm::editFragmentInterval, Modifier.fillMaxWidth(), singleLine = true,
                    label = { Text(tr(R.string.fragment_interval)) },
                )
            }
            Text(tr(R.string.applies_next_connect), style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.size(24.dp))
        }
    }
}

// =================================================================================================
// Live Xray / VPN logs
// =================================================================================================

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun LogsScreen(onBack: () -> Unit, onCopy: (String) -> Unit) {
    val lines by AppLog.lines.collectAsState()
    Scaffold(
        containerColor = Color.Transparent,
        topBar = {
            TopAppBar(
                title = { Text(tr(R.string.logs_title)) },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent),
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, tr(R.string.back)) } },
                actions = {
                    IconButton(onClick = { onCopy(lines.joinToString("\n")) }, enabled = lines.isNotEmpty()) {
                        Icon(Icons.Default.ContentCopy, tr(R.string.copy))
                    }
                    IconButton(onClick = AppLog::clear, enabled = lines.isNotEmpty()) {
                        Icon(Icons.Default.Delete, tr(R.string.clear))
                    }
                },
            )
        },
    ) { pad ->
        if (lines.isEmpty()) {
            Column(Modifier.padding(pad).fillMaxSize().padding(16.dp)) {
                Text(tr(R.string.logs_empty), color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        } else {
            LazyColumn(
                Modifier.padding(pad).fillMaxSize(),
                contentPadding = androidx.compose.foundation.layout.PaddingValues(12.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                items(lines) { line ->
                    Text(line, fontFamily = FontFamily.Monospace, style = MaterialTheme.typography.bodySmall)
                }
            }
        }
    }
}
