package studio.wallpapers.glass

import android.graphics.RenderEffect
import android.graphics.RuntimeShader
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
import androidx.compose.ui.graphics.toArgb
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
internal fun BoxScope.FrostedBackdrop(scene: Backdrop, radius: Dp, tint: Color, opacity: Float,
                                     adaptToContent: Boolean = false) {
    val pixels = with(LocalDensity.current) { radius.toPx() }
    val padding = kotlin.math.ceil(2 * pixels).toInt()
    val hardware = LocalView.current.isHardwareAccelerated
    val softLight = remember(hardware,adaptToContent,tint,opacity) {
        if (!hardware || !adaptToContent) null else runCatching {
            val shader = RuntimeShader(SoftLightShader)
            shader.setColorUniform("tint",tint.toArgb())
            shader.setFloatUniform("density",opacity)
            RenderEffect.createRuntimeShaderEffect(shader,"behind")
        }.getOrNull()
    }
    val effect = remember(pixels, hardware,softLight) {
        if (!hardware) null else {
            val blur = RenderEffect.createBlurEffect(pixels, pixels, Shader.TileMode.CLAMP)
            (if (softLight != null) RenderEffect.createChainEffect(softLight,blur) else blur).asComposeRenderEffect()
        }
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
        if (softLight == null) Spacer(Modifier.matchParentSize().drawBehind {
            drawRect(tint.copy(alpha = if (effect == null) 1f else opacity))
        })
    }
}

// Increase diffusion over dark-on-light or light-on-dark details while retaining local hue.
internal const val SoftLightShader = """
uniform shader behind;
layout(color) uniform half4 tint;
uniform float density;
half4 main(float2 p) {
    half4 pixel = behind.eval(p);
    half3 back = mix(tint.rgb, pixel.rgb / max(pixel.a, 0.001), pixel.a);
    half3 weights = half3(0.2126, 0.7152, 0.0722);
    float difference = abs(dot(tint.rgb - back, weights));
    float veil = clamp(density - 0.13 + 0.33 * difference, 0.0, 1.0);
    return half4(mix(back, tint.rgb, veil), 1.0);
}
"""
