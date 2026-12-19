package app.mybox.ui

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.PowerSettingsNew
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.VpnKey
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.mybox.R
import app.mybox.core.LinkParser
import app.mybox.data.Profile
import app.mybox.vpn.VpnStatus

private val VBg get() = AppColors[ColorRole.V2_BG]
private val VNav get() = AppColors[ColorRole.V2_NAV]
private val VCard get() = AppColors[ColorRole.V2_CARD]
private val VAccent get() = AppColors[ColorRole.V2_ACCENT]
private val VGood get() = AppColors[ColorRole.V2_GOOD]
private val VText get() = AppColors[ColorRole.V2_TEXT]
private val VMuted get() = AppColors[ColorRole.V2_MUTED]
private val VBad get() = AppColors[ColorRole.V2_BAD]

private fun dotColor(ping: Int?): Color = when {
    ping == null -> VMuted
    ping < 0 -> VBad
    else -> VGood
}

/** "18.4 GB" -> ("18.4", "GB"). */
private fun splitBytes(bytes: Long): Pair<String, String> {
    val s = formatBytes(bytes)
    val i = s.indexOf(' ')
    return s.substring(0, i) to s.substring(i + 1)
}

@Composable
internal fun V2BoxHome(ui: HomeUi) {
    val scheme = darkColorScheme(
        primary = VAccent,
        onPrimary = VBg,
        background = VBg,
        onBackground = VText,
        surface = VCard,
        onSurface = VText,
        onSurfaceVariant = VMuted,
        surfaceContainer = VCard,
        surfaceContainerHighest = VCard,
        error = VBad,
        outline = VMuted.copy(alpha = 0.4f),
    )
    MaterialTheme(colorScheme = scheme) {
        GlassBackdrop(bg = VBg, accent = VAccent, good = VGood) {
            Surface(Modifier.fillMaxSize(), color = Color.Transparent, contentColor = VText) {
                Column(Modifier.fillMaxSize().systemBarsPadding()) {
                    Box(Modifier.weight(1f).fillMaxWidth()) {
                        when (ui.vm.homeTab) {
                            1 -> ConfigsTab(ui)
                            2 -> NativeVpnTabContent(
                                vm = ui.vm,
                                onConnect = ui.connectNativeVpn,
                                onDisconnect = ui.disconnectNativeVpn,
                                onOpenSystemVpn = ui.openSystemVpn,
                                onCopy = ui.copy,
                            )
                            3 -> SettingsTab(ui)
                            else -> HomeTab(ui)
                        }
                    }
                    NavBar(ui.vm)
                }
            }
        }
    }
}

// =================================================================================================
// Home
// =================================================================================================

