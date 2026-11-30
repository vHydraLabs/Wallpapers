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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import studio.wallpapers.glass.FrostedBackdrop
import studio.wallpapers.glass.Backdrop
import studio.wallpapers.glass.LocalSurfaceInk

@Composable
internal fun ExpressiveSurface(
    scene: Backdrop, modifier: Modifier, onClick: (() -> Unit)?, content: @Composable BoxScope.() -> Unit
) {
    val context = LocalContext.current
    val button = onClick != null
    // Android 14 exposes the Material dynamic color roles directly, including dark surfaces.
    val container = Color(context.getColor(if (button) android.R.color.system_secondary_container_dark
        else android.R.color.system_surface_container_high_dark))
    val ink = Color(context.getColor(if (button) android.R.color.system_on_secondary_container_dark
        else android.R.color.system_on_surface_dark))
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val progress = animateFloatAsState(if (pressed) 1f else 0f, spring(
        dampingRatio = ExpressiveMotionTokens.SpringFastSpatialDamping,
        stiffness = ExpressiveMotionTokens.SpringFastSpatialStiffness
    ), label = "Expressive button shape")
    Box(modifier.graphicsLayer {
        val radius = if (button) {
            val full = size.minDimension / 2
            full + (8.dp.toPx() - full) * progress.value.coerceIn(0f, 1f)
        } else 28.dp.toPx()
        shape = RoundedCornerShape(radius.toDp())
        clip = true
    }.then(if (onClick == null) Modifier else Modifier.clickable(
        interactionSource = interaction, indication = null, role = Role.Button, onClick = onClick
    )), contentAlignment = Alignment.Center) {
        FrostedBackdrop(scene, radius = 12.dp, tint = container, opacity = .78f)
        Spacer(Modifier.matchParentSize().drawBehind {
            drawRect(ink.copy(alpha = .10f * progress.value.coerceIn(0f, 1f)))
        })
        CompositionLocalProvider(LocalSurfaceInk provides ink) { content() }
    }
}
