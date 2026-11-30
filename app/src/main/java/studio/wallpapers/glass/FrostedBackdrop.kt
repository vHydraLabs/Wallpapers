package studio.wallpapers.glass

import android.graphics.RenderEffect
import android.graphics.Shader
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp

/** Draw a live, overscanned Gaussian blur behind the surface's sharp foreground. */
@Composable
internal fun BoxScope.FrostedBackdrop(scene: Backdrop, radius: Dp, tint: Color, opacity: Float) {
    val pixels = with(LocalDensity.current) { radius.toPx() }
    val padding = kotlin.math.ceil(2 * pixels).toInt()
    val hardware = LocalView.current.isHardwareAccelerated
    val effect = remember(pixels, hardware) {
        if (hardware) RenderEffect.createBlurEffect(pixels, pixels, Shader.TileMode.CLAMP).asComposeRenderEffect()
        else null
    }
    var origin by remember { mutableStateOf(Offset.Zero) }
    Box(Modifier.matchParentSize().onGloballyPositioned { origin = it.positionInRoot() }) {
        if (effect != null) {
            Spacer(Modifier.matchParentSize().layout { measurable, bounds ->
                val layer = measurable.measure(Constraints.fixed(bounds.maxWidth + padding * 2, bounds.maxHeight + padding * 2))
                layout(bounds.maxWidth, bounds.maxHeight) { layer.place(-padding, -padding) }
            }.graphicsLayer { renderEffect = effect }.drawBehind {
                val offset = scene.origin - origin
                translate(offset.x + padding, offset.y + padding) { drawLayer(scene.layer) }
            })
        }
        Spacer(Modifier.matchParentSize().drawBehind {
            drawRect(tint.copy(alpha = if (effect == null) 1f else opacity))
        })
    }
}
