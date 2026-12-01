package studio.wallpapers.ui

import studio.wallpapers.R
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.ui.geometry.*
import androidx.compose.ui.draw.drawBehind
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.*
import studio.wallpapers.LibraryModel
import studio.wallpapers.data.Wallpaper
import studio.wallpapers.glass.*
import studio.wallpapers.system.Destination

@Composable
fun Editor(model: LibraryModel, item: Wallpaper, aspect: Float) {
    val colors = LocalControls.current
    val themed = LocalAppearance.current.style != studio.wallpapers.data.SurfaceStyle.LIQUID_GLASS
    val context = androidx.compose.ui.platform.LocalContext.current
    val scene = rememberBackdrop()
    val bitmap = photo(model,item,2400)
    var naming by rememberSaveable(item.id) { mutableStateOf(false) }
    val focus = remember { FocusRequester() }
    androidx.activity.compose.BackHandler(naming) { naming=false }
    Box(Modifier.fillMaxSize().background(Night)) {
        Box(Modifier.fillMaxSize().capture(scene),contentAlignment=Alignment.Center) {
            Box(Modifier.aspectRatio(aspect).then(LocalPhotoTransition.current(item.id, bitmap != null)).pointerInput(item.id) {
                detectTransformGestures { center, pan, zoom, _ ->
                    model.transform(size.width.toFloat()/size.height,center.x/size.width,center.y/size.height,
                        pan.x/size.width,pan.y/size.height,zoom)
                }
            }) {
                Crossfade(item.homePreview,animationSpec=tween(180),label="Pantalla") { home ->
                    ScreenPreview(item, bitmap, home, Modifier.fillMaxSize())
                }
            }
        }
        Row(Modifier.align(Alignment.TopCenter).fillMaxWidth().safeDrawingPadding()
            .padding(horizontal=16.dp,vertical=8.dp).revealControl((-10).dp),verticalAlignment=Alignment.CenterVertically,
            horizontalArrangement=Arrangement.SpaceBetween) {
            AppSurface(scene,Modifier.size(46.dp),onClick=model::cancel) { Glyph(Symbol.Close,context.getString(R.string.cancel)) }
            AppSurface(scene,Modifier.height(46.dp),onClick=if (bitmap == null) null else model::save,primary=bitmap!=null) {
                Label(if (bitmap == null) context.getString(R.string.loading) else context.getString(R.string.save),modifier=Modifier.padding(horizontal=20.dp),shadow=true)
            }
        }
        Column(Modifier.align(Alignment.BottomCenter).navigationBarsPadding().imePadding()
            .padding(horizontal=18.dp,vertical=14.dp).revealControl(16.dp),horizontalAlignment=Alignment.CenterHorizontally) {
            if (naming) {
                AppSurface(scene,Modifier.widthIn(max=340.dp).fillMaxWidth().height(50.dp)) {
                    Row(verticalAlignment=Alignment.CenterVertically) {
                        BasicTextField(item.name,model::name,Modifier.weight(1f).padding(start=16.dp)
                            .focusRequester(focus).semantics { contentDescription=context.getString(R.string.name) },
                            textStyle=TextStyle(color=colors.text,fontSize=17.sp),singleLine=true,cursorBrush=SolidColor(colors.primary),
                            keyboardOptions=KeyboardOptions(imeAction=ImeAction.Done),
                            keyboardActions=KeyboardActions(onDone={naming=false}))
                        Box(Modifier.size(48.dp).clickable { naming=false },contentAlignment=Alignment.Center) {
                            Glyph(Symbol.Check,context.getString(R.string.accept_name))
                        }
                    }
                }
                LaunchedEffect(Unit) { focus.requestFocus() }
            } else {
                AppSurface(scene,Modifier.height(44.dp).widthIn(max=280.dp),onClick={naming=true}) {
                    Row(Modifier.padding(horizontal=16.dp),horizontalArrangement=Arrangement.spacedBy(8.dp),
                        verticalAlignment=Alignment.CenterVertically) {
                        Label(item.name.ifBlank { context.getString(R.string.my_wall) },15.sp,modifier=Modifier.weight(1f,fill=false),shadow=true)
                        Glyph(Symbol.Pencil,context.getString(R.string.rename),15.dp)
                    }
                }
                Spacer(Modifier.height(10.dp))
                AppSurface(scene,Modifier.heightIn(min=44.dp),onClick=model::toggleDiptych) {
                    Row(Modifier.padding(horizontal=16.dp),verticalAlignment=Alignment.CenterVertically,
                        horizontalArrangement=Arrangement.spacedBy(8.dp)) {
                        Glyph(Symbol.Both,size=17.dp)
                        Label(context.getString(if (item.homeCrop==null) R.string.split_crops else R.string.join_crops),14.sp)
                    }
                }
                Spacer(Modifier.height(6.dp))
                AppSurface(scene,Modifier.widthIn(max = 268.dp).fillMaxWidth().height(50.dp)) {
                    val thumb = animateFloatAsState(
                        if (item.homePreview) 1f else 0f,
                        spring(dampingRatio = .9f, stiffness = 510f), label = "Selector de pantalla"
                    )
                    Row(Modifier.fillMaxSize().padding(4.dp).drawBehind {
                        val halfWidth = size.width / 2
                        drawRoundRect(if (themed) colors.tonal else Ink.copy(alpha = .17f), Offset(halfWidth * thumb.value, 0f),
                            Size(halfWidth, size.height), CornerRadius(size.height / 2))
                    },verticalAlignment=Alignment.CenterVertically) {
                        for (home in listOf(false,true)) {
                            val chosen = home==item.homePreview
                            val shape = RoundedCornerShape(50)
                            val foreground by animateColorAsState(if (chosen && themed) colors.onTonal else
                                if (chosen) colors.text else colors.secondaryText, tween(180), label = "Texto del selector")
                            Row(Modifier.weight(1f).fillMaxHeight().clip(shape)
                                .clickable { model.mode(home) }.semantics { selected=chosen },
                                horizontalArrangement=Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),verticalAlignment=Alignment.CenterVertically) {
                                Glyph(if(home) Symbol.Home else Symbol.Lock,size=17.dp,tint=foreground)
                                Label(if(home) context.getString(R.string.home) else context.getString(R.string.lock),14.sp,foreground,shadow=!chosen)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun Detail(model: LibraryModel, item: Wallpaper, aspect: Float, width: Int, height: Int) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val scene = rememberBackdrop()
    val weather = studio.wallpapers.weather.isSky(item.id)
    val bitmap = if (weather) null else photo(model,item,1920)
    Box(Modifier.fillMaxSize().background(Night)) {
        Box(Modifier.fillMaxSize().capture(scene),contentAlignment=Alignment.Center) {
            if (weather) {
                Box(Modifier.aspectRatio(aspect)) {
                    WeatherSky(model, Modifier.fillMaxSize(), animate=true, id=item.id)
                    PreviewOverlay(item.homePreview,Modifier.fillMaxSize())
                }
            } else ScreenPreview(item,bitmap,item.homePreview, Modifier.aspectRatio(aspect).then(LocalPhotoTransition.current(item.id, bitmap != null)))
        }
        AppSurface(scene,Modifier.align(Alignment.TopStart).safeDrawingPadding().padding(16.dp).size(46.dp),
            onClick=model::closeDetail) { Glyph(Symbol.Close,context.getString(R.string.back)) }
        AppSurface(scene,Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(16.dp)
            .widthIn(max=400.dp).fillMaxWidth().revealControl(30.dp),material=GlassMaterial(curvature=30.dp,transmission=.55f)) {
            Column(Modifier.verticalScroll(rememberScrollState()).padding(horizontal=18.dp,vertical=10.dp),
                horizontalAlignment=Alignment.CenterHorizontally) {
                Label(context.getString(R.string.set_wall),18.sp,weight=FontWeight.SemiBold,modifier=Modifier.padding(6.dp),shadow=true)
                if (weather) {
                    Row(Modifier.fillMaxWidth().height(48.dp).clickable { model.applyWeather(item.id) },
                        verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(14.dp)) {
                        ActionGlyph(Symbol.Weather)
                        Label(context.getString(R.string.weather_apply),shadow=true)
                    }
                } else Destination.entries.forEach { dest ->
                    val glyph = when(dest) { Destination.HOME->Symbol.Home; Destination.LOCK->Symbol.Lock; Destination.BOTH->Symbol.Both }
                    Row(Modifier.fillMaxWidth().height(48.dp).clickable(onClickLabel=context.getString(R.string.set_as, context.getString(dest.label))) {
                        model.apply(item,dest,width,height)
                    },verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(14.dp)) {
                        ActionGlyph(glyph); Label(context.getString(dest.label),shadow=true)
                    }
                    Spacer(Modifier.fillMaxWidth().height(.5.dp).background(LocalControls.current.secondaryText.copy(alpha=.22f)))
                }
                Row(Modifier.fillMaxWidth().height(48.dp).clickable { model.edit(item) },verticalAlignment=Alignment.CenterVertically,
                    horizontalArrangement=Arrangement.spacedBy(14.dp)) {
                    ActionGlyph(Symbol.Pencil); Label(context.getString(R.string.edit),shadow=true)
                }
            }
        }
    }
}
