package app.mybox.ui

import android.content.Context
import android.content.res.Configuration
import android.content.res.Resources
import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.unit.LayoutDirection
import java.util.Locale

val LocalStrings = staticCompositionLocalOf<Resources> { error("LocalStrings not provided") }

@Composable
fun tr(@StringRes id: Int, vararg args: Any): String =
    if (args.isEmpty()) LocalStrings.current.getString(id) else LocalStrings.current.getString(id, *args)

fun localizedResources(ctx: Context, lang: String): Pair<Resources, LayoutDirection> {
    val locale = when (lang) {
        "fa" -> Locale("fa")
        "en" -> Locale.ENGLISH
        else -> Locale.getDefault()
    }
    val cfg = Configuration(ctx.resources.configuration)
    cfg.setLocale(locale)
    val res = ctx.createConfigurationContext(cfg).resources
    val dir = if (locale.language == "fa") LayoutDirection.Rtl else LayoutDirection.Ltr
    return res to dir
}
