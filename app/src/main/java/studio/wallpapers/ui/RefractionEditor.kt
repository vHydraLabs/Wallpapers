package studio.wallpapers.ui

import studio.wallpapers.R
import android.content.res.ColorStateList
import android.widget.SeekBar
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.ui.semantics.Role
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.*
import androidx.compose.ui.viewinterop.AndroidView
import studio.wallpapers.LibraryModel
import studio.wallpapers.data.SurfaceStyle
import studio.wallpapers.data.AppearanceSettings
import studio.wallpapers.data.Wallpaper
import studio.wallpapers.glass.*

@Composable
internal fun RefractionEditor(model: LibraryModel, saved: AppearanceSettings, selected: Wallpaper?) {
    var intensity by rememberSaveable { mutableIntStateOf(saved.intensity) }
    var edge by rememberSaveable { mutableIntStateOf(saved.edgeDp) }
    var style by rememberSaveable { mutableStateOf(saved.style) }
    val settingsScroll = rememberScrollState()
    val context = androidx.compose.ui.platform.LocalContext.current
    val scene = rememberBackdrop()
    val settings = AppearanceSettings(intensity, edge, style)
    ControlTheme(settings) {
        val colors = LocalControls.current
        Box(Modifier.fillMaxSize().background(Night)) {
            Box(Modifier.fillMaxSize().capture(scene)) {
                Ambient(Modifier.fillMaxSize())
                if (selected != null && studio.wallpapers.weather.isSky(selected.id)) {
                    WeatherSky(model, Modifier.fillMaxSize(), animate = false, id=selected.id)
                } else if (selected != null) {
                    Photograph(selected, photo(model, selected, 960), Modifier.fillMaxSize())
                } else {
                    // Reference lines make the lens displacement visible before the first import.
                    Canvas(Modifier.fillMaxSize().graphicsLayer()) {
                        val step = 24.dp.toPx()
                        var x = -size.height
                        while (x < size.width) {
                            drawLine(Color.White.copy(alpha = .19f), Offset(x, 0f),
                                Offset(x + size.height, size.height), 1.dp.toPx())
                            x += step
                        }
                    }
                }
            }
            Column(Modifier.fillMaxSize().safeDrawingPadding().padding(horizontal = 16.dp, vertical = 8.dp),
                horizontalAlignment = Alignment.CenterHorizontally) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween) {
                    AppSurface(scene, Modifier.size(46.dp), onClick = { model.setOpticsOpen(false) }) {
                        Glyph(Symbol.Close, context.getString(R.string.cancel))
                    }
                    AppSurface(scene, Modifier.height(46.dp), onClick = { model.saveOptics(settings) }, primary=true) {
                        Label(context.getString(R.string.save), modifier = Modifier.padding(horizontal = 20.dp), shadow = true)
                    }
                }
                Box(Modifier.weight(.45f), contentAlignment = Alignment.Center) {
                    AppSurface(scene, Modifier.size(110.dp, 56.dp)) { Label(context.getString(R.string.style_preview), shadow = true) }
                }
                AppSurface(scene, Modifier.widthIn(max = 420.dp).fillMaxWidth().weight(1f, fill = false)
                    .revealControl(18.dp), material = GlassMaterial(transmission = .53f), followsFinger = false) {
                    Column(Modifier.verticalScroll(settingsScroll).padding(18.dp)) {
                        Label(context.getString(R.string.settings), 22.sp, weight = FontWeight.SemiBold,
                            modifier = Modifier.semantics { heading() }, shadow = true)
                        Spacer(Modifier.height(12.dp))
                        Box(Modifier.fillMaxWidth().height(46.dp).clickable { model.showLanguages(true) },
                            contentAlignment = Alignment.CenterStart) { Label(context.getString(R.string.language)) }
                        Column(Modifier.selectableGroup()) {
                            SurfaceStyle.entries.forEachIndexed { index, option ->
                                val chosen = style == option
                                val themed = style != SurfaceStyle.LIQUID_GLASS
                                val shape = if (style == SurfaceStyle.MATERIAL_EXPRESSIVE) RoundedCornerShape(
                                    topStart=if (index==0) 20.dp else 5.dp, topEnd=if (index==0) 20.dp else 5.dp,
                                    bottomStart=if (index==SurfaceStyle.entries.lastIndex) 20.dp else 5.dp,
                                    bottomEnd=if (index==SurfaceStyle.entries.lastIndex) 20.dp else 5.dp)
                                    else RoundedCornerShape(16.dp)
                                val fill = if (chosen) colors.tonal else colors.canvas.copy(alpha=.62f)
                                val row = if (themed) Modifier.clip(shape).background(fill) else Modifier
                                Row(Modifier.fillMaxWidth().padding(vertical=if (themed) 1.dp else 0.dp)
                                    .then(row).heightIn(min = 48.dp)
                                    .selectable(style == option, role = Role.RadioButton) { style = option },
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween) {
                                    Label(option.title, color=if (themed && chosen) colors.onTonal else colors.text,
                                        modifier=Modifier.padding(start=if (themed) 16.dp else 0.dp))
                                    if (chosen) Box(Modifier.padding(end=if (themed) 14.dp else 0.dp)) {
                                        Glyph(Symbol.Check, size = 18.dp,tint=if (style == SurfaceStyle.XIAOMI_HYPEROS) colors.primary else if (themed) colors.onTonal else colors.text)
                                    }
                                }
                            }
                        }
                        if (style == SurfaceStyle.LIQUID_GLASS) {
                            OpticalSlider(context.getString(R.string.intensity), intensity, 0..160, "%") { intensity = it }
                            OpticalSlider(context.getString(R.string.edge), edge, 4..24, " dp") { edge = it }
                            Box(Modifier.fillMaxWidth().height(46.dp).clickable {
                                val defaults = AppearanceSettings()
                                intensity = defaults.intensity
                                edge = defaults.edgeDp
                            }, contentAlignment = Alignment.Center) { Label(context.getString(R.string.reset), 15.sp, shadow = true) }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun OpticalSlider(label: String, value: Int, range: IntRange, unit: String, change: (Int) -> Unit) {
    val onChange by rememberUpdatedState(change)
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Label(label, 15.sp, shadow = true)
        Label("$value$unit", 15.sp, shadow = true)
    }
    AndroidView(modifier = Modifier.fillMaxWidth().height(48.dp), factory = { context ->
        SeekBar(context).apply {
            contentDescription = label
            min = range.first
            max = range.last
            thumbTintList = ColorStateList.valueOf(android.graphics.Color.WHITE)
            progressTintList = thumbTintList
            progressBackgroundTintList = ColorStateList.valueOf(0x66777777)
            background = null
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(view: SeekBar, progress: Int, fromUser: Boolean) {
                    if (fromUser) onChange(progress)
                }
                override fun onStartTrackingTouch(view: SeekBar) = Unit
                override fun onStopTrackingTouch(view: SeekBar) = Unit
            })
        }
    }, update = { slider ->
        if (slider.progress != value) slider.progress = value
        slider.stateDescription = "$value$unit"
    })
}