@Composable
private fun HomeTab(ui: HomeUi) {
    val vm = ui.vm
    val on = ui.status is VpnStatus.Connected
    val busy = ui.status is VpnStatus.Connecting
    val blocked = ui.status is VpnStatus.Blocked
    val exit = ui.exit
    val sel = ui.selected
    val selPing = sel?.let { vm.pings[it.id] }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(Modifier.padding(top = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Default.Layers, null, tint = VAccent, modifier = Modifier.size(30.dp))
            Spacer(Modifier.size(12.dp))
            Text("MY BOX", Modifier.weight(1f), fontSize = 24.sp, fontWeight = FontWeight.SemiBold)
            IconButton(onClick = { vm.homeTab = 3 }) { Icon(Icons.Default.Settings, "Settings", tint = VMuted) }
        }

        Text(
            when (ui.status) {
                VpnStatus.Connected -> tr(R.string.status_connected)
                VpnStatus.Connecting -> tr(R.string.status_connecting)
                is VpnStatus.Blocked -> tr(R.string.status_blocked)
                is VpnStatus.Error -> tr(R.string.status_disconnected)
                VpnStatus.Disconnected -> tr(R.string.status_disconnected)
            },
            Modifier.fillMaxWidth().padding(top = 8.dp),
            textAlign = TextAlign.Center, fontSize = 20.sp,
            color = if (on) VGood else if (blocked) VBad else VMuted,
        )
        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
            PowerButton(on, busy, blocked, ui.toggle)
        }

        // Server selector
        Row(
            Modifier.fillMaxWidth()
                .glassCard(RoundedCornerShape(16.dp), tint = VCard, accent = VAccent)
                .clickable { vm.homeTab = 1 }.padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                Modifier.size(width = 44.dp, height = 32.dp).clip(RoundedCornerShape(6.dp)).background(VBg),
                contentAlignment = Alignment.Center,
            ) {
                if (on && exit != null) Text(flag(exit.countryCode), fontSize = 20.sp)
                else Icon(Icons.Default.Language, null, tint = VAccent, modifier = Modifier.size(20.dp))
            }
            Spacer(Modifier.size(14.dp))
            Column(Modifier.weight(1f)) {
                Text(tr(R.string.select_server), fontSize = 13.sp, color = VMuted)
                Text(sel?.name ?: tr(R.string.no_server_selected), fontSize = 18.sp, fontWeight = FontWeight.Medium,
                    maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Icon(Icons.Default.ExpandMore, null, tint = VMuted)
        }

        // Recent profiles
        val recent = vm.recent.mapNotNull { id -> vm.profiles.firstOrNull { it.id == id } }
            .ifEmpty { vm.profiles.take(3) }.take(3)
        Column(Modifier.fillMaxWidth().glassCard(RoundedCornerShape(16.dp), tint = VCard, accent = VAccent)) {
            Row(
                Modifier.fillMaxWidth().clickable { vm.homeTab = 1 }.padding(horizontal = 16.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(tr(R.string.recent_profiles), Modifier.weight(1f), fontSize = 18.sp, fontWeight = FontWeight.Medium)
                Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, tint = VMuted)
            }
            if (recent.isEmpty()) {
                Text("No servers yet. Open Configs to add one.", Modifier.padding(16.dp), color = VMuted, fontSize = 14.sp)
            }
            recent.forEach { p ->
                Row(
                    Modifier.fillMaxWidth().clickable { ui.pick(p) }.padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(Modifier.size(10.dp).clip(CircleShape).background(dotColor(vm.pings[p.id])))
                    Spacer(Modifier.size(14.dp))
                    Text(p.name, Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis,
                        color = if (p.id == vm.selectedId) VAccent else VText, fontSize = 16.sp)
                    Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, tint = VMuted)
                }
            }
        }

        // Fastest 10 servers card
        Column(Modifier.fillMaxWidth().glassCard(RoundedCornerShape(16.dp), tint = VCard, accent = VAccent)) {
            Row(
                Modifier.fillMaxWidth().padding(start = 16.dp, end = 8.dp, top = 8.dp, bottom = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Default.Bolt, null, tint = VAccent, modifier = Modifier.size(20.dp))
                Spacer(Modifier.size(8.dp))
                Text(tr(R.string.fastest_top10), Modifier.weight(1f), fontSize = 16.sp, fontWeight = FontWeight.Medium)
                if (vm.scanningFastest) {
                    CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp, color = VAccent)
                    Spacer(Modifier.size(8.dp))
                } else {
                    TextButton(onClick = { ui.scanFastest(false) }) {
                        Text(tr(R.string.scan_top10), color = VAccent, fontSize = 13.sp)
                    }
                    IconButton(onClick = { ui.scanFastest(true) }) {
                        Icon(Icons.Default.Speed, tr(R.string.scan_and_connect), tint = VGood)
                    }
                }
            }
            if (vm.topFastest.isEmpty()) {
                Text(
                    tr(R.string.no_fastest_yet),
                    Modifier.padding(start = 16.dp, end = 16.dp, bottom = 14.dp),
                    color = VMuted, fontSize = 13.sp,
                )
            } else {
                vm.topFastest.forEachIndexed { idx, p ->
                    val ms = vm.pings[p.id]
                    val isSel = p.id == vm.selectedId
                    Row(
                        Modifier.fillMaxWidth().clickable { ui.connectOrSwitch(p) }
                            .padding(horizontal = 16.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text("#${idx + 1}", color = VAccent, fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.width(28.dp))
                        Text(p.name, Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis,
                            color = if (isSel) VAccent else VText, fontSize = 15.sp)
                        Spacer(Modifier.size(8.dp))
                        Text(pingLabel(ms), color = if (ms != null && ms >= 0) VGood else VMuted, fontSize = 13.sp)
                    }
                }
            }
        }

        // Connection card with the switch and the three numbers
        Column(Modifier.fillMaxWidth().glassCard(RoundedCornerShape(16.dp), tint = VCard, accent = VAccent).padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(
                        if (on) "Connected" else if (blocked) "Blocked" else "Disconnected",
                        fontSize = 18.sp, fontWeight = FontWeight.Medium,
                    )
                    Text(
                        when {
                            blocked -> (ui.status as VpnStatus.Blocked).reason + " Traffic is blocked."
                            on && exit != null -> "${flag(exit.countryCode)} ${exit.country} - ${exit.ip}"
                            on -> "Looking up IP and country…"
                            else -> "Use the button or this switch to connect"
                        },
                        fontSize = 13.sp, color = VMuted, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    )
                }
                Switch(
                    checked = on || busy || blocked, onCheckedChange = { ui.toggle() },
                    colors = SwitchDefaults.colors(
                        checkedTrackColor = VAccent, checkedThumbColor = VText,
                        uncheckedTrackColor = VBg, uncheckedThumbColor = VMuted, uncheckedBorderColor = VMuted,
                    ),
                )
            }
            Spacer(Modifier.size(12.dp))
            Box(Modifier.fillMaxWidth().height(1.dp).background(VMuted.copy(alpha = 0.2f)))
            Spacer(Modifier.size(12.dp))
            Row(Modifier.height(IntrinsicSize.Min)) {
                Stat(
                    Modifier.weight(1f), Icons.Default.Bolt, VAccent, tr(R.string.latency),
                    if (selPing != null && selPing >= 0) selPing.toString() else "-", "ms", null,
                )
                Box(Modifier.width(1.dp).fillMaxHeight().background(VMuted.copy(alpha = 0.2f)))
                val (dv, du) = splitBytes(ui.traffic.downTotal)
                Stat(
                    Modifier.weight(1f), Icons.Default.ArrowDownward, VAccent, tr(R.string.download), dv, du,
                    if (on) formatBytes(ui.traffic.downBps) + "/s" else null,
                )
                Box(Modifier.width(1.dp).fillMaxHeight().background(VMuted.copy(alpha = 0.2f)))
                val (uv, uu) = splitBytes(ui.traffic.upTotal)
                Stat(
                    Modifier.weight(1f), Icons.Default.ArrowUpward, VGood, tr(R.string.upload), uv, uu,
                    if (on) formatBytes(ui.traffic.upBps) + "/s" else null,
                )
            }
        }
        Spacer(Modifier.size(8.dp))
    }
}

