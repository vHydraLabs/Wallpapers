package studio.wallpapers.ui

import studio.wallpapers.R
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.RectF
import android.graphics.Paint
import androidx.core.graphics.drawable.toBitmap
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.*
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.*
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.*
import kotlinx.coroutines.*
import studio.wallpapers.LibraryModel
import studio.wallpapers.data.Wallpaper
import studio.wallpapers.images.frame

@Composable
fun photo(model: LibraryModel, item: Wallpaper, edge: Int): Bitmap? {
    val context = LocalContext.current
    var picture by remember(item.id, edge) { mutableStateOf(model.images.readyPreview(item, edge)) }
    LaunchedEffect(item.id, edge) {
        try { picture = model.images.preview(item, edge) }
        catch (e: CancellationException) { throw e }
        catch (_: Exception) { model.message = context.getString(R.string.read_error) }
    }
    return picture
}

@Composable
fun Photograph(item: Wallpaper, bitmap: Bitmap?, modifier: Modifier = Modifier, home: Boolean = false) {
    val paint = remember { Paint(Paint.FILTER_BITMAP_FLAG) }
    Canvas(modifier.clipToBounds()) {
        if (bitmap == null) return@Canvas
        val crop = item.cropFor(home)
        val clip = frame(item.originalWidth.toFloat()/item.originalHeight, size.width / size.height,
            crop.x,crop.y,crop.scale)
        val w = size.width / clip.width
        val h = size.height / clip.height
        val left = -clip.left * w
        val top = -clip.top * h
        drawIntoCanvas { it.nativeCanvas.drawBitmap(bitmap,null,RectF(left,top,left+w,top+h),paint) }
    }
}

@Composable
fun ScreenPreview(item: Wallpaper, bitmap: Bitmap?, home: Boolean, modifier: Modifier = Modifier) {
    if (bitmap == null) {
        Spacer(modifier)
        return
    }
    Box(modifier.clipToBounds()) {
        Photograph(item, bitmap, Modifier.fillMaxSize(), home)
        PreviewOverlay(home, Modifier.fillMaxSize())
    }
}

@Composable
internal fun PreviewOverlay(home: Boolean, modifier: Modifier) {
    BoxWithConstraints(modifier) {
        val width = maxWidth
        val height = maxHeight
        if (home) HomeLayout(width,height) else {
            Box(Modifier.align(Alignment.TopCenter).offset(y = height * .085f)) {
                LockClock(width)
            }
        }
        Box(Modifier.align(Alignment.BottomCenter).padding(bottom=height*.016f).size(width*.29f,width*.011f)
            .background(Color.White.copy(alpha=.8f), RoundedCornerShape(50)))
    }
}

@Composable
private fun LockClock(width: Dp) {
    val assets = LocalContext.current.assets
    val clockFont = remember(assets) {
        FontFamily(Font("fonts/caslon_clock.ttf", assets, weight = FontWeight.SemiBold))
    }
    val face = with(LocalDensity.current) { (width*.245f).toSp() }
    androidx.compose.foundation.text.BasicText("9:41",style=androidx.compose.ui.text.TextStyle(
        color=Color.White.copy(alpha=.93f), fontFamily=clockFont, fontWeight=FontWeight.SemiBold, fontSize=face,
        letterSpacing=face * -.029f, shadow=Shadow(Color.Black.copy(alpha=.19f),Offset(0f,1f),2f)))
}

private data class AppIcon(val label: String,val bitmap: ImageBitmap)
@Composable
private fun HomeLayout(width: Dp,height: Dp) {
    val context = LocalContext.current
    val expressive = studio.wallpapers.glass.LocalAppearance.current.style ==
        studio.wallpapers.data.SurfaceStyle.MATERIAL_EXPRESSIVE
    val colors = LocalControls.current
    val tile = colors.tonal.toArgb()
    val tint = colors.onTonal.toArgb()
    val locale = LocalConfiguration.current.locales[0]
    val apps by produceState(emptyList<AppIcon>(), context, expressive, tile, tint, locale) {
        value = withContext(Dispatchers.IO) {
            val pm = context.packageManager
            pm.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER),0)
                .distinctBy { it.activityInfo.packageName }.take(8).mapNotNull {
                    runCatching {
                        val original = it.loadIcon(pm)
                        val mono = if (expressive) (original as? android.graphics.drawable.AdaptiveIconDrawable)?.monochrome else null
                        val icon = if (mono == null) original else android.graphics.drawable.AdaptiveIconDrawable(
                            android.graphics.drawable.ColorDrawable(tile), mono.mutate().apply { setTint(tint) })
                        AppIcon(it.loadLabel(pm).toString(), icon.toBitmap(96,96).asImageBitmap())
                    }.getOrNull()
                }
        }
    }
    Column(Modifier.fillMaxWidth().offset(y=height*.18f), verticalArrangement=Arrangement.spacedBy(width*.05f)) {
        apps.chunked(4).forEach { row ->
            Row(Modifier.fillMaxWidth().padding(horizontal=width*.055f)) {
                row.forEach { app ->
                    Column(Modifier.width(width*.22f),horizontalAlignment=Alignment.CenterHorizontally) {
                        Image(app.bitmap, null, Modifier.size(width*.14f),contentScale=ContentScale.Fit)
                        Label(app.label, with(LocalDensity.current) { (width*.029f).toSp() },color=Color.White,shadow=true)
                    }
                }
            }
        }
    }
}
