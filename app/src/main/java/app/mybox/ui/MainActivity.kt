package app.mybox.ui

import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Color as AColor
import android.net.VpnService
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.graphics.drawable.toBitmap
import androidx.lifecycle.viewmodel.compose.viewModel
import app.mybox.data.NativeVpnProfile
import app.mybox.data.Profile
import app.mybox.data.SplitMode
import app.mybox.data.Subscription
import app.mybox.vpn.ExitInfo
import app.mybox.vpn.NativeVpnManager
import app.mybox.vpn.Traffic
import app.mybox.vpn.V2RayVpnService
import app.mybox.vpn.VpnState
import app.mybox.vpn.VpnStatus
import com.google.zxing.BarcodeFormat
import com.google.zxing.qrcode.QRCodeWriter
import com.journeyapps.barcodescanner.ScanContract
import com.journeyapps.barcodescanner.ScanOptions
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { App() }
    }
}

@Composable
private fun App() {
    val ctx = LocalContext.current
    val vm: MainViewModel = viewModel()
    val activeDesign = Design.from(vm.design)
    val glassBg = if (activeDesign == Design.V2BOX) AppColors[ColorRole.V2_BG] else AppColors[ColorRole.MAP_BG]
    val glassCard = if (activeDesign == Design.V2BOX) AppColors[ColorRole.V2_CARD] else AppColors[ColorRole.MAP_SHEET]
    val glassAccent = if (activeDesign == Design.V2BOX) AppColors[ColorRole.V2_ACCENT] else AppColors[ColorRole.MAP_ACCENT]
    val glassGood = if (activeDesign == Design.V2BOX) AppColors[ColorRole.V2_GOOD] else AppColors[ColorRole.MAP_GOOD]
    val glassText = if (activeDesign == Design.V2BOX) AppColors[ColorRole.V2_TEXT] else AppColors[ColorRole.MAP_TEXT]
    val glassMuted = if (activeDesign == Design.V2BOX) AppColors[ColorRole.V2_MUTED] else AppColors[ColorRole.MAP_MUTED]
    val glassBad = if (activeDesign == Design.V2BOX) AppColors[ColorRole.V2_BAD] else AppColors[ColorRole.MAP_BAD]
    val isDarkBg = glassBg.luminance() < 0.5f
    val readableMuted = if (isDarkBg && glassMuted.luminance() < 0.45f) Color(0xFFB4C5DF) else glassMuted
    val scheme = if (isDarkBg) {
        darkColorScheme(
            primary = glassAccent,
            onPrimary = glassBg,
            primaryContainer = glassAccent.copy(alpha = 0.22f),
            onPrimaryContainer = glassText,
            secondary = glassGood,
            onSecondary = glassBg,
            background = glassBg,
            onBackground = glassText,
            surface = glassCard,
            onSurface = glassText,
            surfaceVariant = glassCard,
            onSurfaceVariant = readableMuted,
            surfaceContainer = glassCard,
            surfaceContainerLow = glassCard,
            surfaceContainerHigh = glassCard,
            surfaceContainerHighest = glassCard,
            outline = readableMuted.copy(alpha = 0.55f),
            outlineVariant = readableMuted.copy(alpha = 0.25f),
            error = glassBad,
            onError = Color.White,
        )
    } else {
        lightColorScheme(
            primary = glassAccent,
            onPrimary = Color.White,
            primaryContainer = glassAccent.copy(alpha = 0.16f),
            onPrimaryContainer = glassText,
            secondary = glassGood,
            onSecondary = Color.White,
            background = glassBg,
            onBackground = glassText,
            surface = glassCard,
            onSurface = glassText,
            surfaceVariant = glassCard,
            onSurfaceVariant = readableMuted,
            surfaceContainer = glassCard,
            surfaceContainerLow = glassCard,
            surfaceContainerHigh = glassCard,
            surfaceContainerHighest = glassCard,
            outline = readableMuted.copy(alpha = 0.55f),
            outlineVariant = readableMuted.copy(alpha = 0.25f),
            error = glassBad,
            onError = Color.White,
        )
    }
    MaterialTheme(colorScheme = scheme) {
        Surface(Modifier.fillMaxSize(), color = Color.Transparent, contentColor = glassText) {
            val (locRes, layoutDir) = remember(vm.language) { localizedResources(ctx, vm.language) }
            val status by VpnState.status.collectAsState()
            val snack = remember { SnackbarHostState() }
            LaunchedEffect(vm.message) {
                vm.message?.let { snack.showSnackbar(it); vm.message = null }
            }
            LaunchedEffect(status) {
                (status as? VpnStatus.Error)?.let { snack.showSnackbar("Error: ${it.message}") }
            }
            val vpnPermission = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
                if (it.resultCode == android.app.Activity.RESULT_OK) V2RayVpnService.start(ctx)
            }
            val nativeVpnConsent = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
                val pending = NativeVpnManager.pendingProfile
                NativeVpnManager.pendingProfile = null
                if (it.resultCode == android.app.Activity.RESULT_OK && pending != null) {
                    NativeVpnManager.startProvisioned(ctx, pending)
                }
            }
            val connectNativeVpn: (NativeVpnProfile) -> Unit = { p ->
                NativeVpnManager.prepare(ctx, p).fold(
                    onSuccess = { intent ->
                        if (intent != null) {
                            NativeVpnManager.pendingProfile = p
                            nativeVpnConsent.launch(intent)
                        } else {
                            NativeVpnManager.startProvisioned(ctx, p)
                        }
                    },
                    onFailure = { err -> vm.message = err.message ?: "Failed to prepare VPN" },
                )
            }
            val disconnectNativeVpn: () -> Unit = {
                NativeVpnManager.disconnect(ctx)
            }
            val openSystemVpn: () -> Unit = {
                ctx.startActivity(Intent(Settings.ACTION_VPN_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            }
            val connectNow: () -> Unit = {
                if (vm.selectedId == null) {
                    vm.message = "Add a server first"
                } else {
                    val intent = VpnService.prepare(ctx)
                    if (intent != null) vpnPermission.launch(intent) else V2RayVpnService.start(ctx)
                }
            }
            val connectOrSwitch: (Profile) -> Unit = { p ->
                vm.select(p.id)
                if (status is VpnStatus.Connected || status is VpnStatus.Blocked) {
                    V2RayVpnService.switchServer(ctx)
                    vm.message = "Switching to ${p.name}…"
                } else {
                    connectNow()
                }
            }
            LaunchedEffect(Unit) {
                vm.checkAutoUpdateSubs()
                if (!vm.hasRunStartupAutoConnect) {
                    vm.hasRunStartupAutoConnect = true
                    if (vm.autoConnectFastest && vm.profiles.isNotEmpty() &&
                        (status is VpnStatus.Disconnected || status is VpnStatus.Error)
                    ) {
                        vm.scanFastest(autoConnect = true) { connectNow() }
                    }
                }
            }
            var screen by remember { mutableStateOf("home") }
            // V2Box has Settings as a tab of the home screen; World map has a separate page.
            val toSettings = {
                if (Design.from(vm.design) == Design.V2BOX) {
                    vm.homeTab = 3
                    screen = "home"
                } else {
                    screen = "settings"
                }
            }
            CompositionLocalProvider(
                LocalStrings provides locRes,
                LocalLayoutDirection provides layoutDir,
                LocalContentColor provides glassText,
            ) {
                GlassBackdrop(bg = glassBg, accent = glassAccent, good = glassGood) {
                    Box(Modifier.fillMaxSize()) {
                        when (screen) {
                            "settings" -> {
                                BackHandler { screen = "home" }
                                SettingsScreen(vm, onBack = { screen = "home" }, open = { screen = it })
                            }
                            "apps" -> {
                                BackHandler(onBack = toSettings)
                                AppsScreen(vm, onBack = toSettings)
                            }
                            "routing" -> {
                                BackHandler(onBack = toSettings)
                                RoutingScreen(vm, onBack = toSettings, openLists = { screen = "geoview" })
                            }
                            "hotspot" -> {
                                BackHandler(onBack = toSettings)
                                HotspotScreen(vm, onBack = toSettings)
                            }
                            "killswitch" -> {
                                BackHandler(onBack = toSettings)
                                KillSwitchScreen(vm, onBack = toSettings)
                            }
                            "autoconnect" -> {
                                BackHandler(onBack = toSettings)
                                AutoConnectScreen(
                                    vm = vm,
                                    onBack = toSettings,
                                    onPickFastest = connectOrSwitch,
                                    onScanAndConnect = { vm.scanFastest(autoConnect = true) { connectNow() } },
                                )
                            }
                            "network" -> {
                                BackHandler(onBack = toSettings)
                                NetworkScreen(vm, onBack = toSettings)
                            }
                            "logs" -> {
                                BackHandler(onBack = toSettings)
                                LogsScreen(onBack = toSettings, onCopy = { copyText(ctx, it); vm.message = "Copied" })
                            }
                            "geoview" -> {
                                BackHandler { screen = "routing" }
                                GeoViewerScreen(vm) { screen = "routing" }
                            }
                            "colors" -> {
                                BackHandler(onBack = toSettings)
                                ColorsScreen(vm, onBack = toSettings)
                            }
                            "native_vpn" -> {
                                BackHandler(onBack = toSettings)
                                NativeVpnScreen(
                                    vm = vm,
                                    onBack = toSettings,
                                    onConnect = connectNativeVpn,
                                    onDisconnect = disconnectNativeVpn,
                                    onOpenSystemVpn = openSystemVpn,
                                    onCopy = { copyText(ctx, it); vm.message = "Copied" },
                                )
                            }
                            else -> HomeHost(
                                vm = vm,
                                connectNow = connectNow,
                                connectOrSwitch = connectOrSwitch,
                                connectNativeVpn = connectNativeVpn,
                                disconnectNativeVpn = disconnectNativeVpn,
                                openSystemVpn = openSystemVpn,
                                openSettings = { screen = "settings" },
                                openSub = { screen = it },
                            )
                        }
                        SnackbarHost(snack, Modifier.align(Alignment.BottomCenter).navigationBarsPadding())
                    }
                }
            }
        }
    }
}

