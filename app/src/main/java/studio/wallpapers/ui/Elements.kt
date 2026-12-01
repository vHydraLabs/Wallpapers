package studio.wallpapers.ui

import studio.wallpapers.glass.LocalSurfaceInk
import studio.wallpapers.glass.LocalAppearance
import studio.wallpapers.data.SurfaceStyle
import studio.wallpapers.R
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.Alignment
import androidx.compose.ui.res.painterResource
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
fun Label(text: String, size: TextUnit = 16.sp, color: Color = LocalSurfaceInk.current.takeOrElse { LocalControls.current.text }, weight: FontWeight = FontWeight.Medium,
          modifier: Modifier = Modifier, maxLines: Int = 1, shadow: Boolean = false) {
    BasicText(text, modifier, style = TextStyle(color = color, fontSize = size, fontWeight = weight,
        textAlign = TextAlign.Center, shadow = if (shadow && LocalAppearance.current.style == SurfaceStyle.LIQUID_GLASS)
            Shadow(Color.Black.copy(alpha = .62f), Offset(0f,1f),5f) else null),
        maxLines = maxLines, overflow = TextOverflow.Ellipsis)
}

enum class Symbol(val materialIcon: Int) {
    Plus(R.drawable.ms_add), Close(R.drawable.ms_close), Check(R.drawable.ms_check), Pencil(R.drawable.ms_edit),
    Lock(R.drawable.ms_lock), Home(R.drawable.ms_home), Photos(R.drawable.ms_photo_library),
    Both(R.drawable.ms_devices), Adjust(R.drawable.ms_tune), Weather(R.drawable.ms_cloud)
}

@Composable
fun Glyph(icon: Symbol, label: String? = null, size: Dp = 22.dp, tint: Color = LocalSurfaceInk.current.takeOrElse { LocalControls.current.text }) {
    if (LocalAppearance.current.style == SurfaceStyle.MATERIAL_EXPRESSIVE) {
        Image(painterResource(icon.materialIcon), label, Modifier.size(size), colorFilter = ColorFilter.tint(tint))
        return
    }
    val hyper = LocalAppearance.current.style == SurfaceStyle.XIAOMI_HYPEROS
    val gear = if (hyper && icon == Symbol.Adjust) remember {
        Path().apply {
            for (i in 0 until 48) {
                val angle = i*Math.PI/24
                val radius = 8.3f + 1.05f*kotlin.math.cos(6*angle).toFloat()
                val x = 12f+radius*kotlin.math.cos(angle).toFloat()
                val y = 12f+radius*kotlin.math.sin(angle).toFloat()
                if (i == 0) moveTo(x,y) else lineTo(x,y)
            }
            close()
        }
    } else null
    Canvas(Modifier.size(size).then(if (label != null) Modifier.semantics { contentDescription = label } else Modifier)) {
        val unit = this.size.minDimension / 24
        scale(unit, Offset.Zero) {
            val stroke = Stroke(width = if (hyper) 2.1f else 1.65f, cap = StrokeCap.Round, join = StrokeJoin.Round)
            fun line(x: Int, y: Int, xx: Int, yy: Int) = drawLine(tint, Offset(x.toFloat(),y.toFloat()),
                Offset(xx.toFloat(),yy.toFloat()), stroke.width, StrokeCap.Round)
            fun rect(x: Float,y: Float,w: Float,h: Float,r: Float) =
                drawRoundRect(tint,Offset(x,y),Size(w,h),CornerRadius(r),style=stroke)
            when (icon) {
                Symbol.Weather -> {
                    if (hyper) {
                        drawArc(tint,218f,127f,false,Offset(12f,2.3f),Size(7f,7f),style=stroke)
                        line(20,4,21,3)
                    }
                    drawPath(Path().apply {
                        moveTo(7f,19f)
                        cubicTo(1f,19f,1f,11f,6f,10f)
                        cubicTo(7f,3f,17f,3f,18f,11f)
                        cubicTo(24f,12f,23f,19f,18f,19f)
                        close()
                    }, tint, style=stroke)
                }
                Symbol.Adjust -> {
                    if (gear != null) {
                        drawPath(gear,tint,style=stroke)
                        drawCircle(tint,3.2f,Offset(12f,12f),style=stroke)
                    } else {
                        line(3,7,8,7); line(14,7,21,7); drawCircle(tint,3f,Offset(11f,7f),style=stroke)
                        line(3,17,12,17); line(18,17,21,17); drawCircle(tint,3f,Offset(15f,17f),style=stroke)
                    }
                }
                Symbol.Plus -> { line(12,4,12,20); line(4,12,20,12) }
                Symbol.Close -> { line(6,6,18,18); line(18,6,6,18) }
                Symbol.Check -> { line(4,12,10,18); line(10,18,21,6) }
                Symbol.Pencil -> {
                    drawPath(Path().apply { moveTo(4f,20f); lineTo(5.2f,15.2f); lineTo(16.2f,4.2f)
                        quadraticTo(17.6f,2.8f,19f,4.2f); lineTo(20f,5.2f); quadraticTo(21.3f,6.5f,20f,8f)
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

@Composable
internal fun ActionGlyph(symbol: Symbol) {
    val style = LocalAppearance.current.style
    if (style == SurfaceStyle.LIQUID_GLASS) {
        Glyph(symbol,size=20.dp)
    } else {
        val colors = LocalControls.current
        val corners = if (style == SurfaceStyle.XIAOMI_HYPEROS) 10.dp else 16.dp
        Box(Modifier.size(32.dp).background(colors.tonal,RoundedCornerShape(corners)),contentAlignment=Alignment.Center) {
            Glyph(symbol,size=19.dp,tint=colors.onTonal)
        }
    }
}

/** Quiet ambient surface for the collection when there is no image behind it. */
@Composable
fun Ambient(modifier: Modifier = Modifier) {
    val style = LocalAppearance.current.style
    val colors = LocalControls.current
    Canvas(modifier) {
        val w = size.width
        val h = size.height
        drawRect(colors.canvas)
        if (style != SurfaceStyle.LIQUID_GLASS) return@Canvas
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
