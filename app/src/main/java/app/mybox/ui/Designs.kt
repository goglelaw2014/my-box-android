package app.mybox.ui

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.PowerSettingsNew
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.mybox.R
import app.mybox.core.LinkParser
import app.mybox.data.Profile
import app.mybox.data.SplitMode
import app.mybox.vpn.VpnStatus
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

// =================================================================================================
// Shared bits for the custom designs
// =================================================================================================

private fun statusText(s: VpnStatus) = when (s) {
    VpnStatus.Connected -> "Connected"
    VpnStatus.Connecting -> "Connecting…"
    is VpnStatus.Blocked -> "Blocked by kill switch"
    is VpnStatus.Error -> "Disconnected (error)"
    VpnStatus.Disconnected -> "Disconnected"
}

/** Remaining data and time of a subscription, as shown under its name. [low] turns the text red. */
internal class SubUsage(val text: String, val low: Boolean)

internal fun subUsage(sub: app.mybox.data.Subscription): SubUsage? {
    val parts = mutableListOf<String>()
    var low = false
    if (sub.totalBytes > 0 && sub.usedBytes >= 0) {
        val left = (sub.totalBytes - sub.usedBytes).coerceAtLeast(0)
        parts += "${formatBytes(left)} left of ${formatBytes(sub.totalBytes)}"
        if (left < sub.totalBytes / 10) low = true
    } else if (sub.totalBytes == 0L) {
        parts += "Unlimited data"
    }
    if (sub.expireAt > 0) {
        val secs = sub.expireAt - System.currentTimeMillis() / 1000
        if (secs <= 0) {
            parts += "Expired"
            low = true
        } else {
            val days = secs / 86_400
            parts += if (days >= 1) "$days day${if (days == 1L) "" else "s"} left" else "${maxOf(1, secs / 3600)} h left"
            if (days < 3) low = true
        }
    } else if (sub.expireAt == 0L) {
        parts += "No expiry"
    }
    return if (parts.isEmpty()) null else SubUsage(parts.joinToString(" - "), low)
}

private fun protoOf(p: Profile) =
    LinkParser.SCHEMES.firstOrNull { p.link.startsWith(it, true) }?.removeSuffix("://")?.uppercase().orEmpty()

private fun groupKeyOf(p: Profile?) = p?.let { it.subscriptionId ?: MANUAL_GROUP }

// =================================================================================================
// WORLD MAP - dotted map with a pin on the exit country and a server sheet below
// =================================================================================================

private val MBg get() = AppColors[ColorRole.MAP_BG]
private val MSheet get() = AppColors[ColorRole.MAP_SHEET]
private val MDot get() = AppColors[ColorRole.MAP_DOTS]
private val MAccent get() = AppColors[ColorRole.MAP_ACCENT]
private val MFg get() = AppColors[ColorRole.MAP_TEXT]
private val MMuted get() = AppColors[ColorRole.MAP_MUTED]
private val MGood get() = AppColors[ColorRole.MAP_GOOD]
private val MBad get() = AppColors[ColorRole.MAP_BAD]

/** Rough continents as ellipses in (lat, lon, radius-lat, radius-lon) degrees. */
private val LAND = listOf(
    floatArrayOf(48f, -100f, 20f, 32f), floatArrayOf(62f, -110f, 10f, 28f), floatArrayOf(18f, -92f, 6f, 10f),
    floatArrayOf(72f, -40f, 7f, 12f), floatArrayOf(-15f, -60f, 28f, 14f), floatArrayOf(52f, 15f, 10f, 22f),
    floatArrayOf(63f, 16f, 8f, 8f), floatArrayOf(5f, 20f, 33f, 22f), floatArrayOf(28f, 45f, 10f, 14f),
    floatArrayOf(50f, 90f, 18f, 50f), floatArrayOf(62f, 100f, 10f, 50f), floatArrayOf(22f, 78f, 13f, 8f),
    floatArrayOf(30f, 110f, 10f, 15f), floatArrayOf(10f, 106f, 12f, 8f), floatArrayOf(-3f, 115f, 5f, 18f),
    floatArrayOf(36f, 138f, 7f, 3f), floatArrayOf(-25f, 134f, 12f, 19f), floatArrayOf(54f, -3f, 5f, 3f),
)

