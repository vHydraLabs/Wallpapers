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
import studio.wallpapers.ui.LocalControls


@Composable
internal fun HyperSurface(
    scene: Backdrop, modifier: Modifier, onClick: (() -> Unit)?, primary: Boolean, content: @Composable BoxScope.() -> Unit
) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val pressure = animateFloatAsState(if (pressed) 1f else 0f,
        spring(dampingRatio = 1f, stiffness = 620f), label = "HyperOS touch")
    var contact by remember { mutableStateOf(Offset.Unspecified) }
    val isButton = onClick != null
    val palette = LocalControls.current
    val shape = if (isButton) RoundedCornerShape(50) else RoundedCornerShape(29.dp)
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
    }.border(.7.dp, Brush.linearGradient(listOf(Color.White.copy(alpha=.36f),
        palette.secondaryText.copy(alpha=.08f), Color.White.copy(alpha=.20f))), shape), contentAlignment = Alignment.Center) {
        FrostedBackdrop(scene, radius = if (isButton) 18.dp else 25.dp,
            tint = if (primary) palette.primary else palette.panel,
            opacity = if (primary) .94f else if (isButton) .68f else .83f, adaptToContent = !primary)
        if (isButton) {
            Spacer(Modifier.matchParentSize().drawWithCache {
                val reach = size.minDimension.coerceAtLeast(1f) * 1.35f
                val light = Brush.radialGradient(listOf(Color.White, Color.Transparent), center = Offset.Zero, radius = reach)
                onDrawBehind {
                    val strength = pressure.value * .34f
                    if (strength > 0f) {
                        val at = if (contact.isSpecified) contact else center
                        translate(at.x, at.y) { drawCircle(light, radius = reach, center = Offset.Zero, alpha = strength) }
                    }
                }
            })
        }
        CompositionLocalProvider(LocalSurfaceInk provides if (primary) palette.onPrimary else palette.text) { content() }
    }
}
