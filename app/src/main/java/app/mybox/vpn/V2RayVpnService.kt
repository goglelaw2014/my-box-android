package app.mybox.vpn

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.net.VpnService
import android.os.Build
import android.os.ParcelFileDescriptor
import app.mybox.core.AppLog
import app.mybox.core.ConfigBuilder
import app.mybox.core.GeoFiles
import app.mybox.core.LinkParser
import app.mybox.core.ParsedLink
import app.mybox.data.SplitMode
import app.mybox.data.Store
import app.mybox.ui.MainActivity
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import libv2ray.CoreCallbackHandler
import libv2ray.CoreController
import libv2ray.Libv2ray
import org.json.JSONObject
import java.net.ServerSocket
import java.security.SecureRandom

sealed interface VpnStatus {
    data object Disconnected : VpnStatus
    data object Connecting : VpnStatus
    data object Connected : VpnStatus
    data class Error(val message: String) : VpnStatus

    /** Kill switch is holding the tunnel: all traffic is dropped until the proxy core is back. */
    data class Blocked(val reason: String) : VpnStatus
}

/** Live traffic: speeds in bytes/second and totals in bytes since the connection started. */
data class Traffic(val upBps: Long = 0, val downBps: Long = 0, val upTotal: Long = 0, val downTotal: Long = 0)

/** Hotspot sharing result for the current connection ([active] false = it was requested but could not start). */
data class SharingStatus(val active: Boolean, val message: String)

/** Where the traffic exits to the internet, as seen from outside. */
data class ExitInfo(val ip: String, val country: String, val countryCode: String)

object VpnState {
    private val _status = MutableStateFlow<VpnStatus>(VpnStatus.Disconnected)
    val status: StateFlow<VpnStatus> = _status
    private val _traffic = MutableStateFlow(Traffic())
    val traffic: StateFlow<Traffic> = _traffic
    private val _exit = MutableStateFlow<ExitInfo?>(null)
    val exit: StateFlow<ExitInfo?> = _exit
    private val _sharing = MutableStateFlow<SharingStatus?>(null)
    val sharing: StateFlow<SharingStatus?> = _sharing

    internal fun set(s: VpnStatus) {
        _status.value = s
        if (s !is VpnStatus.Connected) {
            _traffic.value = Traffic()
            _exit.value = null
            _sharing.value = null
        }
    }
    internal fun setSharing(s: SharingStatus?) { _sharing.value = s }
    internal fun setTraffic(t: Traffic) { _traffic.value = t }
    internal fun setExit(e: ExitInfo?) { _exit.value = e }
}

