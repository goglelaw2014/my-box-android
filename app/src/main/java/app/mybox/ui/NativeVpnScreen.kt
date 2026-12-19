package app.mybox.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.OpenInNew
import androidx.compose.material.icons.filled.PowerSettingsNew
import androidx.compose.material.icons.filled.VpnKey
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.mybox.R
import app.mybox.data.NativeVpnProfile
import app.mybox.data.NativeVpnType
import app.mybox.vpn.NativeVpnManager
import app.mybox.vpn.NativeVpnStatus

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun NativeVpnScreen(
    vm: MainViewModel,
    onBack: () -> Unit,
    onConnect: (NativeVpnProfile) -> Unit,
    onDisconnect: () -> Unit,
    onOpenSystemVpn: () -> Unit,
    onCopy: (String) -> Unit,
) {
    var showAdd by remember { mutableStateOf(false) }
    Scaffold(
        containerColor = Color.Transparent,
        topBar = {
            TopAppBar(
                title = { Text(tr(R.string.native_vpn_title)) },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent),
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, tr(R.string.back))
                    }
                },
                actions = {
                    IconButton(onClick = { showAdd = true }) {
                        Icon(Icons.Default.Add, tr(R.string.native_add))
                    }
                },
            )
        },
    ) { pad ->
        Box(Modifier.padding(pad).fillMaxSize()) {
            NativeVpnTabContent(
                vm = vm,
                onConnect = onConnect,
                onDisconnect = onDisconnect,
                onOpenSystemVpn = onOpenSystemVpn,
                onCopy = onCopy,
                showHeader = false,
                externalAddTrigger = showAdd,
                onExternalAddHandled = { showAdd = false },
            )
        }
    }
}