/** Country centroids (lat, lon) used to place the pin. */
private val COUNTRY = mapOf(
    "US" to (39f to -98f), "CA" to (56f to -106f), "MX" to (23f to -102f), "BR" to (-10f to -52f),
    "AR" to (-34f to -64f), "CL" to (-30f to -71f), "GB" to (54f to -2f), "IE" to (53f to -8f),
    "DE" to (51f to 10f), "FR" to (46f to 2f), "NL" to (52f to 5f), "BE" to (50.5f to 4.5f),
    "LU" to (49.8f to 6.1f), "CH" to (47f to 8f), "AT" to (47.5f to 14f), "IT" to (42f to 12f),
    "ES" to (40f to -4f), "PT" to (39.5f to -8f), "SE" to (62f to 15f), "NO" to (61f to 9f),
    "FI" to (62f to 26f), "DK" to (56f to 10f), "PL" to (52f to 20f), "CZ" to (49.8f to 15.5f),
    "RO" to (46f to 25f), "BG" to (42.7f to 25f), "GR" to (39f to 22f), "UA" to (49f to 32f),
    "LT" to (55f to 24f), "LV" to (57f to 25f), "EE" to (59f to 25f), "RU" to (61f to 100f),
    "TR" to (39f to 35f), "IL" to (31f to 35f), "SA" to (24f to 45f), "AE" to (24f to 54f),
    "IR" to (32f to 53f), "AM" to (40f to 45f), "KZ" to (48f to 68f), "IN" to (21f to 78f),
    "CN" to (35f to 103f), "HK" to (22f to 114f), "TW" to (24f to 121f), "JP" to (36f to 138f),
    "KR" to (36f to 128f), "SG" to (1.3f to 103.8f), "MY" to (4f to 102f), "TH" to (15f to 101f),
    "VN" to (16f to 107f), "ID" to (-2f to 118f), "AU" to (-25f to 134f), "ZA" to (-29f to 24f),
    "EG" to (27f to 30f),
)

private const val MAP_TOP_LAT = 78f
private const val MAP_BOTTOM_LAT = -58f