class V2RayVpnService : VpnService() {
    /** Everything needed to (re)start the proxy core inside an already established tunnel. */
    private class Plan(
        val parsed: ParsedLink,
        val routing: ConfigBuilder.Routing,
        val socksPort: Int,
        val socksUser: String,
        val socksPass: String,
        val lan: ConfigBuilder.Lan?,
        val dns: ConfigBuilder.DnsConfig,
        val fragment: ConfigBuilder.FragmentConfig,
    )

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    @Volatile private var job: Job? = null
    @Volatile private var watchdog: Job? = null
    @Volatile private var coreJobs = emptyList<Job>()
    @Volatile private var tun: ParcelFileDescriptor? = null
    @Volatile private var controller: CoreController? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val store = Store(this)
        if (intent?.action == ACTION_STOP) {
            store.wantConnected = false
            AppLog.add("VPN", "Disconnecting by user request")
            stopVpn()
            return START_NOT_STICKY
        }
        if (intent?.action == ACTION_SWITCH && tun != null) {
            store.wantConnected = true
            startForegroundCompat("Switching server…")
            job?.cancel()
            watchdog?.cancel()
            watchdog = null
            VpnState.set(VpnStatus.Connecting)
            job = scope.launch { switchCore() }
            return if (store.killSwitch) START_STICKY else START_NOT_STICKY
        }
        // intent == null: the system restarted us after killing the service.
        // SERVICE_INTERFACE: the system started us because "Always-on VPN" is enabled.
        val restart = intent == null
        val alwaysOn = intent?.action == SERVICE_INTERFACE
        if (restart && !store.wantConnected) {
            stopSelf()
            return START_NOT_STICKY
        }
        if (alwaysOn && store.selectedId == null) {
            stopSelf()
            return START_NOT_STICKY
        }
        store.wantConnected = true
        startForegroundCompat("VPN is active")
        // startVpn() returns once the tunnel is up, so "job is not active" alone does not mean "idle":
        // a second start (Always-on VPN, sticky restart) must not build a second tunnel.
        if (job?.isActive != true && tun == null && controller == null) {
            VpnState.set(VpnStatus.Connecting)
            job = scope.launch { startVpn() }
        }
        return if (store.killSwitch) START_STICKY else START_NOT_STICKY
    }

    private suspend fun startVpn() {
        val store = Store(this)
        try {
            val profile = store.profiles.firstOrNull { it.id == store.selectedId }
                ?: error("No server selected")
            val parsed = LinkParser.parse(profile.link) ?: error("This server link could not be read")

            val builder = Builder()
                .setSession(profile.name)
                .setMtu(1500)
                .addAddress("10.10.14.1", 30)
                .addAddress("fd00:10:10::1", 126)
                .addRoute("0.0.0.0", 0)
                .addRoute("::", 0)
                .addDnsServer("1.1.1.1")
                .addDnsServer("8.8.8.8")
            applyAppFilter(builder, store.splitMode, store.splitPackages)

            val pfd = builder.establish() ?: error("VPN permission was not granted")
            if (!currentCoroutineContext().isActive || !store.wantConnected) {
                runCatching { pfd.close() }
                return
            }
            tun = pfd

            val plan = Plan(
                parsed = parsed,
                routing = ConfigBuilder.Routing(
                    bypassIran = store.bypassIran,
                    direct = ConfigBuilder.parseRules(store.directRules),
                    proxy = ConfigBuilder.parseRules(store.proxyRules),
                ),
                socksPort = ServerSocket(0).use { it.localPort },
                // The local SOCKS door is protected by a fresh random login on every connection,
                // so other apps on this phone cannot use it.
                socksUser = secret(),
                socksPass = secret(),
                lan = lanOptions(store),
                dns = ConfigBuilder.DnsConfig(store.useDoh, store.customDns),
                fragment = ConfigBuilder.FragmentConfig(
                    store.fragmentEnabled, store.fragmentPackets, store.fragmentLength, store.fragmentInterval,
                ),
            )
            if (!currentCoroutineContext().isActive || !store.wantConnected) {
                teardown(cancelStartJob = false)
                return
            }
            try {
                AppLog.add("VPN", "Starting core for ${profile.name}")
                startCore(plan, pfd)
                VpnState.set(VpnStatus.Connected)
                AppLog.add("VPN", "Connected to ${profile.name}")
            } catch (t: Throwable) {
                if (t is CancellationException) throw t
                AppLog.add("VPN", "Core start failed: ${t.message}")
                // The tunnel exists but the core failed. With the kill switch the tunnel stays up
                // (dropping everything) and the watchdog keeps retrying; without it, give up.
                if (!store.killSwitch) throw t
                VpnState.set(VpnStatus.Blocked(t.message ?: "Starting the proxy failed"))
                updateNotification("Kill switch active - traffic is blocked")
            }
            watchdog = scope.launch { watch(plan) }
        } catch (t: Throwable) {
            if (t is CancellationException) {
                teardown(cancelStartJob = false)
                throw t
            }
            AppLog.add("VPN", "Start error: ${t.message ?: t.javaClass.simpleName}")
            VpnState.set(VpnStatus.Error(t.message ?: t.javaClass.simpleName))
            store.wantConnected = false
            teardown(cancelStartJob = false)
            stopForegroundCompat()
            stopSelf()
        }
    }

    /** Switches to the newly selected profile inside the already established TUN interface. */
    private suspend fun switchCore() {
        val store = Store(this)
        val pfd = tun
        if (pfd == null) {
            startVpn()
            return
        }
        try {
            val profile = store.profiles.firstOrNull { it.id == store.selectedId }
                ?: error("No server selected")
            val parsed = LinkParser.parse(profile.link) ?: error("This server link could not be read")
            AppLog.add("VPN", "Switching core to ${profile.name}")
            coreJobs.forEach { it.cancel() }
            coreJobs = emptyList()
            val oldCtl = controller
            controller = null
            runCatching { oldCtl?.stopLoop() }

            val plan = Plan(
                parsed = parsed,
                routing = ConfigBuilder.Routing(
                    bypassIran = store.bypassIran,
                    direct = ConfigBuilder.parseRules(store.directRules),
                    proxy = ConfigBuilder.parseRules(store.proxyRules),
                ),
                socksPort = ServerSocket(0).use { it.localPort },
                socksUser = secret(),
                socksPass = secret(),
                lan = lanOptions(store),
                dns = ConfigBuilder.DnsConfig(store.useDoh, store.customDns),
                fragment = ConfigBuilder.FragmentConfig(
                    store.fragmentEnabled, store.fragmentPackets, store.fragmentLength, store.fragmentInterval,
                ),
            )
            if (!currentCoroutineContext().isActive || !store.wantConnected) {
                teardown(cancelStartJob = false)
                return
            }
            try {
                startCore(plan, pfd)
                VpnState.set(VpnStatus.Connected)
                updateNotification(if (plan.lan != null) "VPN is active - hotspot sharing is on" else "VPN is active")
                AppLog.add("VPN", "Switched to ${profile.name}")
            } catch (t: Throwable) {
                if (t is CancellationException) throw t
                AppLog.add("VPN", "Switch failed: ${t.message}")
                if (!store.killSwitch) throw t
                VpnState.set(VpnStatus.Blocked(t.message ?: "Starting the proxy failed"))
                updateNotification("Kill switch active - traffic is blocked")
            }
            watchdog = scope.launch { watch(plan) }
        } catch (t: Throwable) {
            if (t is CancellationException) {
                teardown(cancelStartJob = false)
                throw t
            }
            AppLog.add("VPN", "Switch error: ${t.message ?: t.javaClass.simpleName}")
            VpnState.set(VpnStatus.Error(t.message ?: t.javaClass.simpleName))
            store.wantConnected = false
            teardown(cancelStartJob = false)
            stopForegroundCompat()
            stopSelf()
        }
    }

    /** Creates a fresh core inside the existing tunnel and starts the per-connection monitors. */
    private fun startCore(plan: Plan, pfd: ParcelFileDescriptor) {
        coreJobs.forEach { it.cancel() }
        coreJobs = emptyList()
        GeoFiles.ensure(this)
        Libv2ray.initCoreEnv(filesDir.absolutePath, "")
        val ctl = Libv2ray.newCoreController(object : CoreCallbackHandler {
            override fun startup(): Long = 0
            override fun shutdown(): Long = 0
            override fun onEmitStatus(p0: Long, p1: String?): Long {
                if (!p1.isNullOrBlank()) AppLog.add("Xray", p1)
                return 0
            }
        })
        controller = ctl
        ctl.startLoop(
            ConfigBuilder.vpnConfig(
                plan.parsed, plan.socksPort, plan.socksUser, plan.socksPass,
                plan.routing, plan.lan, plan.dns, plan.fragment,
            ),
            pfd.fd,
        )
        if (plan.lan != null) {
            VpnState.setSharing(SharingStatus(true,
                "Sharing on port ${ConfigBuilder.LAN_HTTP_PORT} (HTTP) and ${ConfigBuilder.LAN_SOCKS_PORT} (SOCKS5)"))
            updateNotification("VPN is active - hotspot sharing is on")
        }
        coreJobs = listOf(
            scope.launch { trafficLoop(ctl) },
            scope.launch { exitInfoLoop(plan.socksPort, plan.socksUser, plan.socksPass) },
        )
    }

    /**
     * Checks every two seconds that the core is still running. If it died:
     *  - kill switch on: keep the tunnel (all traffic is dropped) and restart the core with back-off;
     *  - kill switch off: disconnect, as before.
     */
    private suspend fun watch(plan: Plan) {
        var failures = 0
        while (scope.isActive) {
            delay(2000)
            val ctl = controller
            val alive = ctl != null && runCatching { ctl.isRunning }.getOrDefault(false)
            if (alive) {
                failures = 0
                continue
            }
            val store = Store(this)
            val pfd = tun ?: return
            if (!store.killSwitch) {
                if (VpnState.status.value is VpnStatus.Connected || VpnState.status.value is VpnStatus.Blocked) {
                    VpnState.set(VpnStatus.Error("The connection to the proxy core was lost"))
                    store.wantConnected = false
                    teardown()
                    stopForegroundCompat()
                    stopSelf()
                }
                return
            }
            if (VpnState.status.value !is VpnStatus.Blocked) {
                VpnState.set(VpnStatus.Blocked("Connection lost - reconnecting…"))
                updateNotification("Kill switch active - traffic is blocked")
            }
            runCatching { controller?.stopLoop() }
            try {
                startCore(plan, pfd)
                VpnState.set(VpnStatus.Connected)
                updateNotification(if (plan.lan != null) "VPN is active - hotspot sharing is on" else "VPN is active")
                failures = 0
            } catch (t: Throwable) {
                failures++
                VpnState.set(VpnStatus.Blocked(t.message ?: "Reconnecting failed"))
                delay(minOf(30_000L, 2000L * failures))
            }
        }
    }

    /**
     * Hotspot sharing is optional. If it is on but one of the two ports is already used by another
     * app, sharing is skipped (the VPN itself must still connect) and the reason is shown in the app.
     */
    private suspend fun lanOptions(store: Store): ConfigBuilder.Lan? {
        if (!store.hotspotSharing) return null
        // A previous connection of this app may still be closing its listeners, so give the ports a
        // moment before deciding that somebody else uses them.
        fun busyPort(): Int? = listOf(ConfigBuilder.LAN_HTTP_PORT, ConfigBuilder.LAN_SOCKS_PORT).firstOrNull { port ->
            runCatching { ServerSocket(port).use { } }.isFailure
        }
        var busy = busyPort()
        var tries = 0
        while (busy != null && tries < 8) {
            delay(300)
            busy = busyPort()
            tries++
        }
        if (busy != null) {
            VpnState.setSharing(
                SharingStatus(false, "Port $busy is in use (another app, or a connection that is still closing), so hotspot sharing is off"),
            )
            return null
        }
        val useLogin = store.hotspotAuth && store.hotspotUser.isNotEmpty() && store.hotspotPass.isNotEmpty()
        return if (useLogin) ConfigBuilder.Lan(store.hotspotUser, store.hotspotPass) else ConfigBuilder.Lan(null, null)
    }

    private fun secret(): String {
        val rnd = SecureRandom()
        return ByteArray(16).also { rnd.nextBytes(it) }.joinToString("") { "%02x".format(it) }
    }

    /** Polls Xray's outbound counters (they reset on every read) once per second. */
    private suspend fun trafficLoop(ctl: CoreController) {
        var upTotal = 0L
        var downTotal = 0L
        while (scope.isActive && controller === ctl) {
            delay(1000)
            var up = 0L
            var down = 0L
            val raw = runCatching { ctl.queryAllOutboundTrafficStats() }.getOrDefault("")
            for (entry in raw.split(';')) {
                val p = entry.split(',')
                if (p.size < 3 || p[0] != "proxy") continue
                val v = p[2].trim().toLongOrNull() ?: continue
                if (p[1].startsWith("up")) up += v else if (p[1].startsWith("down")) down += v
            }
            upTotal += up
            downTotal += down
            VpnState.setTraffic(Traffic(up, down, upTotal, downTotal))
        }
    }

    /** Asks a geo-IP service through the local SOCKS inbound, so the answer is the proxy's IP. */
    private suspend fun exitInfoLoop(socksPort: Int, user: String, pass: String) {
        repeat(5) {
            delay(1500)
            val info = runCatching {
                val j = JSONObject(SocksHttp.get(socksPort, user, pass, "ipwho.is", true, "/"))
                if (!j.optBoolean("success", true)) error("lookup failed")
                ExitInfo(j.getString("ip"), j.optString("country"), j.optString("country_code"))
            }.recoverCatching {
                // Fallback service (plain HTTP; the answer is only a public IP and a country).
                val j = JSONObject(SocksHttp.get(
                    socksPort, user, pass, "ip-api.com", false, "/json?fields=status,country,countryCode,query"))
                if (j.optString("status") != "success") error("lookup failed")
                ExitInfo(j.getString("query"), j.optString("country"), j.optString("countryCode"))
            }.getOrNull()
            if (info != null) {
                VpnState.setExit(info)
                return
            }
        }
    }

    /**
     * The per-app feature. Android routes only the allowed apps (or all but the disallowed ones)
     * into the tunnel; everything else keeps using the normal network.
     * This app is always kept outside the tunnel so Xray's own sockets don't loop back into it.
     */
    private fun applyAppFilter(b: Builder, mode: SplitMode, selected: Set<String>) {
        val own = packageName
        val pkgs = selected - own
        when (mode) {
            SplitMode.ALL -> b.addDisallowedApplication(own)
            SplitMode.EXCEPT_SELECTED -> {
                b.addDisallowedApplication(own)
                pkgs.forEach { runCatching { b.addDisallowedApplication(it) } }
            }
            SplitMode.ONLY_SELECTED -> {
                val added = pkgs.count { pkg ->
                    try { b.addAllowedApplication(pkg); true }
                    catch (_: PackageManager.NameNotFoundException) { false }
                }
                // With no allowed apps Android would tunnel everything, which is the opposite of
                // what the user asked for.
                if (added == 0) error("\"Only selected apps\" mode needs at least one app selected")
            }
        }
    }

    private fun stopVpn() {
        teardown()
        VpnState.set(VpnStatus.Disconnected)
        stopForegroundCompat()
        stopSelf()
    }

    private fun teardown(cancelStartJob: Boolean = true) {
        if (cancelStartJob) {
            job?.cancel()
            job = null
        }
        watchdog?.cancel()
        watchdog = null
        coreJobs.forEach { it.cancel() }
        coreJobs = emptyList()
        val ctl = controller
        controller = null
        runCatching { ctl?.stopLoop() }
        runCatching { tun?.close() }
        tun = null
    }

    /** Another VPN took over or the user switched this one off in system settings. */
    override fun onRevoke() {
        Store(this).wantConnected = false
        stopVpn()
    }

    override fun onDestroy() {
        teardown()
        scope.cancel()
        val s = VpnState.status.value
        if (s !is VpnStatus.Error) VpnState.set(VpnStatus.Disconnected)
        super.onDestroy()
    }

    // ---- notification ------------------------------------------------------------------------

    private fun buildNotification(text: String): Notification {
        val nm = getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL, "VPN", NotificationManager.IMPORTANCE_LOW))
        val open = PendingIntent.getActivity(
            this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
        val stop = PendingIntent.getService(
            this, 1, Intent(this, V2RayVpnService::class.java).setAction(ACTION_STOP),
            PendingIntent.FLAG_IMMUTABLE)
        return Notification.Builder(this, CHANNEL)
            .setSmallIcon(android.R.drawable.ic_lock_lock)
            .setContentTitle("MY BOX")
            .setContentText(text)
            .setContentIntent(open)
            .addAction(Notification.Action.Builder(null, "Disconnect", stop).build())
            .setOngoing(true)
            .build()
    }

    private fun startForegroundCompat(text: String) {
        val n = buildNotification(text)
        if (Build.VERSION.SDK_INT >= 34) {
            startForeground(1, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
        } else {
            startForeground(1, n)
        }
    }

    private fun updateNotification(text: String) {
        getSystemService(NotificationManager::class.java).notify(1, buildNotification(text))
    }

    @Suppress("DEPRECATION")
    private fun stopForegroundCompat() = stopForeground(true)

    companion object {
        const val ACTION_STOP = "app.mybox.STOP"
        const val ACTION_SWITCH = "app.mybox.SWITCH"
        private const val CHANNEL = "vpn"

        fun start(ctx: android.content.Context) {
            ctx.startForegroundService(Intent(ctx, V2RayVpnService::class.java))
        }

        fun switchServer(ctx: android.content.Context) {
            ctx.startForegroundService(Intent(ctx, V2RayVpnService::class.java).setAction(ACTION_SWITCH))
        }

        fun stop(ctx: android.content.Context) {
            ctx.startService(Intent(ctx, V2RayVpnService::class.java).setAction(ACTION_STOP))
        }
    }
}