@Composable
internal fun NativeVpnTabContent(
    vm: MainViewModel,
    onConnect: (NativeVpnProfile) -> Unit,
    onDisconnect: () -> Unit,
    onOpenSystemVpn: () -> Unit,
    onCopy: (String) -> Unit,
    showHeader: Boolean = true,
    externalAddTrigger: Boolean = false,
    onExternalAddHandled: () -> Unit = {},
) {
    val activeDesign = Design.from(vm.design)
    val cardTint = if (activeDesign == Design.V2BOX) AppColors[ColorRole.V2_CARD] else AppColors[ColorRole.MAP_SHEET]
    val accentTint = if (activeDesign == Design.V2BOX) AppColors[ColorRole.V2_ACCENT] else AppColors[ColorRole.MAP_ACCENT]
    val goodTint = if (activeDesign == Design.V2BOX) AppColors[ColorRole.V2_GOOD] else AppColors[ColorRole.MAP_GOOD]
    val badTint = if (activeDesign == Design.V2BOX) AppColors[ColorRole.V2_BAD] else AppColors[ColorRole.MAP_BAD]
    val textTint = if (activeDesign == Design.V2BOX) AppColors[ColorRole.V2_TEXT] else AppColors[ColorRole.MAP_TEXT]
    val mutedTint = MaterialTheme.colorScheme.onSurfaceVariant

    val nativeStatus by NativeVpnManager.status.collectAsState()
    var filterType by remember { mutableStateOf<NativeVpnType?>(null) }
    var editing by remember { mutableStateOf<NativeVpnProfile?>(null) }
    var creating by remember { mutableStateOf(false) }

    if (externalAddTrigger && !creating) {
        creating = true
        onExternalAddHandled()
    }

    val shown = if (filterType == null) {
        vm.nativeProfiles.toList()
    } else {
        vm.nativeProfiles.filter { it.type == filterType }
    }

    Column(Modifier.fillMaxSize()) {
        if (showHeader) {
            Row(
                Modifier.fillMaxWidth().padding(start = 20.dp, end = 8.dp, top = 12.dp, bottom = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(tr(R.string.native_vpn_title), Modifier.weight(1f), fontSize = 22.sp, fontWeight = FontWeight.SemiBold, color = textTint)
                IconButton(onClick = { creating = true }) {
                    Icon(Icons.Default.Add, tr(R.string.native_add), tint = textTint)
                }
            }
        }

        // Protocol filter chips: All | IKEv2 | IPsec | L2TP/IPsec
        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            item(key = "all") {
                NativeFilterChip(label = tr(R.string.group_all), selected = filterType == null, cardTint = cardTint, accentTint = accentTint, textTint = textTint) {
                    filterType = null
                }
            }
            items(NativeVpnType.entries.toList(), key = { it.name }) { type ->
                NativeFilterChip(label = type.label, selected = filterType == type, cardTint = cardTint, accentTint = accentTint, textTint = textTint) {
                    filterType = type
                }
            }
        }

        LazyColumn(
            Modifier.weight(1f).fillMaxWidth(),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            // Active status card
            if (nativeStatus !is NativeVpnStatus.Disconnected) {
                item(key = "status") {
                    val isConn = nativeStatus is NativeVpnStatus.Connected
                    val isErr = nativeStatus is NativeVpnStatus.Error
                    val stColor = if (isConn) goodTint else if (isErr) badTint else accentTint
                    val stText = when (val st = nativeStatus) {
                        is NativeVpnStatus.Connected -> "${tr(R.string.status_connected)}: ${st.name}"
                        is NativeVpnStatus.Connecting -> "${tr(R.string.status_connecting)} ${st.name}"
                        is NativeVpnStatus.Error -> st.message
                        NativeVpnStatus.Disconnected -> ""
                    }
                    Row(
                        Modifier.fillMaxWidth()
                            .glassCard(RoundedCornerShape(16.dp), tint = cardTint, selected = isConn, accent = stColor)
                            .padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(Icons.Default.VpnKey, null, tint = stColor, modifier = Modifier.size(22.dp))
                        Spacer(Modifier.size(10.dp))
                        Text(stText, Modifier.weight(1f), color = textTint, style = MaterialTheme.typography.bodyMedium)
                        TextButton(onClick = onDisconnect) {
                            Text(tr(R.string.native_disconnect), color = badTint)
                        }
                    }
                }
            }

            // Info & quick access card
            item(key = "note") {
                Column(
                    Modifier.fillMaxWidth()
                        .glassCard(RoundedCornerShape(16.dp), tint = cardTint, accent = accentTint)
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(tr(R.string.native_note), style = MaterialTheme.typography.bodySmall, color = mutedTint)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick = { creating = true }) {
                            Icon(Icons.Default.Add, null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.size(6.dp))
                            Text(tr(R.string.native_add))
                        }
                        OutlinedButton(onClick = onOpenSystemVpn) {
                            Icon(Icons.Default.OpenInNew, null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.size(6.dp))
                            Text(tr(R.string.native_open_system_vpn))
                        }
                    }
                }
            }

            if (shown.isEmpty()) {
                item(key = "empty") {
                    Text(tr(R.string.native_empty), Modifier.padding(12.dp), color = mutedTint, style = MaterialTheme.typography.bodyMedium)
                }
            }

            items(shown, key = { it.id }) { p ->
                val isSelected = vm.selectedNativeId == p.id
                val isConnected = (nativeStatus as? NativeVpnStatus.Connected)?.name == p.name && isSelected
                Column(
                    Modifier.fillMaxWidth()
                        .glassCard(RoundedCornerShape(16.dp), tint = cardTint, selected = isSelected || isConnected, accent = accentTint)
                        .clickable { vm.selectNativeProfile(p.id) }
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            Modifier.clip(RoundedCornerShape(6.dp))
                                .background(accentTint.copy(alpha = 0.16f))
                                .padding(horizontal = 8.dp, vertical = 4.dp),
                        ) {
                            Text(p.type.label, color = accentTint, fontSize = 11.sp, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace)
                        }
                        Spacer(Modifier.size(10.dp))
                        Column(Modifier.weight(1f)) {
                            Text(p.name, color = textTint, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(
                                buildString {
                                    append(p.server)
                                    if (p.username.isNotBlank()) append(" • ${p.username}")
                                },
                                color = mutedTint,
                                style = MaterialTheme.typography.bodySmall,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        IconButton(onClick = { editing = p }) {
                            Icon(Icons.Default.Edit, tr(R.string.native_edit), tint = mutedTint)
                        }
                        IconButton(onClick = { vm.deleteNativeProfile(p) }) {
                            Icon(Icons.Default.Delete, "Delete", tint = badTint)
                        }
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        if (p.type == NativeVpnType.L2TP) {
                            NativeActionButton(
                                icon = Icons.Default.ContentCopy,
                                label = tr(R.string.native_copy_creds),
                                tint = accentTint,
                                onClick = {
                                    onCopy(buildString {
                                        appendLine("Type: ${p.type.label}")
                                        appendLine("Server: ${p.server}")
                                        if (p.username.isNotBlank()) appendLine("Username: ${p.username}")
                                        if (p.password.isNotBlank()) appendLine("Password: ${p.password}")
                                        if (p.presharedKey.isNotBlank()) appendLine("IPsec PSK: ${p.presharedKey}")
                                        if (p.l2tpSecret.isNotBlank()) appendLine("L2TP Secret: ${p.l2tpSecret}")
                                    }.trim())
                                },
                            )
                            NativeActionButton(
                                icon = Icons.Default.OpenInNew,
                                label = tr(R.string.native_open_system_vpn),
                                tint = goodTint,
                                onClick = onOpenSystemVpn,
                            )
                        } else if (isConnected) {
                            NativeActionButton(
                                icon = Icons.Default.PowerSettingsNew,
                                label = tr(R.string.native_disconnect),
                                tint = badTint,
                                onClick = onDisconnect,
                            )
                        } else {
                            NativeActionButton(
                                icon = Icons.Default.PowerSettingsNew,
                                label = tr(R.string.native_connect),
                                tint = goodTint,
                                onClick = {
                                    vm.selectNativeProfile(p.id)
                                    onConnect(p)
                                },
                            )
                        }
                    }
                }
            }
        }
    }

    if (creating || editing != null) {
        NativeProfileDialog(
            initial = editing,
            onDismiss = { creating = false; editing = null },
            onSave = { saved ->
                vm.saveNativeProfile(saved)
                creating = false
                editing = null
            },
        )
    }
}

