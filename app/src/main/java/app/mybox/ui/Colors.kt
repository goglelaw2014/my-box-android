package app.mybox.ui

import android.graphics.Color as AColor
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import app.mybox.R

/** Every colour that can be customised, grouped by design. [default] is 0xAARRGGBB. */
enum class ColorRole(val design: Design, val label: String, val default: Long) {


    V2_BG(Design.V2BOX, "Background", 0xFF0B1528),
    V2_NAV(Design.V2BOX, "Bottom bar", 0xFF09111F),
    V2_CARD(Design.V2BOX, "Cards", 0xFF121F38),
    V2_ACCENT(Design.V2BOX, "Accent (ring, switch, download)", 0xFF12C8E6),
    V2_GOOD(Design.V2BOX, "Online / upload / connected", 0xFF2DE0A5),
    V2_TEXT(Design.V2BOX, "Text", 0xFFE8EEF8),
    V2_MUTED(Design.V2BOX, "Secondary text and icons", 0xFFAEBFD8),
    V2_BAD(Design.V2BOX, "Offline server / disconnect", 0xFFFF6B6B),

    MAP_BG(Design.MAP, "Background", 0xFF0B1020),
    MAP_SHEET(Design.MAP, "Bottom sheet", 0xFF141B33),
    MAP_DOTS(Design.MAP, "Map dots", 0xFF2A3563),
    MAP_ACCENT(Design.MAP, "Accent (pin, buttons)", 0xFF7C8CFF),
    MAP_TEXT(Design.MAP, "Text", 0xFFE4E8F5),
    MAP_MUTED(Design.MAP, "Secondary text and icons", 0xFFACB7D8),
    MAP_GOOD(Design.MAP, "Online ping", 0xFF5CF0A8),
    MAP_BAD(Design.MAP, "Offline server", 0xFFFF6B6B),

}

/** A named set of colours for one design. An empty [colors] map means "back to the default". */
class ColorPreset(val name: String, val colors: Map<ColorRole, Long>)

val COLOR_PRESETS: Map<Design, List<ColorPreset>> = mapOf(
    Design.V2BOX to listOf(
        ColorPreset("Aurora Cyan (default)", emptyMap()),
        ColorPreset("Violet Glass", mapOf(
            ColorRole.V2_BG to 0xFF0E0A1F, ColorRole.V2_NAV to 0xFF090616,
            ColorRole.V2_CARD to 0xFF1D153D, ColorRole.V2_ACCENT to 0xFFA78BFA,
            ColorRole.V2_GOOD to 0xFF34D399, ColorRole.V2_TEXT to 0xFFF1EEFF,
            ColorRole.V2_MUTED to 0xFF9F96C8, ColorRole.V2_BAD to 0xFFFB7185,
        )),
        ColorPreset("Emerald Frost", mapOf(
            ColorRole.V2_BG to 0xFF061914, ColorRole.V2_NAV to 0xFF04110E,
            ColorRole.V2_CARD to 0xFF0F2D24, ColorRole.V2_ACCENT to 0xFF2DD4BF,
            ColorRole.V2_GOOD to 0xFF4ADE80, ColorRole.V2_TEXT to 0xFFE6FAF4,
            ColorRole.V2_MUTED to 0xFF84B5A7, ColorRole.V2_BAD to 0xFFFF6B6B,
        )),
        ColorPreset("Rose Quartz", mapOf(
            ColorRole.V2_BG to 0xFF1B0B16, ColorRole.V2_NAV to 0xFF12070F,
            ColorRole.V2_CARD to 0xFF2E1426, ColorRole.V2_ACCENT to 0xFFF472B6,
            ColorRole.V2_GOOD to 0xFF34D399, ColorRole.V2_TEXT to 0xFFFDF2F8,
            ColorRole.V2_MUTED to 0xFFC093AC, ColorRole.V2_BAD to 0xFFFF6B6B,
        )),
        ColorPreset("Amber Night", mapOf(
            ColorRole.V2_BG to 0xFF161108, ColorRole.V2_NAV to 0xFF0F0B05,
            ColorRole.V2_CARD to 0xFF292011, ColorRole.V2_ACCENT to 0xFFFBBF24,
            ColorRole.V2_GOOD to 0xFF4ADE80, ColorRole.V2_TEXT to 0xFFFEF7E6,
            ColorRole.V2_MUTED to 0xFFB8A682, ColorRole.V2_BAD to 0xFFFF6B6B,
        )),
    ),
    Design.MAP to listOf(
        ColorPreset("Midnight (default)", emptyMap()),
        ColorPreset("Daylight", mapOf(
            ColorRole.MAP_BG to 0xFFF4F6FB, ColorRole.MAP_SHEET to 0xFFFFFFFF,
            ColorRole.MAP_DOTS to 0xFFC5CCE3, ColorRole.MAP_ACCENT to 0xFF4F5BFF,
            ColorRole.MAP_TEXT to 0xFF161A33, ColorRole.MAP_MUTED to 0xFF6B7394,
            ColorRole.MAP_GOOD to 0xFF15803D, ColorRole.MAP_BAD to 0xFFDC2626,
        )),
        ColorPreset("Mint", mapOf(
            ColorRole.MAP_BG to 0xFFEAF6F1, ColorRole.MAP_SHEET to 0xFFFFFFFF,
            ColorRole.MAP_DOTS to 0xFFB7DCCD, ColorRole.MAP_ACCENT to 0xFF0F9D7A,
            ColorRole.MAP_TEXT to 0xFF10281F, ColorRole.MAP_MUTED to 0xFF5B7A6E,
            ColorRole.MAP_GOOD to 0xFF0F9D7A, ColorRole.MAP_BAD to 0xFFD9435A,
        )),
    ),
)

