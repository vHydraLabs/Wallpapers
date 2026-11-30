package studio.wallpapers.glass

import android.graphics.RenderEffect
import android.graphics.RuntimeShader
import androidx.compose.animation.core.*
import kotlinx.coroutines.Job
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.*
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.drawscope.*
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.graphics.asAndroidPath
import kotlin.math.ceil
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.min

val LocalAppearance = compositionLocalOf { studio.wallpapers.data.AppearanceSettings() }

class Backdrop(val layer: GraphicsLayer) {
    var origin by mutableStateOf(Offset.Zero)
}

@Composable
fun rememberBackdrop(): Backdrop {
    val layer = rememberGraphicsLayer()
    return remember(layer) { Backdrop(layer) }
}

/** Record only the scene. Optical controls are siblings, so a lens never samples itself. */
fun Modifier.capture(scene: Backdrop) = onGloballyPositioned { scene.origin = it.positionInRoot() }
    .drawWithContent {
        scene.layer.record { this@drawWithContent.drawContent() }
        drawLayer(scene.layer)
    }

data class GlassMaterial(
    val refraction: Float = .64f,
    val curvature: Dp = 26.dp,
    val reflections: Float = .85f,
    val transmission: Float = .86f,
    val edgeLight: Float = .68f,
    val blur: Dp = 0.dp,
    val distortion: Float = .9f
)

private const val OPTICS = """
uniform shader scene;
uniform float2 extent;
uniform float radius;
uniform float density;
uniform float edgeWidth;
uniform float4 material;
uniform float2 optics;
uniform float2 light;
uniform float3 contact;
uniform float margin;
uniform float4 pull; // Corner quadrant (±1, ±1) and displacement in pixels.

half4 main(float2 pixel) {
    float2 p = pixel - margin;
    float2 anchor = extent*0.5 + pull.xy*(extent*0.5 - radius*0.29289322);
    float reach = min(32.0*density, min(extent.x,extent.y)*0.48);
    float influence = 1.0-smoothstep(0.0, max(1.0,reach), length(p-anchor));
    float2 side = (p - extent*0.5)*pull.xy;
    influence *= smoothstep(0.0, max(1.0,reach*0.38), min(side.x,side.y));
    float2 local = p - pull.zw*influence - extent*0.5;
    float2 q = abs(local) - (extent * 0.5 - radius);
    float2 outside = max(q, 0.0);
    float corner = length(outside);
    float d = corner + min(max(q.x, q.y), 0.0) - radius;
    float coverage = clamp(0.5 - d, 0.0, 1.0);
    if (coverage <= 0.0) return half4(0.0);
    float2 axis = q.x > q.y ? float2(1,0) : float2(0,1);
    float2 n = sign(local) * (corner > 0.001 ? outside/max(corner,0.001) : axis);
    float band = min(radius, edgeWidth*density);
    float rim = clamp(1.0 + d/max(band,1.0), 0.0, 1.0);
    float slope = rim*rim;
    float2 surface = (p-extent*0.5) / max(extent*0.5,float2(1.0));
    float2 uv = p - n*slope*band*material.x*optics.y
                  - surface*band*0.21*material.x*optics.y;
    float2 lo = float2(0.5);
    float2 hi = max(lo, extent + 2.0*margin - lo);
    uv += margin;
    half4 source = scene.eval(clamp(uv,lo,hi));
    if (optics.x > 0.0) {
        float2 b = float2(optics.x);
        source = 0.62*source + 0.19*(scene.eval(clamp(uv+b,lo,hi)) + scene.eval(clamp(uv-b,lo,hi)));
    }
    // A shared photo may temporarily be drawn in the navigation overlay.
    // Preserve transparency in the captured scene, including partially covered edge pixels.
    if (source.a <= 0.0) return half4(0.0);
    float3 c = float3(source.rgb) / max(float(source.a), 0.0001);
    float lum = dot(float3(c),float3(0.2126,0.7152,0.0722));
    float2 toFinger = contact.xy - p;
    float distance2 = dot(toFinger,toFinger);
    float spread = clamp(radius*0.68, 9.0*density, 20.0*density);
    float nearby = exp(-distance2/(2.0*spread*spread))*contact.z;
    float2 direction = normalize(toFinger + light*(9.0*density) + float2(0.001));
    float ambient = pow(max(0.0,dot(n,normalize(light))),6.0);
    float moving = pow(max(0.0,dot(n,-direction)),3.0);
    float line = exp(-abs(d + 0.65*density)/max(density,1.0));
    float highlight = (line*material.w + slope*0.28) *
        (0.075*ambient + nearby*(0.18 + 0.37*moving))*material.y;
    highlight += (0.009*ambient*slope + nearby*0.095)*material.y;
    float3 glass = mix(float3(0.22),float3(c),material.z);
    glass *= 1.0 - 0.40*smoothstep(0.38,0.96,lum);
    glass += (1.0-glass)*highlight*(0.60+0.40*lum);
    float alpha = coverage * float(source.a);
    return half4(half3(glass * alpha), half(alpha));
}
"""