@Composable
private fun NativeFilterChip(
    label: String,
    selected: Boolean,
    cardTint: Color,
    accentTint: Color,
    textTint: Color,
    onClick: () -> Unit,
) {
    Box(
        Modifier
            .glassCard(RoundedCornerShape(50), tint = cardTint, selected = selected, accent = accentTint)
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 8.dp),
    ) {
        Text(
            label,
            color = if (selected) accentTint else textTint,
            fontSize = 13.sp,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
        )
    }
}

@Composable
private fun NativeActionButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    tint: Color,
    onClick: () -> Unit,
) {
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
private fun NativeProfileDialog(
    initial: NativeVpnProfile?,
    onDismiss: () -> Unit,
    onSave: (NativeVpnProfile) -> Unit,
) {
    var name by remember { mutableStateOf(initial?.name.orEmpty()) }
    var type by remember { mutableStateOf(initial?.type ?: NativeVpnType.IKEV2) }
    var server by remember { mutableStateOf(initial?.server.orEmpty()) }
    var identity by remember { mutableStateOf(initial?.identity.orEmpty()) }
    var username by remember { mutableStateOf(initial?.username.orEmpty()) }
    var password by remember { mutableStateOf(initial?.password.orEmpty()) }
    var psk by remember { mutableStateOf(initial?.presharedKey.orEmpty()) }
    var l2tpSecret by remember { mutableStateOf(initial?.l2tpSecret.orEmpty()) }
    var mtuText by remember { mutableStateOf((initial?.mtu ?: 1360).toString()) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (initial == null) tr(R.string.native_add) else tr(R.string.native_edit)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(NativeVpnType.entries.toList()) { t ->
                        FilterChip(selected = type == t, onClick = { type = t }, label = { Text(t.label) })
                    }
                }
                OutlinedTextField(name, { name = it }, label = { Text("Profile name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(server, { server = it }, label = { Text("Server address / IP") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                if (type != NativeVpnType.L2TP) {
                    OutlinedTextField(identity, { identity = it }, label = { Text("Identity (optional)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                }
                OutlinedTextField(username, { username = it }, label = { Text("Username") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(
                    password, { password = it },
                    label = { Text("Password") },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    psk, { psk = it },
                    label = { Text(if (type == NativeVpnType.IKEV2) "IPsec Pre-shared Key (if no user/pass)" else "IPsec Pre-shared Key") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                if (type == NativeVpnType.L2TP) {
                    OutlinedTextField(l2tpSecret, { l2tpSecret = it }, label = { Text("L2TP Secret (optional)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                } else {
                    OutlinedTextField(
                        mtuText, { mtuText = it },
                        label = { Text("MTU (1280-1500)") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = server.isNotBlank(),
                onClick = {
                    val cleanServer = server.trim()
                    val cleanName = name.trim().ifEmpty { "${type.label} ($cleanServer)" }
                    val mtu = mtuText.toIntOrNull()?.coerceIn(1280, 1500) ?: 1360
                    onSave(
                        NativeVpnProfile(
                            id = initial?.id ?: java.util.UUID.randomUUID().toString(),
                            name = cleanName,
                            type = type,
                            server = cleanServer,
                            identity = identity.trim(),
                            username = username.trim(),
                            password = password,
                            presharedKey = psk,
                            l2tpSecret = l2tpSecret,
                            mtu = mtu,
                        ),
                    )
                },
            ) { Text("Save") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        },
    )
}
