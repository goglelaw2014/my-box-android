package app.mybox.vpn

import android.app.PendingIntent
import android.content.Intent
import android.net.VpnService
import android.os.Build
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import app.mybox.data.Store
import app.mybox.ui.MainActivity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/** Android Quick Settings tile for one-tap VPN toggle from the notification shade. */
class VpnTileService : TileService() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var watchJob: Job? = null

    override fun onStartListening() {
        watchJob?.cancel()
        watchJob = scope.launch {
            VpnState.status.collect { syncTile(it) }
        }
    }

    override fun onStopListening() {
        watchJob?.cancel()
        watchJob = null
    }

    override fun onClick() {
        val status = VpnState.status.value
        val active = status is VpnStatus.Connected || status is VpnStatus.Connecting || status is VpnStatus.Blocked
        if (active) {
            V2RayVpnService.stop(this)
            return
        }
        val prepared = VpnService.prepare(this) == null
        val hasServer = Store(this).selectedId != null
        if (prepared && hasServer) {
            V2RayVpnService.start(this)
        } else {
            val intent = Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            if (Build.VERSION.SDK_INT >= 34) {
                val pi = PendingIntent.getActivity(this, 0, intent, PendingIntent.FLAG_IMMUTABLE)
                startActivityAndCollapse(pi)
            } else {
                @Suppress("DEPRECATION")
                startActivityAndCollapse(intent)
            }
        }
    }

    private fun syncTile(status: VpnStatus) {
        val tile = qsTile ?: return
        tile.state = when (status) {
            is VpnStatus.Connected, is VpnStatus.Connecting, is VpnStatus.Blocked -> Tile.STATE_ACTIVE
            else -> Tile.STATE_INACTIVE
        }
        if (Build.VERSION.SDK_INT >= 29) {
            tile.subtitle = when (status) {
                VpnStatus.Connected -> "Connected"
                VpnStatus.Connecting -> "Connecting…"
                is VpnStatus.Blocked -> "Blocked"
                is VpnStatus.Error -> "Error"
                VpnStatus.Disconnected -> "Disconnected"
            }
        }
        tile.updateTile()
    }
}