@Composable
internal fun MapHome(ui: HomeUi) {
    val vm = ui.vm
    var pickedKey by remember { mutableStateOf<String?>(null) }
    var showTop10 by remember { mutableStateOf(false) }
    val group = ui.groups.firstOrNull { it.key == (pickedKey ?: groupKeyOf(ui.selected)) } ?: ui.groups.firstOrNull()
    val on = ui.status is VpnStatus.Connected
    val busy = ui.status is VpnStatus.Connecting || ui.status is VpnStatus.Blocked
    val exit = ui.exit
    val pin = if (on && exit != null) COUNTRY[exit.countryCode.uppercase()] else null
    val pulse by rememberInfiniteTransition(label = "pulse")
        .animateFloat(0f, 1f, infiniteRepeatable(tween(1600), RepeatMode.Restart), label = "p")

    GlassBackdrop(bg = MBg, accent = MAccent, good = MGood) {
        Column(Modifier.fillMaxSize().systemBarsPadding()) {
        Row(Modifier.padding(start = 16.dp, end = 4.dp, top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("MY BOX", Modifier.weight(1f), color = MFg, fontSize = 18.sp, fontWeight = FontWeight.Medium)
            IconButton(onClick = vm::pingAll) { Icon(Icons.Default.Speed, "Test all servers", tint = MMuted) }
            IconButton(onClick = vm::updateAll) { Icon(Icons.Default.Refresh, "Update all subscriptions", tint = MMuted) }
            AddMenuButton(ui, MMuted)
            DesignMenuButton(ui, MMuted)
            SettingsButton(ui, MMuted)
        }

        Canvas(Modifier.fillMaxWidth().height(210.dp)) {
            val w = size.width
            val h = size.height
            val step = 7.dp.toPx()
            var y = step / 2
            while (y < h) {
                val lat = MAP_TOP_LAT - y / h * (MAP_TOP_LAT - MAP_BOTTOM_LAT)
                var x = step / 2
                while (x < w) {
                    val lon = x / w * 360f - 180f
                    if (LAND.any { e ->
                            val dy = (lat - e[0]) / e[2]
                            val dx = (lon - e[1]) / e[3]
                            dx * dx + dy * dy <= 1f
                        }
                    ) drawCircle(MDot, 1.5.dp.toPx(), Offset(x, y))
                    x += step
                }
                y += step
            }
            if (pin != null) {
                val p = Offset(
                    (pin.second + 180f) / 360f * w,
                    (MAP_TOP_LAT - pin.first) / (MAP_TOP_LAT - MAP_BOTTOM_LAT) * h,
                )
                drawCircle(MAccent.copy(alpha = 0.35f * (1f - pulse)), 8.dp.toPx() + 22.dp.toPx() * pulse, p)
                drawCircle(MAccent, 5.dp.toPx(), p)
                drawCircle(MBg, 2.dp.toPx(), p)
            }
        }

        Column(
            Modifier.weight(1f).fillMaxWidth()
                .glassCard(RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp), tint = MSheet, accent = MAccent)
                .padding(top = 14.dp),
        ) {
            Row(Modifier.padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(statusText(ui.status), color = MFg, fontSize = 17.sp, fontWeight = FontWeight.Medium)
                    Text(
                        when {
                            on && exit != null -> "${flag(exit.countryCode)} ${exit.country} - ${exit.ip}"
                            on -> "Looking up IP and country…"
                            else -> ui.selected?.name ?: "No server selected"
                        },
                        color = MMuted, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    )
                    if (on) {
                        Text("down ${formatBytes(ui.traffic.downBps)}/s   up ${formatBytes(ui.traffic.upBps)}/s",
                            color = MMuted, fontSize = 12.sp, fontFamily = FontFamily.Monospace)
                    }
                }
                Box(
                    Modifier.size(38.dp).clip(CircleShape).background(if (on || busy) MBad else MAccent)
                        .clickable(onClick = ui.toggle),
                    contentAlignment = Alignment.Center,
                ) { Icon(Icons.Default.PowerSettingsNew, if (on || busy) "Disconnect" else "Connect", tint = MBg, modifier = Modifier.size(20.dp)) }
            }

            LazyRow(
                Modifier.padding(top = 10.dp), contentPadding = PaddingValues(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                item(key = "top10_chip") {
                    Row(
                        Modifier.clip(CircleShape)
                            .background(if (showTop10) MAccent else MBg.copy(alpha = 0.5f))
                            .clickable {
                                showTop10 = !showTop10
                                if (showTop10 && vm.topFastest.isEmpty() && vm.profiles.isNotEmpty()) {
                                    ui.scanFastest(false)
                                }
                            }
                            .padding(horizontal = 12.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(Icons.Default.Bolt, null, tint = if (showTop10) MBg else MAccent, modifier = Modifier.size(14.dp))
                        Spacer(Modifier.size(4.dp))
                        Text(tr(R.string.fastest_top10), color = if (showTop10) MBg else MFg, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                        if (vm.scanningFastest) {
                            Spacer(Modifier.size(6.dp))
                            CircularProgressIndicator(Modifier.size(12.dp), strokeWidth = 1.5.dp, color = if (showTop10) MBg else MAccent)
                        }
                    }
                }
                items(ui.groups, key = { it.key }) { g ->
                    val sel = !showTop10 && g.key == group?.key
                    Row(
                        Modifier.clip(CircleShape)
                            .background(if (sel) MAccent else Color.Transparent)
                            .then(if (sel) Modifier else Modifier.background(MBg.copy(alpha = 0.5f)))
                            .clickable { showTop10 = false; pickedKey = g.key }
                            .padding(horizontal = 12.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(g.title, color = if (sel) MBg else MFg, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                        if (g.key in vm.updating || g.servers.any { it.id in vm.testing }) {
                            Spacer(Modifier.size(6.dp))
                            CircularProgressIndicator(Modifier.size(12.dp), strokeWidth = 1.5.dp, color = if (sel) MBg else MAccent)
                        }
                    }
                }
            }
            if (showTop10) {
                Row(Modifier.padding(horizontal = 16.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(tr(R.string.fastest_top10), Modifier.weight(1f), color = MFg, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                    TextButton(onClick = { ui.scanFastest(false) }, enabled = !vm.scanningFastest) {
                        Text(tr(R.string.scan_top10), color = MAccent)
                    }
                    TextButton(onClick = { ui.scanFastest(true) }, enabled = !vm.scanningFastest) {
                        Text(tr(R.string.scan_and_connect), color = MGood)
                    }
                }
                LazyColumn(Modifier.weight(1f).fillMaxWidth(), contentPadding = PaddingValues(horizontal = 16.dp)) {
                    if (vm.topFastest.isEmpty()) {
                        item { Text(tr(R.string.no_fastest_yet), Modifier.padding(vertical = 12.dp), color = MMuted, fontSize = 13.sp) }
                    }
                    items(vm.topFastest, key = { "top_${it.id}" }) { p ->
                        val ms = vm.pings[p.id]
                        val sel = p.id == vm.selectedId
                        Row(
                            Modifier.fillMaxWidth().clickable { ui.connectOrSwitch(p) }.padding(vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Box(Modifier.size(8.dp).clip(CircleShape).background(if (sel) MAccent else MGood))
                            Spacer(Modifier.size(12.dp))
                            Text(p.name, Modifier.weight(1f), color = if (sel) MAccent else MFg, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(pingLabel(ms), color = MGood, fontSize = 13.sp)
                        }
                    }
                }
            } else {
                if (group != null) {
                    Row(Modifier.padding(start = 16.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                        val dead = group.servers.count { (vm.pings[it.id] ?: 0) < 0 }
                        Column(Modifier.weight(1f)) {
                            Text("${group.servers.size} servers" + if (dead > 0) " - $dead offline" else "",
                                color = if (dead > 0) MBad else MMuted, fontSize = 12.sp)
                            group.sub?.let { subUsage(it) }?.let { u ->
                                Text(u.text, color = if (u.low) MBad else MAccent, fontSize = 12.sp)
                            }
                        }
                        GroupMenuButton(ui, group, MMuted)
                    }
                }
                LazyColumn(Modifier.weight(1f).fillMaxWidth(), contentPadding = PaddingValues(horizontal = 16.dp)) {
                    if (ui.groups.isEmpty()) {
                        item { Text("No servers yet. Tap + to add a server or a subscription.", Modifier.padding(vertical = 16.dp), color = MMuted) }
                    }
                    items(group?.servers.orEmpty(), key = { it.id }) { p ->
                        val ping = vm.pings[p.id]
                        val offline = ping != null && ping < 0
                        val sel = p.id == vm.selectedId
                        Row(
                            Modifier.fillMaxWidth().clickable { ui.pick(p) },
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Box(Modifier.size(8.dp).clip(CircleShape).background(if (sel) MAccent else MDot))
                            Spacer(Modifier.size(12.dp))
                            Text(p.name, Modifier.weight(1f).padding(vertical = 10.dp),
                                color = if (offline) MBad else MFg, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            if (p.id in vm.testing) {
                                CircularProgressIndicator(Modifier.size(14.dp), strokeWidth = 1.5.dp, color = MAccent)
                            } else {
                                Text(pingLabel(ping), color = if (offline) MBad else if (ping == null) MMuted else MGood,
                                    fontSize = 13.sp, modifier = Modifier.clickable { vm.pingOne(p) }.padding(horizontal = 6.dp))
                            }
                            ServerMenuButton(ui, p, MMuted)
                        }
                    }
                }
            }
        }
    }
}
}