/**
 * Global colour table. Reads go through a snapshot state map, so any composable or draw block that
 * reads a colour redraws as soon as the user changes it.
 */
object AppColors {
    val overrides = mutableStateMapOf<String, Int>()

    operator fun get(role: ColorRole): Color = Color(overrides[role.name] ?: role.default.toInt())

    fun isCustom(role: ColorRole) = overrides.containsKey(role.name)

    /** The user's colour if they set one, otherwise [fallback] (used by Classic's dynamic theme). */
    fun orElse(role: ColorRole, fallback: Color): Color = overrides[role.name]?.let { Color(it) } ?: fallback
}

// =================================================================================================
// Editor screen
// =================================================================================================

private val PRESETS = listOf(
    0xFF5CF0A8, 0xFF2DD4BF, 0xFF38BDF8, 0xFF3B6BFF, 0xFF7C8CFF, 0xFFA78BFA, 0xFFF472B6, 0xFFFF6B6B,
    0xFFFB923C, 0xFFE8C547, 0xFFC8F169, 0xFFFFFFFF, 0xFFDDEBE3, 0xFF8E98BD, 0xFF2A3563, 0xFF141B33,
    0xFF0B1020, 0xFF0A0F0D, 0xFF1A1A1A, 0xFFF2EFE6,
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ColorsScreen(vm: MainViewModel, onBack: () -> Unit) {
    var design by remember { mutableStateOf(Design.from(vm.design)) }
    var editing by remember { mutableStateOf<ColorRole?>(null) }
    val roles = ColorRole.entries.filter { it.design == design }

    Scaffold(
        containerColor = Color.Transparent,
        topBar = {
            TopAppBar(
                title = { Text(tr(R.string.settings_colors)) },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent),
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, tr(R.string.back)) } },
                actions = {
                    TextButton(onClick = { vm.resetColors(design); vm.resetGlass(); editing = null }) { Text("Reset all") }
                },
            )
        },
    ) { pad ->
        Column(Modifier.padding(pad).fillMaxSize()) {
            LazyRow(
                contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                items(Design.entries.toList()) { d ->
                    FilterChip(design == d, { design = d; editing = null }, label = { Text(d.label) })
                }
            }
            COLOR_PRESETS[design]?.let { presets ->
                Text("Presets", Modifier.padding(start = 16.dp, top = 8.dp),
                    style = MaterialTheme.typography.labelMedium)
                LazyRow(
                    contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    items(presets) { p ->
                        FilterChip(false, { vm.applyPreset(design, p); editing = null }, label = { Text(p.name) })
                    }
                }
            }
            Text(
                "Changes apply instantly. Switch the design in Settings to see ${design.label}.",
                Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            LazyColumn(Modifier.fillMaxSize()) {
                item(key = "glass_controls") {
                    val cardTint = if (design == Design.V2BOX) AppColors[ColorRole.V2_CARD] else AppColors[ColorRole.MAP_SHEET]
                    val accentTint = if (design == Design.V2BOX) AppColors[ColorRole.V2_ACCENT] else AppColors[ColorRole.MAP_ACCENT]
                    val goodTint = if (design == Design.V2BOX) AppColors[ColorRole.V2_GOOD] else AppColors[ColorRole.MAP_GOOD]
                    val textTint = if (design == Design.V2BOX) AppColors[ColorRole.V2_TEXT] else AppColors[ColorRole.MAP_TEXT]
                    Column(
                        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)
                            .glassCard(RoundedCornerShape(18.dp), tint = cardTint, selected = true, accent = accentTint)
                            .padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            Text(tr(R.string.glass_title), Modifier.weight(1f), style = MaterialTheme.typography.titleMedium, color = textTint)
                            Text("42 ms", color = goodTint, style = MaterialTheme.typography.labelLarge, fontFamily = FontFamily.Monospace)
                        }
                        Text(tr(R.string.glass_preview), style = MaterialTheme.typography.bodySmall, color = textTint.copy(alpha = 0.75f))
                        HorizontalDivider(color = Color.White.copy(alpha = 0.12f))
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            Text(tr(R.string.glass_enable), Modifier.weight(1f), color = textTint)
                            Switch(vm.glassEnabled, vm::chooseGlassEnabled)
                        }
                        if (vm.glassEnabled) {
                            Row(Modifier.fillMaxWidth()) {
                                Text(tr(R.string.glass_blur), Modifier.weight(1f), style = MaterialTheme.typography.labelMedium, color = textTint)
                                Text("${vm.glassBlur.toInt()} dp", style = MaterialTheme.typography.labelMedium, fontFamily = FontFamily.Monospace, color = accentTint)
                            }
                            Slider(vm.glassBlur, vm::updateGlassBlur, valueRange = 0f..32f)
                            Row(Modifier.fillMaxWidth()) {
                                Text(tr(R.string.glass_transparency), Modifier.weight(1f), style = MaterialTheme.typography.labelMedium, color = textTint)
                                Text("${(vm.glassAlpha * 100).toInt()}%", style = MaterialTheme.typography.labelMedium, fontFamily = FontFamily.Monospace, color = accentTint)
                            }
                            Slider(vm.glassAlpha, vm::updateGlassAlpha, valueRange = 0.08f..0.85f)
                        }
                    }
                }
                items(roles, key = { it.name }) { role ->
                    val color = AppColors[role]
                    Column(Modifier.fillMaxWidth()) {
                        Row(
                            Modifier.fillMaxWidth()
                                .clickable { editing = if (editing == role) null else role }
                                .padding(horizontal = 16.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Box(
                                Modifier.size(32.dp).clip(CircleShape).background(color)
                                    .border(1.dp, MaterialTheme.colorScheme.outline, CircleShape),
                            )
                            Spacer(Modifier.size(14.dp))
                            Column(Modifier.weight(1f)) {
                                Text(role.label)
                                Text(hex(color) + if (AppColors.isCustom(role)) "  (custom)" else "",
                                    style = MaterialTheme.typography.labelSmall, fontFamily = FontFamily.Monospace,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            if (AppColors.isCustom(role)) {
                                TextButton(onClick = { vm.resetColor(role) }) { Text("Reset") }
                            }
                        }
                        if (editing == role) {
                            ColorPicker(role, color) { vm.setColor(role, it) }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ColorPicker(role: ColorRole, current: Color, onChange: (Color) -> Unit) {
    val hsv = remember(role) {
        FloatArray(3).also { AColor.colorToHSV(current.toArgb(), it) }
    }
    var hue by remember(role) { mutableFloatStateOf(hsv[0]) }
    var sat by remember(role) { mutableFloatStateOf(hsv[1]) }
    var value by remember(role) { mutableFloatStateOf(hsv[2]) }
    var hexText by remember(role) { mutableStateOf(hex(current)) }

    LaunchedEffect(current) {
        val currentArgb = current.toArgb()
        val pickerArgb = AColor.HSVToColor(floatArrayOf(hue, sat, value))
        if ((currentArgb and 0xFFFFFF) != (pickerArgb and 0xFFFFFF)) {
            val a = FloatArray(3)
            AColor.colorToHSV(currentArgb, a)
            hue = a[0]
            sat = a[1]
            value = a[2]
            hexText = hex(current)
        }
    }

    fun push() {
        val c = Color(AColor.HSVToColor(floatArrayOf(hue, sat, value)))
        hexText = hex(c)
        onChange(c)
    }

    Column(Modifier.padding(horizontal = 16.dp, vertical = 4.dp)) {
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(PRESETS) { p ->
                Box(
                    Modifier.size(30.dp).clip(RoundedCornerShape(8.dp)).background(Color(p))
                        .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(8.dp))
                        .clickable {
                            val c = Color(p)
                            val a = FloatArray(3)
                            AColor.colorToHSV(c.toArgb(), a)
                            hue = a[0]; sat = a[1]; value = a[2]
                            hexText = hex(c)
                            onChange(c)
                        },
                )
            }
        }
        Text("Hue", style = MaterialTheme.typography.labelSmall)
        Slider(hue, { hue = it; push() }, valueRange = 0f..360f)
        Text("Saturation", style = MaterialTheme.typography.labelSmall)
        Slider(sat, { sat = it; push() }, valueRange = 0f..1f)
        Text("Brightness", style = MaterialTheme.typography.labelSmall)
        Slider(value, { value = it; push() }, valueRange = 0f..1f)
        OutlinedTextField(
            hexText,
            { t ->
                hexText = t
                parseHex(t)?.let { c ->
                    val a = FloatArray(3)
                    AColor.colorToHSV(c.toArgb(), a)
                    hue = a[0]; sat = a[1]; value = a[2]
                    onChange(c)
                }
            },
            label = { Text("Hex") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp),
        )
    }
}

private fun hex(c: Color): String = "#%06X".format(c.toArgb() and 0xFFFFFF)

private fun parseHex(text: String): Color? {
    val t = text.trim().removePrefix("#")
    if (t.length != 6 || !t.all { it.isDigit() || it.lowercaseChar() in 'a'..'f' }) return null
    return Color(0xFF000000.toInt() or t.toInt(16))
}
