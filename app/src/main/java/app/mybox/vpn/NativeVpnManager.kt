package app.mybox.vpn

import android.content.Context
import android.content.Intent
import android.net.Ikev2VpnProfile
import android.net.VpnManager
import android.os.Build
import androidx.annotation.RequiresApi
import app.mybox.core.AppLog
import app.mybox.data.NativeVpnProfile
import app.mybox.data.NativeVpnType
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

sealed interface NativeVpnStatus {
    data object Disconnected : NativeVpnStatus
    data class Connecting(val name: String) : NativeVpnStatus
    data class Connected(val name: String) : NativeVpnStatus
    data class Error(val message: String) : NativeVpnStatus
}

object NativeVpnManager {
    private val _status = MutableStateFlow<NativeVpnStatus>(NativeVpnStatus.Disconnected)
    val status: StateFlow<NativeVpnStatus> = _status.asStateFlow()

    var pendingProfile: NativeVpnProfile? = null

    fun prepare(ctx: Context, profile: NativeVpnProfile): Result<Intent?> {
        if (profile.type == NativeVpnType.L2TP) {
            return Result.failure(IllegalStateException("L2TP is managed via Android VPN Settings"))
        }
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) {
            return Result.failure(IllegalStateException("IKEv2/IPsec requires Android 11 or newer"))
        }
        return runCatching {
            prepareApi30(ctx, profile)
        }.onFailure { err ->
            AppLog.add("NativeVPN", "Native VPN prepare failed: ${err.message}")
            _status.value = NativeVpnStatus.Error(err.message ?: "Prepare failed")
        }
    }

    @RequiresApi(Build.VERSION_CODES.R)
    private fun prepareApi30(ctx: Context, profile: NativeVpnProfile): Intent? {
        val server = profile.server.trim()
        require(server.isNotEmpty()) { "Server address is required" }
        val identity = profile.identity.ifBlank { profile.username.ifBlank { server } }
        val builder = Ikev2VpnProfile.Builder(server, identity)
        when (profile.type) {
            NativeVpnType.IKEV2 -> {
                if (profile.username.isNotBlank()) {
                    builder.setAuthUsernamePassword(profile.username, profile.password, null)
                } else if (profile.presharedKey.isNotBlank()) {
                    builder.setAuthPsk(profile.presharedKey.toByteArray(Charsets.UTF_8))
                } else {
                    error("Username/password or pre-shared key is required for IKEv2")
                }
            }
            NativeVpnType.IPSEC -> {
                require(profile.presharedKey.isNotBlank()) { "Pre-shared key is required for IPsec" }
                builder.setAuthPsk(profile.presharedKey.toByteArray(Charsets.UTF_8))
            }
            NativeVpnType.L2TP -> error("L2TP is managed via Android VPN Settings")
        }
        builder.setMaxMtu(profile.mtu.coerceIn(1280, 1500))
        val vpnManager = ctx.getSystemService(VpnManager::class.java)
            ?: error("System VpnManager unavailable")
        _status.value = NativeVpnStatus.Connecting(profile.name)
        return vpnManager.provisionVpnProfile(builder.build())
    }

    fun startProvisioned(ctx: Context, profile: NativeVpnProfile) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) {
            _status.value = NativeVpnStatus.Error("IKEv2/IPsec requires Android 11 or newer")
            return
        }
        runCatching {
            val st = VpnState.status.value
            if (st is VpnStatus.Connected || st is VpnStatus.Connecting || st is VpnStatus.Blocked) {
                V2RayVpnService.stop(ctx)
            }
            startApi30(ctx, profile)
        }.onFailure { err ->
            AppLog.add("NativeVPN", "Native VPN start failed: ${err.message}")
            _status.value = NativeVpnStatus.Error(err.message ?: "Start failed")
        }
    }

    @RequiresApi(Build.VERSION_CODES.R)
    private fun startApi30(ctx: Context, profile: NativeVpnProfile) {
        val vpnManager = ctx.getSystemService(VpnManager::class.java)
            ?: error("System VpnManager unavailable")
        vpnManager.startProvisionedVpnProfile()
        AppLog.add("NativeVPN", "Native VPN (${profile.type.label}) connected: ${profile.name}")
        _status.value = NativeVpnStatus.Connected(profile.name)
    }

    fun disconnect(ctx: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            runCatching {
                val vpnManager = ctx.getSystemService(VpnManager::class.java)
                vpnManager?.stopProvisionedVpnProfile()
            }
        }
        AppLog.add("NativeVPN", "Native VPN disconnected")
        _status.value = NativeVpnStatus.Disconnected
    }
}
