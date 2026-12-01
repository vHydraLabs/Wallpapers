package studio.wallpapers.ui

import android.R.color as AndroidColor
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.colorResource
import studio.wallpapers.data.AppearanceSettings
import studio.wallpapers.data.SurfaceStyle
import studio.wallpapers.glass.LocalAppearance

@Immutable
internal data class ControlColors(
    val canvas: Color, val panel: Color, val text: Color, val secondaryText: Color,
    val primary: Color, val onPrimary: Color, val tonal: Color, val onTonal: Color
)

private val glass = ControlColors(Night, Night, Ink, Muted, Ink, Night, Night, Ink)
internal val LocalControls = staticCompositionLocalOf { glass }

@Composable
internal fun ControlTheme(appearance: AppearanceSettings, content: @Composable () -> Unit) {
    val dark = isSystemInDarkTheme()
    val colors = when (appearance.style) {
        SurfaceStyle.LIQUID_GLASS -> glass
        SurfaceStyle.MATERIAL_EXPRESSIVE -> dynamicControls(dark)
        SurfaceStyle.XIAOMI_HYPEROS -> if (dark) ControlColors(
            Color(0xff101113), Color(0xff242629), Color(0xfff5f6f8), Color(0xffb4b7bf),
            Color(0xffa8c9ff), Color(0xff102b53), Color(0xff373b42), Color(0xfff3f5f9)
        ) else ControlColors(
            Color(0xfff2f3f6), Color(0xfffafbfe), Color(0xff17191d), Color(0xff50555f),
            Color(0xff245fc5), Color.White, Color(0xffe4e7ee), Color(0xff23262c)
        )
    }
    CompositionLocalProvider(LocalAppearance provides appearance, LocalControls provides colors, content = content)
}

// Framework roles follow Android's wallpaper palette, user color choice, contrast and UI mode.
@Composable
private fun dynamicControls(dark: Boolean) = ControlColors(
    colorResource(if (dark) AndroidColor.system_surface_dark else AndroidColor.system_surface_light),
    colorResource(if (dark) AndroidColor.system_surface_container_high_dark else AndroidColor.system_surface_container_high_light),
    colorResource(if (dark) AndroidColor.system_on_surface_dark else AndroidColor.system_on_surface_light),
    colorResource(if (dark) AndroidColor.system_on_surface_variant_dark else AndroidColor.system_on_surface_variant_light),
    colorResource(if (dark) AndroidColor.system_primary_dark else AndroidColor.system_primary_light),
    colorResource(if (dark) AndroidColor.system_on_primary_dark else AndroidColor.system_on_primary_light),
    colorResource(if (dark) AndroidColor.system_secondary_container_dark else AndroidColor.system_secondary_container_light),
    colorResource(if (dark) AndroidColor.system_on_secondary_container_dark else AndroidColor.system_on_secondary_container_light)
)
