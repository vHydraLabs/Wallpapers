package studio.wallpapers.ui

import studio.wallpapers.glass.LocalSurfaceInk
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.BasicText
import androidx.compose.animation.core.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import kotlin.math.roundToInt
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.*
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.*
import androidx.compose.ui.text.style.*
import androidx.compose.ui.unit.*

val Ink = Color(0xfff5f5f5)
val Muted = Color(0xffb8b8b8)
val Night = Color(0xff111111)

@Composable
fun Label(text: String, size: TextUnit = 16.sp, color: Color = LocalSurfaceInk.current.takeOrElse { Ink }, weight: FontWeight = FontWeight.Medium,
          modifier: Modifier = Modifier, maxLines: Int = 1, shadow: Boolean = false) {
    BasicText(text, modifier, style = TextStyle(color = color, fontSize = size, fontWeight = weight,
        textAlign = TextAlign.Center, shadow = if (shadow) Shadow(Color.Black.copy(alpha = .62f), Offset(0f,1f),5f) else null),
        maxLines = maxLines, overflow = TextOverflow.Ellipsis)
}

enum class Symbol { Plus, Close, Check, Pencil, Lock, Home, Photos, Both, Adjust }

@Composable
fun Glyph(icon: Symbol, label: String? = null, size: Dp = 22.dp, tint: Color = LocalSurfaceInk.current.takeOrElse { Ink }) {
    Canvas(Modifier.size(size).then(if (label != null) Modifier.semantics { contentDescription = label } else Modifier)) {
        val unit = this.size.minDimension / 24
        scale(unit, Offset.Zero) {
            val stroke = Stroke(width = 1.65f, cap = StrokeCap.Round, join = StrokeJoin.Round)
            fun line(x: Int, y: Int, xx: Int, yy: Int) = drawLine(tint, Offset(x.toFloat(),y.toFloat()),
                Offset(xx.toFloat(),yy.toFloat()), stroke.width, StrokeCap.Round)
            fun rect(x: Float,y: Float,w: Float,h: Float,r: Float) =
                drawRoundRect(tint,Offset(x,y),Size(w,h),CornerRadius(r),style=stroke)
            when (icon) {
                Symbol.Adjust -> {
                    line(3,7,8,7); line(14,7,21,7); drawCircle(tint,3f,Offset(11f,7f),style=stroke)
                    line(3,17,12,17); line(18,17,21,17); drawCircle(tint,3f,Offset(15f,17f),style=stroke)
                }
                Symbol.Plus -> { line(12,4,12,20); line(4,12,20,12) }
                Symbol.Close -> { line(6,6,18,18); line(18,6,6,18) }
                Symbol.Check -> { line(4,12,10,18); line(10,18,21,6) }
                Symbol.Pencil -> {
                    drawPath(Path().apply { moveTo(4f,20f); lineTo(5.2f,15.2f); lineTo(16.2f,4.2f)
                        quadraticBezierTo(17.6f,2.8f,19f,4.2f); lineTo(20f,5.2f); quadraticBezierTo(21.3f,6.5f,20f,8f)
                        lineTo(8.5f,19f); close() },tint,style=stroke)
                    line(15,6,18,9)
                }
                Symbol.Lock -> { rect(5.3f,10f,13.4f,11f,2.8f); drawArc(tint,180f,180f,false,Offset(8f,3f),Size(8f,12f),style=stroke) }
                Symbol.Home -> { line(2,11,12,3); line(12,3,22,11); line(5,10,5,20); line(5,20,19,20); line(19,20,19,10) }
                Symbol.Both, Symbol.Photos -> { rect(7.5f,2.5f,13f,17f,3f); line(4,7,4,19); line(4,20,6,22); line(6,22,16,22)
                    if (icon == Symbol.Photos) { line(9,15,13,11); line(13,11,19,16); drawCircle(tint,1.4f,Offset(16f,7f)) } }
            }
        }
    }
}

/** Quiet ambient surface for the collection when there is no image behind it. */
@Composable
fun Ambient(modifier: Modifier = Modifier) {
    Canvas(modifier) {
        val w = size.width
        val h = size.height
        drawRect(Night)
        drawRect(Brush.radialGradient(listOf(Color(0xff393939), Color.Transparent),Offset(w*.20f,h*.41f),w*1.15f))
        drawRect(Brush.radialGradient(listOf(Color(0xff353535), Color.Transparent),Offset(w*.94f,h*.67f),w*.86f))
        for (i in 0..11) {
            val t = i / 11f
            val path = Path().apply {
                moveTo(-.1f*w,h*(.57f+t*.19f))
                cubicTo(w*.32f,h*(.64f+t*.22f),w*.53f,h*(.28f+t*.15f),w*1.13f,h*(.34f+t*.09f))
            }
            drawPath(path,Color(0xffbebebe).copy(alpha=.023f + .014f*t),style=Stroke(.8.dp.toPx()))
        }
    }
}


// Placement changes as the control rises, so its lens continues to sample the correct scene location.
@Composable
internal fun Modifier.revealControl(distance: Dp): Modifier {
    val progress = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        progress.animateTo(1f, tween(320, easing = FastOutSlowInEasing))
    }
    return offset { IntOffset(0, (distance.toPx() * (1f - progress.value)).roundToInt()) }
        .graphicsLayer { alpha = progress.value }
}