@Composable
fun LiquidGlass(
    scene: Backdrop, modifier: Modifier = Modifier, material: GlassMaterial = GlassMaterial(),
    onClick: (() -> Unit)? = null, followsFinger: Boolean = true, content: @Composable BoxScope.() -> Unit
) {
    val tuning = LocalAppearance.current
    val refraction = material.refraction * tuning.intensity / 100f
    var origin by remember { mutableStateOf(Offset.Zero) }
    val interaction = remember { MutableInteractionSource() }
    var pressed by remember { mutableStateOf(false) }
    var fingerPosition by remember { mutableStateOf(Offset.Zero) }
    val lightLevel = animateFloatAsState(if (pressed) 1f else 0f, tween(if (pressed) 90 else 235), label = "Contact light")
    var stretch by remember { mutableStateOf(Offset.Zero) }
    var quadrant by remember { mutableStateOf(Offset(1f, -1f)) }
    val hardware = LocalView.current.isHardwareAccelerated
    val shader = remember(hardware) { if (hardware) runCatching { RuntimeShader(OPTICS) }.getOrNull() else null }
    val shape = RoundedCornerShape(material.curvature)
    // Layout, hit target, and label stay still. Only the surface near the captured corner bends.
    val draggable = onClick != null
    Box(modifier.onGloballyPositioned { origin = it.positionInRoot() }
        .pointerInput(draggable, followsFinger) {
            if (!followsFinger) return@pointerInput
            coroutineScope {
                var returning: Job? = null
                val limit = 3.5.dp.toPx()
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                    returning?.cancel()
                    val nextCorner = Offset(if (down.position.x < size.width / 2f) -1f else 1f,
                        if (down.position.y < size.height / 2f) -1f else 1f)
                    val start = if (nextCorner == quadrant) stretch else Offset.Zero
                    quadrant = nextCorner
                    stretch = start
                    fingerPosition = down.position
                    pressed = true
                    var dragged = false
                    try {
                        while (true) {
                            val event = awaitPointerEvent(PointerEventPass.Initial)
                            val finger = event.changes.firstOrNull { it.id == down.id } ?: break
                            fingerPosition = finger.position
                            val delta = finger.position - down.position
                            val distance = delta.getDistance()
                            if (distance > viewConfiguration.touchSlop) dragged = true
                            if (draggable && dragged) finger.consume()
                            if (!finger.pressed) break
                            val pull = start + delta * (limit / (limit / .22f + distance))
                            stretch = pull * (limit / pull.getDistance().coerceAtLeast(limit))
                        }
                    } finally {
                        pressed = false
                        if (stretch != Offset.Zero) {
                            val from = stretch
                            returning = launch {
                                Animatable(from, Offset.VectorConverter).animateTo(
                                    Offset.Zero, spring(dampingRatio = 1f, stiffness = 460f)
                                ) { stretch = value }
                            }
                        }
                    }
                }
            }
        }.then(
            if (onClick != null) Modifier.clickable(interactionSource = interaction, indication = null,
                role = Role.Button, onClick = onClick) else Modifier
        ), contentAlignment = Alignment.Center, propagateMinConstraints = true) {
        // Give the optical layer room to paint an outward pull without changing measured bounds.
        val overscan = Modifier.layout { measurable, bounds ->
            val pad = 5.dp.roundToPx()
            val w = bounds.maxWidth
            val h = bounds.maxHeight
            val surface = measurable.measure(Constraints.fixed(w + 2*pad, h + 2*pad))
            layout(w, h) { surface.place(-pad, -pad) }
        }
        val opticalLayer = if (shader == null) Modifier else Modifier.graphicsLayer {
            val pad = 5.dp.roundToPx().toFloat()
            val width = size.width - 2*pad
            val height = size.height - 2*pad
            if (width > 0 && height > 0) {
                val radius = min(material.curvature.toPx(), min(width, height) / 2)
                shader.setFloatUniform("extent", width, height)
                shader.setFloatUniform("margin", pad)
                shader.setFloatUniform("pull", quadrant.x, quadrant.y, stretch.x, stretch.y)
                shader.setFloatUniform("density", density)
                shader.setFloatUniform("edgeWidth", tuning.edgeDp.toFloat())
                shader.setFloatUniform("radius", radius)
                shader.setFloatUniform("material", refraction, material.reflections, material.transmission, material.edgeLight)
                shader.setFloatUniform("optics", material.blur.toPx(), material.distortion)
                shader.setFloatUniform("light", -.72f, -.85f)
                val finger = nearestSurfacePoint(fingerPosition, width, height, radius)
                shader.setFloatUniform("contact", finger.x, finger.y, lightLevel.value)
                renderEffect = RenderEffect.createRuntimeShaderEffect(shader, "scene").asComposeRenderEffect()
            }
        }
        Spacer(Modifier.matchParentSize().then(overscan).then(opticalLayer).drawWithCache {
            val pad = 5.dp.roundToPx().toFloat()
            val w = size.width - 2*pad
            val h = size.height - 2*pad
            val radius = min(material.curvature.toPx(), min(w, h) / 2)
            val base = Path().apply { addRoundRect(RoundRect(Rect(0f, 0f, w, h), CornerRadius(radius))) }
            val outline = if (shader == null) elasticOutline(base, 2.dp.toPx()) else emptyList()
            val warped = Path()
            val zones = if (shader == null) (1..4).map { i ->
                val inset = min(i * tuning.edgeDp.dp.toPx() * .15f, min(w,h) * .09f)
                Path().apply { addRoundRect(RoundRect(Rect(inset, inset, w-inset, h-inset),
                    CornerRadius(maxOf(0f, radius-inset)))) }
            } else emptyList()
            onDrawBehind {
                val delta = scene.origin - origin
                translate(pad, pad) {
                    fun DrawScope.sample() = translate(delta.x, delta.y) { drawLayer(scene.layer) }
                    if (shader != null) {
                        sample()
                    } else {
                        val boundary = if (stretch == Offset.Zero) base else {
                            warped.reset()
                            val anchor = Offset(w*.5f + quadrant.x*(w*.5f-radius*.29289322f),
                                h*.5f + quadrant.y*(h*.5f-radius*.29289322f))
                            val reach = min(32.dp.toPx(), min(w,h)*.48f).coerceAtLeast(1f)
                            outline.forEachIndexed { index, point ->
                                val t = ((point-anchor).getDistance()/reach).coerceIn(0f,1f)
                                val side = min((point.x-w/2)*quadrant.x, (point.y-h/2)*quadrant.y)
                                val v = (side / maxOf(1f, reach*.38f)).coerceIn(0f, 1f)
                                val weight = (1f - t*t*(3f-2f*t)) * v*v*(3f-2f*v)
                                val moved = point + stretch*weight
                                if (index == 0) warped.moveTo(moved.x,moved.y) else warped.lineTo(moved.x,moved.y)
                            }
                            warped.close()
                            warped
                        }
                        clipPath(boundary) {
                            val pivot = Offset(w/2, h/2)
                            scale(1f + refraction*.14f, pivot) { sample() }
                            zones.forEachIndexed { index, path ->
                                clipPath(path) { scale(1f + (.10f-.023f*index)*refraction, pivot) { sample() } }
                            }
                            drawRect(Color(0xff474747).copy(alpha = 1f-material.transmission))
                            val glow = lightLevel.value
                            if (glow > .001f) {
                                drawRect(androidx.compose.ui.graphics.Brush.radialGradient(
                                    listOf(Color.White.copy(alpha = .14f*glow*material.reflections), Color.Transparent),
                                    center = nearestSurfacePoint(fingerPosition,w,h,radius), radius = 21.dp.toPx()))
                            }
                            drawPath(boundary, Color.White.copy(alpha = .08f*material.edgeLight),
                                style = Stroke(1.dp.toPx()))
                        }
                    }
                }
            }
        })
        Box(Modifier.clip(shape), contentAlignment = Alignment.Center, content = content)
    }
}

private fun nearestSurfacePoint(point: Offset, width: Float, height: Float, radius: Float): Offset {
    val core = Offset(point.x.coerceIn(radius, width-radius), point.y.coerceIn(radius,height-radius))
    val vector = point-core
    val distance = vector.getDistance()
    return if (distance > radius) core + vector*(radius/distance) else point
}

private fun elasticOutline(base: Path, spacing: Float): List<Offset> {
    val measure = android.graphics.PathMeasure(base.asAndroidPath(), true)
    val count = ceil(measure.length/spacing).toInt().coerceAtLeast(8)
    val pos = FloatArray(2)
    return List(count) { i ->
        measure.getPosTan(measure.length*i/count, pos, null)
        Offset(pos[0], pos[1])
    }
}