@Composable
private fun Stat(modifier: Modifier, icon: ImageVector, tint: Color, label: String, value: String, unit: String?, sub: String?) {
    Column(modifier.padding(horizontal = 4.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Icon(icon, null, tint = tint, modifier = Modifier.size(22.dp))
        Text(label, fontSize = 13.sp, color = VMuted)
        Row(verticalAlignment = Alignment.Bottom) {
            Text(value, fontSize = 26.sp, fontWeight = FontWeight.SemiBold, color = tint)
            if (unit != null) {
                Spacer(Modifier.size(3.dp))
                Text(unit, fontSize = 14.sp, color = tint, modifier = Modifier.padding(bottom = 4.dp))
            }
        }
        Text(sub ?: " ", fontSize = 11.sp, color = VMuted)
    }
}

@Composable
private fun PowerButton(on: Boolean, busy: Boolean, blocked: Boolean, onClick: () -> Unit) {
    val spin by rememberInfiniteTransition(label = "spin")
        .animateFloat(0f, 360f, infiniteRepeatable(tween(1100, easing = LinearEasing)), label = "a")
    val color = if (on) VGood else if (blocked) VBad else VAccent
    Box(
        Modifier.size(190.dp).clip(CircleShape).clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(Modifier.fillMaxSize()) {
            val half = size.minDimension / 2f
            val c = Offset(size.width / 2f, size.height / 2f)
            drawCircle(
                Brush.radialGradient(listOf(color.copy(alpha = 0.30f), Color.Transparent), c, half),
                radius = half, center = c,
            )
            val ringR = half * 0.64f
            drawCircle(VCard, radius = ringR, center = c)
            val stroke = Stroke(5.dp.toPx(), cap = StrokeCap.Round)
            if (busy) {
                drawArc(
                    color, spin, 110f, false,
                    topLeft = Offset(c.x - ringR, c.y - ringR), size = Size(ringR * 2, ringR * 2), style = stroke,
                )
            } else {
                drawCircle(color, radius = ringR, center = c, style = stroke)
            }
        }
        Icon(
            Icons.Default.PowerSettingsNew, if (on || busy || blocked) "Disconnect" else "Connect",
            tint = VText, modifier = Modifier.size(58.dp),
        )
    }
}

// =================================================================================================
// Configs
// =================================================================================================

private const val TAB_ALL = "__all__"
private const val TAB_TOP10 = "__top10__"

private fun protoBadge(link: String): String =
    LinkParser.SCHEMES.firstOrNull { link.startsWith(it, true) }?.removeSuffix("://")?.uppercase() ?: "CFG"

@Composable
private fun TabHeader(title: String, actions: @Composable () -> Unit = {}) {
    Row(Modifier.padding(start = 20.dp, end = 8.dp, top = 12.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(title, Modifier.weight(1f), fontSize = 24.sp, fontWeight = FontWeight.SemiBold)
        actions()
    }
}

@Composable
private fun ConfigsTab(ui: HomeUi) {
    val vm = ui.vm
    var query by remember { mutableStateOf("") }
    var activeTab by remember { mutableStateOf(TAB_ALL) }
    val selectedGroup = ui.groups.firstOrNull { it.key == activeTab }
    if (activeTab != TAB_ALL && activeTab != TAB_TOP10 && selectedGroup == null) {
        activeTab = TAB_ALL
    }

    val groupTitleByKey = remember(ui.groups) {
        ui.groups.associate { it.key to it.title }
    }

    val rawList: List<Profile> = when (activeTab) {
        TAB_TOP10 -> vm.topFastest.toList()
        TAB_ALL -> vm.profiles.toList()
        else -> selectedGroup?.servers.orEmpty()
    }
    val q = query.trim()
    val shown = if (q.isEmpty()) {
        rawList
    } else {
        rawList.filter { it.name.contains(q, ignoreCase = true) || protoBadge(it.link).contains(q, ignoreCase = true) }
    }

    Column(Modifier.fillMaxSize()) {
        TabHeader(tr(R.string.tab_configs)) {
            AddMenuButton(ui, VText)
        }

        // Glass search bar
        OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
            singleLine = true,
            shape = RoundedCornerShape(14.dp),
            placeholder = { Text(tr(R.string.search_servers), color = VMuted, fontSize = 14.sp) },
            leadingIcon = { Icon(Icons.Default.Search, null, tint = VMuted) },
            trailingIcon = {
                if (query.isNotEmpty()) {
                    IconButton(onClick = { query = "" }) { Icon(Icons.Default.Close, null, tint = VMuted) }
                }
            },
            colors = OutlinedTextFieldDefaults.colors(
                focusedContainerColor = VCard.copy(alpha = if (GlassStyle.enabled) GlassStyle.alpha else 1f),
                unfocusedContainerColor = VCard.copy(alpha = if (GlassStyle.enabled) GlassStyle.alpha else 1f),
                focusedBorderColor = VAccent.copy(alpha = 0.7f),
                unfocusedBorderColor = Color.White.copy(alpha = 0.16f),
                focusedTextColor = VText,
                unfocusedTextColor = VText,
            ),
        )

        // Horizontal group chips: All | Top 10 | Manual / Subscriptions
        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            item(key = TAB_ALL) {
                GroupChip(
                    label = "${tr(R.string.group_all)} (${vm.profiles.size})",
                    selected = activeTab == TAB_ALL,
                    busy = false,
                    onClick = { activeTab = TAB_ALL },
                )
            }
            item(key = TAB_TOP10) {
                GroupChip(
                    label = "⚡ Top 10",
                    selected = activeTab == TAB_TOP10,
                    busy = vm.scanningFastest,
                    onClick = {
                        activeTab = TAB_TOP10
                        if (vm.topFastest.isEmpty() && vm.profiles.isNotEmpty()) ui.scanFastest(false)
                    },
                )
            }
            items(ui.groups, key = { it.key }) { g ->
                val busy = g.key in vm.updating || g.servers.any { it.id in vm.testing }
                val label = if (g.key == MANUAL_GROUP) "${tr(R.string.group_manual)} (${g.servers.size})" else "${g.title} (${g.servers.size})"
                GroupChip(
                    label = label,
                    selected = activeTab == g.key,
                    busy = busy,
                    onClick = { activeTab = g.key },
                )
            }
        }

        // Active group info & quick actions bar
        val deadCount = rawList.count { (vm.pings[it.id] ?: 0) < 0 }
        Column(
            Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp)
                .glassCard(RoundedCornerShape(16.dp), tint = VCard, accent = VAccent)
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(
                        when (activeTab) {
                            TAB_ALL -> tr(R.string.group_all)
                            TAB_TOP10 -> tr(R.string.fastest_top10)
                            else -> selectedGroup?.title.orEmpty()
                        },
                        fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        "${rawList.size} servers" + if (deadCount > 0) " • $deadCount offline" else "",
                        fontSize = 12.sp, color = if (deadCount > 0) VBad else VMuted,
                    )
                    selectedGroup?.sub?.let { subUsage(it) }?.let { u ->
                        Text(u.text, fontSize = 12.sp, color = if (u.low) VBad else VAccent)
                    }
                }
                if (selectedGroup != null) {
                    GroupMenuButton(ui, selectedGroup, VMuted)
                }
            }
            HorizontalDivider(color = Color.White.copy(alpha = 0.08f))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                ActionPill(
                    icon = Icons.Default.Speed,
                    label = tr(R.string.test_group),
                    tint = VAccent,
                    onClick = {
                        when (activeTab) {
                            TAB_ALL -> vm.pingAll()
                            TAB_TOP10 -> ui.scanFastest(false)
                            else -> selectedGroup?.let { vm.pingGroupAsync(it.key) }
                        }
                    },
                )
                val activeSub = selectedGroup?.sub
                if (activeTab == TAB_ALL && vm.subscriptions.isNotEmpty()) {
                    ActionPill(
                        icon = Icons.Default.Refresh,
                        label = tr(R.string.update_group),
                        tint = VGood,
                        onClick = vm::updateAll,
                    )
                } else if (activeSub != null) {
                    ActionPill(
                        icon = Icons.Default.Refresh,
                        label = tr(R.string.update_group),
                        tint = VGood,
                        onClick = { vm.updateSubscription(activeSub) },
                    )
                }
                if (deadCount > 0 && activeTab != TAB_TOP10) {
                    ActionPill(
                        icon = Icons.Default.Delete,
                        label = tr(R.string.clean_offline),
                        tint = VBad,
                        onClick = {
                            val removed = if (activeTab == TAB_ALL) {
                                (listOf(MANUAL_GROUP) + vm.subscriptions.map { it.id }).sumOf { vm.deleteDead(it) }
                            } else {
                                selectedGroup?.let { vm.deleteDead(it.key) } ?: 0
                            }
                            vm.message = "Removed $removed offline server(s)"
                        },
                    )
                }
            }
        }

        // Clean full-width server cards
        LazyColumn(
            Modifier.weight(1f).fillMaxWidth(),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (shown.isEmpty()) {
                item {
                    Text(
                        if (vm.profiles.isEmpty()) "No servers yet. Tap + to add a server or a subscription."
                        else tr(R.string.no_servers_match),
                        Modifier.padding(16.dp), color = VMuted, fontSize = 14.sp,
                    )
                }
            }
            items(shown, key = { "${activeTab}_${it.id}" }) { p ->
                val groupSubtitle = if (activeTab == TAB_ALL || activeTab == TAB_TOP10) {
                    groupTitleByKey[p.subscriptionId ?: MANUAL_GROUP]
                } else {
                    null
                }
                ServerCard(ui, p, groupSubtitle)
            }
        }
    }
}

