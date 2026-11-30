package studio.wallpapers.hyperos

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.isSpecified
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import studio.wallpapers.glass.Backdrop
import studio.wallpapers.glass.FrostedBackdrop
import studio.wallpapers.glass.LocalSurfaceInk

internal val HyperAccent = Color(0xffa7c5f4)
private val Graphite = Color(0xff272729)
private val Panel = Color(0xff1e1e20)

@Composable
internal fun HyperSurface(
    scene: Backdrop, modifier: Modifier, onClick: (() -> Unit)?, content: @Composable BoxScope.() -> Unit
) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val pressure = animateFloatAsState(if (pressed) 1f else 0f,
        spring(dampingRatio = 1f, stiffness = 620f), label = "HyperOS touch")
    var contact by remember { mutableStateOf(Offset.Unspecified) }
    val isButton = onClick != null
    val shape = RoundedCornerShape(if (isButton) 16.dp else 24.dp)
    val touch = if (onClick == null) Modifier else Modifier.pointerInput(Unit) {
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
            contact = down.position
            do {
                val pointer = awaitPointerEvent(PointerEventPass.Initial).changes.firstOrNull { it.id == down.id } ?: break
                contact = pointer.position
            } while (pointer.pressed)
        }
    }.clickable(interactionSource = interaction, indication = null, role = Role.Button, onClick = onClick)
    Box(modifier.then(touch).graphicsLayer {
        scaleX = 1f - .035f * pressure.value
        scaleY = scaleX
        this.shape = shape
        clip = true
    }.border(.5.dp, Color.White.copy(alpha = .09f), shape), contentAlignment = Alignment.Center) {
        FrostedBackdrop(scene, radius = if (isButton) 10.dp else 16.dp,
            tint = if (isButton) Graphite else Panel, opacity = if (isButton) .66f else .78f)
        if (isButton) {
            Spacer(Modifier.matchParentSize().drawWithCache {
                val reach = size.minDimension.coerceAtLeast(1f) * 1.35f
                val light = Brush.radialGradient(listOf(Color.White, Color.Transparent), center = Offset.Zero, radius = reach)
                onDrawBehind {
                    val strength = pressure.value * .20f
                    if (strength > 0f) {
                        val at = if (contact.isSpecified) contact else center
                        translate(at.x, at.y) { drawCircle(light, radius = reach, center = Offset.Zero, alpha = strength) }
                    }
                }
            })
        }
        CompositionLocalProvider(LocalSurfaceInk provides Color(0xfff6f5f3)) { content() }
    }
}