// =================================================================================================
// Home host: owns permissions, dialogs and actions; the active design only draws the screen.
// =================================================================================================

/** The selectable home-screen designs. */
enum class Design(val label: String) {
    V2BOX("V2Box"),
    MAP("World map");

    companion object {
        /** Unknown or removed names (older versions had more designs) fall back to V2Box. */
        fun from(name: String) = entries.firstOrNull { it.name == name } ?: V2BOX
    }
}

internal sealed interface Dlg {
    data object AddManual : Dlg
    data object AddSub : Dlg
    data class DeleteSub(val sub: Subscription) : Dlg
    data class Qr(val title: String, val text: String) : Dlg
}

internal class Group(val key: String, val title: String, val sub: Subscription?, val servers: List<Profile>)

/** Everything a design needs to draw the home screen and trigger actions. */
internal class HomeUi(
    val vm: MainViewModel,
    val status: VpnStatus,
    val traffic: Traffic,
    val exit: ExitInfo?,
    val selected: Profile?,
    val groups: List<Group>,
    val toggle: () -> Unit,
    val connectOrSwitch: (Profile) -> Unit,
    val connectNativeVpn: (NativeVpnProfile) -> Unit,
    val disconnectNativeVpn: () -> Unit,
    val openSystemVpn: () -> Unit,
    val scanFastest: (Boolean) -> Unit,
    val scan: () -> Unit,
    val importClipboard: () -> Unit,
    val showDialog: (Dlg) -> Unit,
    val openSettings: () -> Unit,
    val openSub: (String) -> Unit,
    val share: (String) -> Unit,
    val copy: (String) -> Unit,
)