@Composable
private fun GroupChip(label: String, selected: Boolean, busy: Boolean, onClick: () -> Unit) {
    Row(
        Modifier
            .glassCard(RoundedCornerShape(50), tint = VCard, selected = selected, accent = VAccent)
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            label,
            color = if (selected) VAccent else VText,
            fontSize = 13.sp,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
            maxLines = 1,
        )
        if (busy) {
            Spacer(Modifier.size(6.dp))
            CircularProgressIndicator(Modifier.size(12.dp), strokeWidth = 1.5.dp, color = VAccent)
        }
    }
}

@Composable
private fun ActionPill(icon: ImageVector, label: String, tint: Color, onClick: () -> Unit) {
    Row(
        Modifier
            .clip(RoundedCornerShape(10.dp))
            .background(tint.copy(alpha = 0.14f))
            .border(1.dp, tint.copy(alpha = 0.35f), RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, null, tint = tint, modifier = Modifier.size(15.dp))
        Spacer(Modifier.size(5.dp))
        Text(label, color = tint, fontSize = 12.sp, fontWeight = FontWeight.Medium)
    }
}

@Composable
private fun ServerCard(ui: HomeUi, p: Profile, groupLabel: String? = null) {
    val vm = ui.vm
    val ping = vm.pings[p.id]
    val offline = ping != null && ping < 0
    val selected = p.id == vm.selectedId
    val proto = protoBadge(p.link)
    Row(
        Modifier.fillMaxWidth()
            .glassCard(RoundedCornerShape(16.dp), tint = VCard, selected = selected, accent = VAccent)
            .clickable { ui.pick(p) }
            .padding(start = 14.dp, end = 4.dp, top = 10.dp, bottom = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(10.dp).clip(CircleShape).background(dotColor(ping)))
        Spacer(Modifier.size(10.dp))
        Box(
            Modifier.clip(RoundedCornerShape(6.dp))
                .background(VAccent.copy(alpha = 0.14f))
                .padding(horizontal = 6.dp, vertical = 3.dp),
        ) {
            Text(proto, color = VAccent, fontSize = 10.sp, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace)
        }
        Spacer(Modifier.size(10.dp))
        Column(Modifier.weight(1f)) {
            Text(
                p.name,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                color = if (offline) VBad else if (selected) VAccent else VText,
                fontSize = 15.sp,
            )
            if (selected || groupLabel != null) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (selected) {
                        Icon(Icons.Default.Check, null, tint = VGood, modifier = Modifier.size(12.dp))
                        Text(tr(R.string.active_badge), color = VGood, fontSize = 11.sp, fontWeight = FontWeight.Medium)
                    }
                    if (groupLabel != null) {
                        Text(groupLabel, color = VMuted, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        }
        if (p.id in vm.testing) {
            CircularProgressIndicator(Modifier.padding(horizontal = 8.dp).size(16.dp), strokeWidth = 2.dp, color = VAccent)
        } else {
            Box(
                Modifier.clip(RoundedCornerShape(8.dp))
                    .background((if (offline) VBad else if (ping == null) VMuted else VGood).copy(alpha = 0.12f))
                    .clickable { vm.pingOne(p) }
                    .padding(horizontal = 9.dp, vertical = 5.dp),
            ) {
                Text(
                    pingLabel(ping), fontSize = 12.sp, fontFamily = FontFamily.Monospace,
                    color = if (offline) VBad else if (ping == null) VMuted else VGood,
                )
            }
        }
        ServerMenuButton(ui, p, VMuted)
    }
}

// =================================================================================================
// Settings + bottom bar
// =================================================================================================

@Composable
private fun SettingsTab(ui: HomeUi) {
    Column(Modifier.fillMaxSize()) {
        TabHeader("Settings")
        Column(Modifier.verticalScroll(rememberScrollState())) {
            SettingsList(ui.vm) { ui.openSub(it) }
        }
    }
}

@Composable
private fun NavBar(vm: MainViewModel) {
    Row(
        Modifier.fillMaxWidth()
            .background(if (GlassStyle.enabled) VNav.copy(alpha = (GlassStyle.alpha + 0.18f).coerceAtMost(0.88f)) else VNav)
            .border(1.dp, Color.White.copy(alpha = if (GlassStyle.enabled) 0.12f else 0f), RoundedCornerShape(0.dp)),
    ) {
        NavItem(Modifier.weight(1f), Icons.Default.Home, tr(R.string.tab_home), vm.homeTab == 0) { vm.homeTab = 0 }
        NavItem(Modifier.weight(1f), Icons.Default.Description, tr(R.string.tab_configs), vm.homeTab == 1) { vm.homeTab = 1 }
        NavItem(Modifier.weight(1f), Icons.Default.VpnKey, tr(R.string.tab_native_vpn), vm.homeTab == 2) { vm.homeTab = 2 }
        NavItem(Modifier.weight(1f), Icons.Default.Settings, tr(R.string.tab_settings), vm.homeTab == 3) { vm.homeTab = 3 }
    }
}

@Composable
private fun NavItem(modifier: Modifier, icon: ImageVector, label: String, active: Boolean, onClick: () -> Unit) {
    Column(modifier.clickable(onClick = onClick), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.width(44.dp).height(3.dp).background(if (active) VAccent else Color.Transparent))
        Spacer(Modifier.size(8.dp))
        Icon(icon, label, tint = if (active) VAccent else VMuted, modifier = Modifier.size(26.dp))
        Text(label, fontSize = 13.sp, color = if (active) VAccent else VMuted, modifier = Modifier.padding(bottom = 10.dp))
    }
}
