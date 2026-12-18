package app.mybox.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.ui.graphics.Color
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun RoutingScreen(vm: MainViewModel, onBack: () -> Unit, openLists: () -> Unit) {
    Scaffold(
        containerColor = Color.Transparent,
        topBar = {
            TopAppBar(
                title = { Text("Smart routing") },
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
                    Text("Bypass Iran", style = MaterialTheme.typography.titleMedium)
                    Text(
                        "Iranian websites and IP addresses connect directly, without the VPN. " +
                            "Everything else goes through the VPN. Turn this off to send all traffic through the VPN.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Spacer(Modifier.size(12.dp))
                Switch(vm.bypassIran, vm::chooseBypass)
            }
            Text(
                "Direct connections reveal your real IP address to those sites and to your internet provider. " +
                    "Changes apply the next time you connect.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            HorizontalDivider()

            Text("Your own rules", style = MaterialTheme.typography.titleMedium)
            Text(
                "Use these when the smart routing gets a site wrong. Your rules always win. " +
                    "One per line. Examples: example.com, full:www.example.com, keyword:shop, 1.2.3.0/24, " +
                    "geosite:category-ir. Lines starting with # are ignored.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            OutlinedTextField(
                vm.directRules, vm::editDirectRules,
                Modifier.fillMaxWidth(), minLines = 3, maxLines = 8,
                label = { Text("Always direct (no VPN)") },
                textStyle = MaterialTheme.typography.bodyMedium.copy(fontFamily = FontFamily.Monospace),
            )
            OutlinedTextField(
                vm.proxyRules, vm::editProxyRules,
                Modifier.fillMaxWidth(), minLines = 3, maxLines = 8,
                label = { Text("Always through the VPN") },
                textStyle = MaterialTheme.typography.bodyMedium.copy(fontFamily = FontFamily.Monospace),
            )

            HorizontalDivider()

            Text("Country lists", style = MaterialTheme.typography.titleMedium)
            Text(
                "Version ${vm.geoTag}. Source: github.com/Chocolate4U/Iran-v2ray-rules. " +
                    "Updates are checked against the checksum published for each file and only happen when you tap the button.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                Button(onClick = vm::updateGeo, enabled = !vm.geoBusy) { Text("Update") }
                Spacer(Modifier.size(8.dp))
                OutlinedButton(onClick = openLists) { Text("View IPs and sites") }
                if (vm.geoBusy) {
                    Spacer(Modifier.size(12.dp))
                    CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
                }
            }
            Spacer(Modifier.size(24.dp))
        }
    }
}
