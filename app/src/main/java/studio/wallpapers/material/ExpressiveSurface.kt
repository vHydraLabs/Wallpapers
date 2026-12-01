package studio.wallpapers.material

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import studio.wallpapers.ui.LocalControls
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import studio.wallpapers.glass.FrostedBackdrop
import studio.wallpapers.glass.Backdrop
import studio.wallpapers.glass.LocalSurfaceInk

@Composable
internal fun ExpressiveSurface(
    scene: Backdrop, modifier: Modifier, onClick: (() -> Unit)?, primary: Boolean, content: @Composable BoxScope.() -> Unit
) {
    val button = onClick != null
    val palette = LocalControls.current
    val container = when { primary -> palette.primary; button -> palette.tonal; else -> palette.panel }
    val ink = when { primary -> palette.onPrimary; button -> palette.onTonal; else -> palette.text }
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val progress = animateFloatAsState(if (pressed) 1f else 0f, spring(
        dampingRatio = ExpressiveMotionTokens.SpringFastSpatialDamping,
        stiffness = ExpressiveMotionTokens.SpringFastSpatialStiffness
    ), label = "Expressive button shape")
    Box(modifier.graphicsLayer {
        val radius = if (button) {
            val full = if (primary && size.width <= size.height*1.1f) 16.dp.toPx() else size.minDimension / 2
            full + (8.dp.toPx() - full) * progress.value.coerceIn(0f, 1f)
        } else 28.dp.toPx()
        shape = RoundedCornerShape(radius.toDp())
        clip = true
    }.then(if (onClick == null) Modifier else Modifier.clickable(
        interactionSource = interaction, indication = null, role = Role.Button, onClick = onClick
    )), contentAlignment = Alignment.Center) {
        FrostedBackdrop(scene, radius = if (button) 8.dp else 16.dp, tint = container,
            opacity = if (primary) .98f else if (button) .94f else .88f)
        Spacer(Modifier.matchParentSize().drawBehind {
            drawRect(ink.copy(alpha = .10f * progress.value.coerceIn(0f, 1f)))
        })
        CompositionLocalProvider(LocalSurfaceInk provides ink) { content() }
    }
}
