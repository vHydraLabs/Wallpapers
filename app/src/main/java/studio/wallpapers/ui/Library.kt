package studio.wallpapers.ui

import studio.wallpapers.weather.isSky
import studio.wallpapers.weather.skyName
import studio.wallpapers.R
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.pager.*
import androidx.compose.foundation.shape.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.geometry.*
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.*
import studio.wallpapers.LibraryModel
import studio.wallpapers.data.Wallpaper
import studio.wallpapers.data.SurfaceStyle
import studio.wallpapers.glass.*
import kotlin.math.abs

@Composable
fun Gallery(model: LibraryModel, items: List<Wallpaper>, aspect: Float, pager: PagerState, add: () -> Unit) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val scene = rememberBackdrop()
    val style = LocalAppearance.current.style
    val themed = style != SurfaceStyle.LIQUID_GLASS
    val hyper = style == SurfaceStyle.XIAOMI_HYPEROS
    val colors = LocalControls.current
    val current = items.getOrNull(pager.currentPage)
    BoxWithConstraints(Modifier.fillMaxSize().background(Night)) {
        val w = maxWidth
        val h = maxHeight
        val safe = WindowInsets.safeDrawing.asPaddingValues()
        val largeHeading = themed && h >= 430.dp
        val controlsHeight = if (largeHeading) 222.dp else 174.dp
        val available = h - safe.calculateTopPadding() - safe.calculateBottomPadding() - controlsHeight
        val cardHeight = minOf(maxHeight * .64f, w * .76f / aspect, available.coerceAtLeast(36.dp))
        val cardWidth = cardHeight * aspect
        Box(Modifier.fillMaxSize().capture(scene)) {
            Ambient(Modifier.fillMaxSize().graphicsLayer())
            if (current != null) {
                val isWeather = isSky(current.id)
                val candidate = if (isWeather) null else photo(model, current, 960)
                var ready by remember { mutableStateOf<Pair<Wallpaper,android.graphics.Bitmap?>?>(null) }
                LaunchedEffect(current, candidate) {
                    if (isWeather || candidate != null) ready = current to candidate
                }
                // Keep the outgoing image on screen until its successor can actually be drawn.
                Crossfade(ready, modifier = Modifier.align(Alignment.TopStart)
                    .size(w / 4, h / 4).graphicsLayer {
                        transformOrigin = TransformOrigin(0f, 0f)
                        scaleX = w.toPx() / size.width.coerceAtLeast(1f)
                        scaleY = h.toPx() / size.height.coerceAtLeast(1f)
                        alpha = if (themed) .16f else .28f
                    }.blur(4.dp), animationSpec = tween(420, easing = FastOutSlowInEasing),
                    label = "Wallpaper backdrop") { layer ->
                    if (layer != null && isSky(layer.first.id)) WeatherSky(model, Modifier.fillMaxSize(), animate=false, id=layer.first.id)
                    else if (layer != null) Photograph(layer.first, layer.second, Modifier.fillMaxSize())
                }
            }
            Column(Modifier.fillMaxSize().safeDrawingPadding(),horizontalAlignment=Alignment.CenterHorizontally) {
                Spacer(Modifier.height(16.dp))
                if (themed) {
                    if (largeHeading) Spacer(Modifier.height(37.dp))
                    Label("Wallpapers", if (!largeHeading) 24.sp else if (hyper) 36.sp else 33.sp,
                        weight = if (hyper) FontWeight.Normal else FontWeight.SemiBold,
                        modifier = Modifier.align(Alignment.Start).padding(start = 23.dp))
                } else {
                    Label("Wallpapers", 21.sp, weight = FontWeight.SemiBold)
                }
                Spacer(Modifier.weight(1f))
                if (current == null) {
                    Box(Modifier.weight(4f).fillMaxWidth(),contentAlignment=Alignment.Center) {
                        Column(horizontalAlignment=Alignment.CenterHorizontally) {
                            Glyph(Symbol.Photos,size=62.dp,tint=if (themed) colors.primary else Color(0xffd8d8d8))
                            Spacer(Modifier.height(22.dp))
                            Label(context.getString(R.string.collection),30.sp,weight=FontWeight.SemiBold)
                            Spacer(Modifier.height(7.dp))
                            Label(context.getString(R.string.empty),15.sp,colors.secondaryText,
                                modifier=Modifier.padding(horizontal=24.dp),maxLines=2)
                        }
                    }
                } else {
                    HorizontalPager(state=pager, pageSize=PageSize.Fixed(cardWidth),
                        contentPadding=PaddingValues(horizontal=(w-cardWidth)/2),pageSpacing=16.dp,
                        modifier=Modifier.fillMaxWidth().height(cardHeight),key={items[it].id}) { page ->
                        val item = items[page]
                        val shape = RoundedCornerShape(cardWidth * CardCornerFraction)
                        val bitmap = if (isSky(item.id)) null else photo(model,item,960)
                        Box(Modifier.fillMaxSize().then(LocalPhotoTransition.current(item.id, bitmap != null)).graphicsLayer {
                            val distance = abs(pager.currentPage-page+pager.currentPageOffsetFraction).coerceAtMost(1f)
                            scaleX=1f-.07f*distance; scaleY=scaleX; alpha=1f-.32f*distance
                        }.clip(shape).border(if (themed && item.selected) 2.dp else 1.dp,
                            if (themed && item.selected) colors.primary else Color.White.copy(alpha=.24f),shape)
                            .clickable(onClickLabel=context.getString(R.string.options, item.name)) { model.select(item) }) {
                            if (isSky(item.id)) {
                                WeatherSky(model,Modifier.fillMaxSize(),animate=page == pager.settledPage, id=item.id)
                                PreviewOverlay(false, Modifier.fillMaxSize())
                            } else ScreenPreview(item,bitmap,false,Modifier.fillMaxSize())
                            if (item.selected) Box(Modifier.align(Alignment.TopEnd).padding(12.dp)
                                .size(24.dp).background(colors.primary,CircleShape),contentAlignment=Alignment.Center) {
                                Glyph(Symbol.Check,context.getString(R.string.selected),15.dp,colors.onPrimary)
                            }
                        }
                    }
                    Spacer(Modifier.height(14.dp))
                    Label(if (isSky(current.id)) context.getString(skyName(current.id)) else current.name,17.sp,modifier=Modifier.padding(horizontal=24.dp))
                    Canvas(Modifier.padding(top = 9.dp).size((minOf(items.size, 7) * 10).dp, 6.dp)
                        .semantics { contentDescription = context.getString(R.string.page, pager.currentPage + 1, items.size) }) {
                        val page = pager.currentPage + pager.currentPageOffsetFraction
                        val count = minOf(items.size, 7)
                        val first = (pager.currentPage - 3).coerceIn(0, items.size - count)
                        repeat(count) { index ->
                            val weight = (1f - abs(page - first - index)).coerceIn(0f, 1f)
                            drawCircle(colors.primary.copy(alpha = .35f + .65f * weight), (2.dp + 1.dp * weight).toPx(),
                                Offset((index + .5f) * size.width / count, center.y))
                        }
                    }
                }
                Spacer(Modifier.weight(1f))
                Spacer(Modifier.height(66.dp))
            }
        }
        AppSurface(scene, Modifier.align(if (themed) Alignment.TopEnd else Alignment.TopStart)
            .statusBarsPadding().padding(start = 16.dp, end = if (themed) 70.dp else 0.dp, top = 3.dp)
            .size(46.dp), onClick = model::openWeather) {
            Glyph(Symbol.Weather, context.getString(R.string.weather_title), size = 21.dp)
        }
        AppSurface(scene, Modifier.align(Alignment.TopEnd).statusBarsPadding().padding(end = 16.dp, top = 3.dp)
            .size(46.dp), onClick = { model.setOpticsOpen(true) }) {
            Glyph(Symbol.Adjust, context.getString(R.string.settings), size = 19.dp)
        }
        Box(Modifier.fillMaxWidth().align(Alignment.BottomCenter).navigationBarsPadding()
            .padding(horizontal=22.dp, vertical=12.dp).revealControl(12.dp)) {
            if (current == null) {
                AppSurface(scene,Modifier.align(Alignment.Center).then(if (hyper) Modifier.fillMaxWidth() else Modifier)
                    .height(50.dp),onClick=add,primary=true) {
                    Row(Modifier.padding(horizontal=24.dp),verticalAlignment=Alignment.CenterVertically,
                        horizontalArrangement=Arrangement.spacedBy(9.dp)) {
                        Glyph(Symbol.Plus,size=18.dp); Label(context.getString(R.string.add_photo))
                    }
                }
            } else {
                AppSurface(scene,Modifier.align(if (themed) Alignment.CenterStart else Alignment.Center)
                    .then(if (hyper) Modifier.fillMaxWidth().padding(end=66.dp) else Modifier)
                    .height(if (themed) 54.dp else 48.dp),onClick={ model.edit(current) },primary=hyper) {
                    Row(Modifier.padding(horizontal=22.dp),verticalAlignment=Alignment.CenterVertically,
                        horizontalArrangement=Arrangement.spacedBy(8.dp)) {
                        if (themed) Glyph(Symbol.Pencil,size=19.dp)
                        Label(context.getString(R.string.customize))
                    }
                }
                AppSurface(scene,Modifier.align(Alignment.CenterEnd).size(if (themed) 54.dp else 48.dp),onClick=add,
                    primary=style == SurfaceStyle.MATERIAL_EXPRESSIVE) {
                    Glyph(Symbol.Plus,context.getString(R.string.add_photo))
                }
            }
        }
    }
}