@Composable
private fun HomeHost(
    vm: MainViewModel,
    connectNow: () -> Unit,
    connectOrSwitch: (Profile) -> Unit,
    connectNativeVpn: (NativeVpnProfile) -> Unit,
    disconnectNativeVpn: () -> Unit,
    openSystemVpn: () -> Unit,
    openSettings: () -> Unit,
    openSub: (String) -> Unit,
) {
    val ctx = LocalContext.current
    val status by VpnState.status.collectAsState()
    val traffic by VpnState.traffic.collectAsState()
    val exit by VpnState.exit.collectAsState()
    var dialog by remember { mutableStateOf<Dlg?>(null) }

    val notifPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {}
    LaunchedEffect(Unit) {
        if (Build.VERSION.SDK_INT >= 33) notifPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
    }

    val scanner = rememberLauncherForActivityResult(ScanContract()) { r ->
        r.contents?.let {
            vm.message = if (vm.addFromText(it) > 0) "Server added" else "No valid server found in this QR code"
        }
    }

    val groups = buildList {
        val manual = vm.serversOf(MANUAL_GROUP)
        if (manual.isNotEmpty()) add(Group(MANUAL_GROUP, "Manual servers", null, manual))
        vm.subscriptions.forEach { add(Group(it.id, it.name, it, vm.serversOf(it.id))) }
    }

    val ui = HomeUi(
        vm = vm,
        status = status,
        traffic = traffic,
        exit = exit,
        selected = vm.profiles.firstOrNull { it.id == vm.selectedId },
        groups = groups,
        toggle = {
            when (status) {
                is VpnStatus.Connected, is VpnStatus.Connecting, is VpnStatus.Blocked -> V2RayVpnService.stop(ctx)
                else -> connectNow()
            }
        },
        connectOrSwitch = connectOrSwitch,
        connectNativeVpn = connectNativeVpn,
        disconnectNativeVpn = disconnectNativeVpn,
        openSystemVpn = openSystemVpn,
        scanFastest = { auto -> vm.scanFastest(auto) { connectNow() } },
        scan = {
            scanner.launch(ScanOptions().setDesiredBarcodeFormats(ScanOptions.QR_CODE)
                .setBeepEnabled(false).setOrientationLocked(false).setPrompt(""))
        },
        importClipboard = {
            val clip = (ctx.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager)
                .primaryClip?.getItemAt(0)?.text?.toString().orEmpty()
            val n = vm.addFromText(clip)
            vm.message = if (n > 0) "$n server(s) added" else "No valid server in the clipboard"
        },
        showDialog = { dialog = it },
        openSettings = openSettings,
        openSub = openSub,
        share = { shareText(ctx, it) },
        copy = { copyText(ctx, it); vm.message = "Copied" },
    )

    when (Design.from(vm.design)) {
        Design.V2BOX -> V2BoxHome(ui)
        Design.MAP -> MapHome(ui)
    }

    when (val d = dialog) {
        null -> {}
        Dlg.AddManual, Dlg.AddSub -> AddDialogView(d == Dlg.AddSub, onDismiss = { dialog = null }) { a, b ->
            if (d == Dlg.AddSub) {
                vm.addSubscription(b, a)
            } else {
                val n = vm.addFromText(a)
                vm.message = if (n > 0) "$n server(s) added" else "This link is not valid"
            }
            dialog = null
        }
        is Dlg.DeleteSub -> AlertDialog(
            onDismissRequest = { dialog = null },
            title = { Text("Delete subscription?") },
            text = { Text("\"${d.sub.name}\" and all of its ${vm.serversOf(d.sub.id).size} servers will be removed.") },
            confirmButton = {
                TextButton(onClick = { vm.deleteSubscription(d.sub); dialog = null }) { Text("Delete") }
            },
            dismissButton = { TextButton(onClick = { dialog = null }) { Text("Cancel") } },
        )
        is Dlg.Qr -> {
            val qrState by produceState<Pair<Boolean, ImageBitmap?>>(false to null, d.text) {
                value = true to withContext(Dispatchers.Default) { qrBitmap(d.text) }
            }
            AlertDialog(
                onDismissRequest = { dialog = null },
                title = { Text(d.title, maxLines = 2, overflow = TextOverflow.Ellipsis) },
                text = {
                    val (ready, bmp) = qrState
                    when {
                        !ready -> Box(Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) {
                            CircularProgressIndicator()
                        }
                        bmp != null -> Image(bmp, "QR code", Modifier.fillMaxWidth())
                        else -> Text("This link is too long for a QR code. Use Share instead.")
                    }
                },
                confirmButton = { TextButton(onClick = { dialog = null }) { Text("Close") } },
                dismissButton = { TextButton(onClick = { shareText(ctx, d.text) }) { Text("Share link") } },
            )
        }
    }
}

