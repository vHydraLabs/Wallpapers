package studio.wallpapers.glass

import androidx.compose.foundation.layout.BoxScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import studio.wallpapers.data.SurfaceStyle
import studio.wallpapers.material.ExpressiveSurface
import studio.wallpapers.hyperos.HyperSurface

internal val LocalSurfaceInk = staticCompositionLocalOf { Color.Unspecified }

@Composable
internal fun AppSurface(
    scene: Backdrop, modifier: Modifier = Modifier, material: GlassMaterial = GlassMaterial(),
    onClick: (() -> Unit)? = null, followsFinger: Boolean = true, primary: Boolean = false,
    content: @Composable BoxScope.() -> Unit
) {
    when (LocalAppearance.current.style) {
        SurfaceStyle.LIQUID_GLASS -> LiquidGlass(scene, modifier, material, onClick, followsFinger, content)
        SurfaceStyle.MATERIAL_EXPRESSIVE -> ExpressiveSurface(scene, modifier, onClick, primary, content)
        SurfaceStyle.XIAOMI_HYPEROS -> HyperSurface(scene, modifier, onClick, primary, content)
    }
}