@Composable
private fun AddDialogView(isSub: Boolean, onDismiss: () -> Unit, onOk: (String, String) -> Unit) {
    var text by remember { mutableStateOf("") }
    var name by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (isSub) "Add subscription" else "Add server link") },
        text = {
            Column {
                OutlinedTextField(
                    text, { text = it },
                    label = { Text(if (isSub) "Subscription URL" else "vmess:// vless:// trojan:// ss://") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                )
                if (isSub) {
                    Spacer(Modifier.size(8.dp))
                    OutlinedTextField(name, { name = it }, label = { Text("Name (optional)") }, singleLine = true)
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { onOk(text.trim(), name.trim()) }, enabled = text.isNotBlank()) { Text("Add") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

// =================================================================================================
// Menus shared by every design
// =================================================================================================

@Composable
internal fun AddMenuButton(ui: HomeUi, tint: Color = LocalContentColor.current) {
    var open by remember { mutableStateOf(false) }
    Box {
        IconButton(onClick = { open = true }) { Icon(Icons.Default.Add, "Add", tint = tint) }
        DropdownMenu(open, { open = false }) {
            DropdownMenuItem(text = { Text("Import from clipboard") }, onClick = { open = false; ui.importClipboard() })
            DropdownMenuItem(text = { Text("Scan QR code") }, onClick = { open = false; ui.scan() })
            DropdownMenuItem(text = { Text("Add subscription") }, onClick = { open = false; ui.showDialog(Dlg.AddSub) })
            DropdownMenuItem(text = { Text("Paste link manually") }, onClick = { open = false; ui.showDialog(Dlg.AddManual) })
        }
    }
}

@Composable
internal fun SettingsButton(ui: HomeUi, tint: Color = LocalContentColor.current) {
    IconButton(onClick = ui.openSettings) { Icon(Icons.Default.Settings, "Settings", tint = tint) }
}

@Composable
internal fun DesignMenuButton(ui: HomeUi, tint: Color = LocalContentColor.current) {
    var open by remember { mutableStateOf(false) }
    Box {
        IconButton(onClick = { open = true }) { Icon(Icons.Default.Palette, "Design", tint = tint) }
        DropdownMenu(open, { open = false }) {
            Design.entries.forEach { d ->
                DropdownMenuItem(
                    text = { Text(d.label + if (ui.vm.design == d.name) "  (current)" else "") },
                    onClick = { open = false; ui.vm.chooseDesign(d) },
                )
            }
            DropdownMenuItem(text = { Text("Customize colors…") }, onClick = { open = false; ui.openSub("colors") })
        }
    }
}

@Composable
internal fun GroupMenuButton(ui: HomeUi, g: Group, tint: Color = LocalContentColor.current) {
    val vm = ui.vm
    var open by remember { mutableStateOf(false) }
    Box {
        IconButton(onClick = { open = true }) { Icon(Icons.Default.MoreVert, "More", tint = tint) }
        DropdownMenu(open, { open = false }) {
            g.sub?.let { sub ->
                DropdownMenuItem(text = { Text("Update subscription") }, onClick = { open = false; vm.updateSubscription(sub) })
            }
            DropdownMenuItem(text = { Text("Test servers") }, onClick = { open = false; vm.pingGroupAsync(g.key) })
            g.sub?.let { sub ->
                DropdownMenuItem(text = { Text("Share subscription link") }, onClick = { open = false; ui.share(sub.url) })
                DropdownMenuItem(text = { Text("Show subscription QR code") }, onClick = { open = false; ui.showDialog(Dlg.Qr(sub.name, sub.url)) })
                DropdownMenuItem(text = { Text("Copy subscription link") }, onClick = { open = false; ui.copy(sub.url) })
            }
            DropdownMenuItem(text = { Text("Share all servers") }, onClick = { open = false; ui.share(vm.linksOf(g.key).joinToString("\n")) })
            DropdownMenuItem(text = { Text("Copy all servers") }, onClick = { open = false; ui.copy(vm.linksOf(g.key).joinToString("\n")) })
            DropdownMenuItem(text = { Text("Remove offline servers") }, onClick = {
                open = false
                val n = vm.deleteDead(g.key)
                vm.message = if (n > 0) "Removed $n offline server(s)" else "No offline servers (run a test first)"
            })
            g.sub?.let { sub ->
                DropdownMenuItem(
                    text = { Text("Delete subscription", color = MaterialTheme.colorScheme.error) },
                    onClick = { open = false; ui.showDialog(Dlg.DeleteSub(sub)) },
                )
            }
        }
    }
}

@Composable
internal fun ServerMenuButton(ui: HomeUi, p: Profile, tint: Color = LocalContentColor.current) {
    var open by remember { mutableStateOf(false) }
    Box {
        IconButton(onClick = { open = true }) { Icon(Icons.Default.MoreVert, "More", tint = tint) }
        DropdownMenu(open, { open = false }) {
            DropdownMenuItem(text = { Text("Test server") }, onClick = { open = false; ui.vm.pingOne(p) })
            DropdownMenuItem(text = { Text("Share link") }, onClick = { open = false; ui.share(p.link) })
            DropdownMenuItem(text = { Text("Show QR code") }, onClick = { open = false; ui.showDialog(Dlg.Qr(p.name, p.link)) })
            DropdownMenuItem(text = { Text("Copy link") }, onClick = { open = false; ui.copy(p.link) })
            DropdownMenuItem(
                text = { Text("Delete server", color = MaterialTheme.colorScheme.error) },
                onClick = { open = false; ui.vm.delete(p) },
            )
        }
    }
}

/** Selects a server; when already connected, switches seamlessly inside the active tunnel. */
internal fun HomeUi.pick(p: Profile) {
    if (status is VpnStatus.Connected || status is VpnStatus.Blocked) {
        connectOrSwitch(p)
    } else {
        vm.select(p.id)
    }
}

// =================================================================================================
// Per-app selection
// =================================================================================================

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AppsScreen(vm: MainViewModel, onBack: () -> Unit) {
    LaunchedEffect(Unit) { vm.loadApps() }
    var query by remember { mutableStateOf("") }
    var showSystem by remember { mutableStateOf(false) }
    val active = vm.splitMode != SplitMode.ALL
    val shown = vm.apps.filter {
        (showSystem || !it.isSystem || it.pkg in vm.splitPackages) &&
            (query.isBlank() || it.label.contains(query, true) || it.pkg.contains(query, true))
    }

    Scaffold(
        containerColor = Color.Transparent,
        topBar = {
            TopAppBar(
                title = { Text("App selection") },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent),
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") } },
                actions = { if (active) TextButton(onClick = vm::clearPackages) { Text("Clear") } },
            )
        },
    ) { pad ->
        Column(Modifier.padding(pad)) {
            Column(Modifier.padding(horizontal = 16.dp)) {
                ModeOption(vm, SplitMode.ALL, "All apps", "All device traffic goes through the VPN")
                ModeOption(vm, SplitMode.ONLY_SELECTED, "Only selected apps", "Only the checked apps use the VPN")
                ModeOption(vm, SplitMode.EXCEPT_SELECTED, "All apps except selected", "Checked apps connect directly, without the VPN")
                Text("Changes apply the next time you connect.", style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            if (active) {
                Row(Modifier.padding(horizontal = 16.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(query, { query = it }, Modifier.weight(1f), singleLine = true,
                        label = { Text("Search") })
                    Spacer(Modifier.size(8.dp))
                    FilterChip(showSystem, { showSystem = !showSystem }, label = { Text("System") })
                }
                LazyColumn(Modifier.fillMaxSize()) {
                    items(shown, key = { it.pkg }) { a ->
                        val checked = a.pkg in vm.splitPackages
                        Row(
                            Modifier.fillMaxWidth().clickable { vm.togglePackage(a.pkg) }.padding(horizontal = 16.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            AppIcon(a.pkg)
                            Spacer(Modifier.size(12.dp))
                            Column(Modifier.weight(1f)) {
                                Text(a.label, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(a.pkg, style = MaterialTheme.typography.labelSmall, maxLines = 1,
                                    overflow = TextOverflow.Ellipsis, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            Checkbox(checked, { vm.togglePackage(a.pkg) })
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ModeOption(vm: MainViewModel, mode: SplitMode, title: String, subtitle: String) {
    Row(Modifier.fillMaxWidth().clickable { vm.chooseSplitMode(mode) }.padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically) {
        RadioButton(vm.splitMode == mode, { vm.chooseSplitMode(mode) })
        Column {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun AppIcon(pkg: String) {
    val pm = LocalContext.current.packageManager
    val bmp by produceState<ImageBitmap?>(null, pkg) {
        value = withContext(Dispatchers.IO) {
            runCatching { pm.getApplicationIcon(pkg).toBitmap(96, 96).asImageBitmap() }.getOrNull()
        }
    }
    Box(Modifier.size(40.dp)) {
        bmp?.let { Image(it, null, Modifier.fillMaxSize()) }
    }
}

// =================================================================================================
// Helpers
// =================================================================================================

internal fun formatBytes(b: Long): String = when {
    b < 1024 -> "$b B"
    b < 1024 * 1024 -> "%.1f KB".format(b / 1024.0)
    b < 1024L * 1024 * 1024 -> "%.1f MB".format(b / (1024.0 * 1024))
    else -> "%.2f GB".format(b / (1024.0 * 1024 * 1024))
}

/** Country code -> flag emoji (regional indicator pair). */
internal fun flag(code: String): String {
    if (code.length != 2 || !code.all { it.isLetter() }) return "🌐"
    return code.uppercase().map { String(Character.toChars(0x1F1E6 + (it - 'A'))) }.joinToString("")
}

internal fun pingLabel(ping: Int?): String = when {
    ping == null -> "Test"
    ping < 0 -> "Offline"
    else -> "$ping ms"
}

private fun shareText(ctx: Context, text: String) {
    val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text)
    ctx.startActivity(Intent.createChooser(send, null).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
}

private fun copyText(ctx: Context, text: String) {
    (ctx.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager)
        .setPrimaryClip(ClipData.newPlainText("MY BOX", text))
}

private fun qrBitmap(text: String): ImageBitmap? = runCatching {
    val size = 720
    val m = QRCodeWriter().encode(text, BarcodeFormat.QR_CODE, size, size)
    val pixels = IntArray(size * size)
    for (y in 0 until size) {
        val row = y * size
        for (x in 0 until size) {
            pixels[row + x] = if (m.get(x, y)) AColor.BLACK else AColor.WHITE
        }
    }
    Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888).apply {
        setPixels(pixels, 0, size, 0, 0, size, size)
    }.asImageBitmap()
}.getOrNull()
