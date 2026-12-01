package studio.wallpapers.ui

import android.Manifest
import android.animation.ValueAnimator
import android.content.Intent
import android.net.Uri
import android.os.PowerManager
import android.os.SystemClock
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.activity.compose.BackHandler
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.viewinterop.AndroidView
import android.widget.SeekBar
import androidx.compose.foundation.selection.selectable
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.*
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.*
import studio.wallpapers.LibraryModel
import studio.wallpapers.R
import studio.wallpapers.data.Wallpaper
import studio.wallpapers.glass.*
import studio.wallpapers.weather.*
import java.text.DateFormat
import java.util.Date

@Composable
internal fun WeatherSky(model: LibraryModel, modifier: Modifier, animate: Boolean, id: String = WEATHER_ID,
                        trial: TrialWeather? = null, time: Float = 0f) {
    val night = id == NIGHT_RAIN_ID
    val live = !night && trial == null
    val data = when {
        night -> windowRain
        trial != null -> remember(trial) { trial.conditions() }
        else -> model.weather.readings.collectAsStateWithLifecycle(initialValue=null).value
    }
    val latest by rememberUpdatedState(data)
    val context=LocalContext.current.applicationContext
    val view = androidx.compose.ui.platform.LocalView.current
    val tilt=remember(context,view) { WindowTilt(context,view.display?.displayId ?: 0) }
    val owner=LocalLifecycleOwner.current
    val art by produceState<SkyArt?>(null,context) { value=SkyArt.load(context) }
    val renderer=remember(art,id,live) { art?.let(::SkyRenderer) }
    val clock=remember { mutableLongStateOf(SystemClock.elapsedRealtime()) }
    val power=remember(context) { context.getSystemService(PowerManager::class.java) }
    LaunchedEffect(owner,animate,renderer,data != null,trial) {
        if (renderer == null || data == null) return@LaunchedEffect
        owner.lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            if (animate && !power.isPowerSaveMode && ValueAnimator.areAnimatorsEnabled()) renderer.wake()
            if (animate && live) launch {
                while (isActive) {
                    try { model.weather.refresh() }
                    catch (e: CancellationException) { throw e }
                    catch (_: Exception) { /* Continue displaying the dated local reading. */ }
                    delay(300_000)
                }
            }
            try {
                while (isActive) {
                    val motion=animate && !power.isPowerSaveMode && ValueAnimator.areAnimatorsEnabled()
                    tilt.track(motion)
                    clock.longValue=SystemClock.elapsedRealtime()
                    delay(when {
                        !animate -> 60_000L
                        motion -> latest?.kind?.frameMillis ?: 33L
                        else -> 2_000L
                    })
                }
            } finally { tilt.track(false) }
        }
    }
    val lighting = when { night -> windowNight; trial != null -> trialLight(time); else -> null }
    Canvas(modifier.clipToBounds()) {
        val now=clock.longValue
        if (data == null || renderer == null) drawRect(Night) else {
            renderer.draw(drawContext.canvas.nativeCanvas,data,size.width.toInt(),size.height.toInt(),
                System.currentTimeMillis(),now,animate && !power.isPowerSaveMode && ValueAnimator.areAnimatorsEnabled(),
                lighting,tilt.x,tilt.y)
        }
    }
}

@Composable
internal fun WeatherEditor(model: LibraryModel,item: Wallpaper) {
    val context=LocalContext.current
    val night = item.id == NIGHT_RAIN_ID
    val data = if (night) null else model.weather.readings.collectAsStateWithLifecycle(initialValue=null).value
    var testing by rememberSaveable(item.id) { mutableStateOf(false) }
    var sample by rememberSaveable(item.id) { mutableStateOf(TrialWeather.CLOUDS) }
    var time by rememberSaveable(item.id) { mutableFloatStateOf(0f) }
    BackHandler(testing) { testing=false }
    val scope=rememberCoroutineScope()
    var loading by remember { mutableStateOf(false) }
    var denied by rememberSaveable { mutableStateOf(false) }
    var error by remember { mutableIntStateOf(0) }
    val scene=rememberBackdrop()
    fun refresh() {
        if (loading) return
        loading=true
        error=0
        scope.launch {
            try {
                if (model.weather.refresh(explicit=true)==null) error=R.string.weather_denied
            } catch (e: CancellationException) { throw e }
            catch (_: AreaUnavailable) { error=R.string.weather_location_error }
            catch (_: Exception) { error=R.string.weather_network_error }
            finally { loading=false }
        }
    }
    val permission=rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        denied=!granted
        if (granted) refresh() else error=R.string.weather_denied
    }
    val uri=LocalUriHandler.current
    Box(Modifier.fillMaxSize().background(Night)) {
        Box(Modifier.fillMaxSize().capture(scene)) {
            if (data == null && !night && !testing) Ambient(Modifier.fillMaxSize()) else {
                WeatherSky(model,Modifier.fillMaxSize(),animate=true,id=item.id,trial=if (testing) sample else null,time=time)
                PreviewOverlay(item.homePreview,Modifier.fillMaxSize())
            }
        }
        Row(Modifier.fillMaxWidth().align(Alignment.TopCenter).safeDrawingPadding().padding(horizontal=16.dp,vertical=8.dp),
            verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.SpaceBetween) {
            AppSurface(scene,Modifier.size(46.dp),onClick={ if (testing) testing=false else model.cancel() }) {
                Glyph(Symbol.Close,stringResource(R.string.cancel))
            }
            if (!testing && (night || data!=null)) AppSurface(scene,Modifier.height(46.dp),onClick=model::save,primary=true) {
                Label(stringResource(R.string.save),modifier=Modifier.padding(horizontal=20.dp))
            }
        }
        AppSurface(scene,Modifier.align(Alignment.BottomCenter).safeDrawingPadding().padding(16.dp)
            .widthIn(max=420.dp).fillMaxWidth(),material=GlassMaterial(transmission=.52f),followsFinger=false) {
            Column(Modifier.verticalScroll(rememberScrollState()).padding(18.dp),horizontalAlignment=Alignment.CenterHorizontally) {
                val r=data
                val condition=if (testing) R.string.try_weather else if (night) R.string.night_window else when(r?.kind) {
                    WeatherKind.CLEAR -> R.string.weather_clear
                    WeatherKind.CLOUD -> R.string.weather_cloud
                    WeatherKind.FOG -> R.string.weather_fog
                    WeatherKind.RAIN -> R.string.weather_rain
                    WeatherKind.SNOW -> R.string.weather_snow
                    WeatherKind.STORM -> R.string.weather_storm
                    null -> R.string.weather_title
                }
                Label(stringResource(condition),22.sp,weight=FontWeight.SemiBold,shadow=true)
                Spacer(Modifier.height(6.dp))
                if (testing) {
                    TrialControls(sample,time,{ sample=it },{ time=it })
                    SceneAction(R.string.return_live) { testing=false }
                    return@Column
                }
                if (r!=null) {
                    val stamp=remember(r.observed,context.resources.configuration.locales[0]) {
                        DateFormat.getDateTimeInstance(DateFormat.SHORT,DateFormat.SHORT,
                            context.resources.configuration.locales[0]).format(Date(r.observed))
                    }
                    Label(stringResource(R.string.weather_updated,stamp),14.sp,shadow=true)
                }
                if (r!=null || night) {
                    Row(horizontalArrangement=Arrangement.spacedBy(8.dp)) {
                        listOf(false,true).forEach { home ->
                            Row(Modifier.heightIn(min=46.dp).clickable { model.mode(home) }.padding(horizontal=8.dp),
                                verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(5.dp)) {
                                if (item.homePreview==home) Glyph(Symbol.Check,size=14.dp,tint=LocalControls.current.primary)
                                Label(stringResource(if(home) R.string.home else R.string.lock),14.sp)
                            }
                        }
                    }
                }
                if (night) {
                    Label(stringResource(R.string.window_hint),14.sp,maxLines=2)
                    SceneAction(R.string.return_live) { model.openSky(WEATHER_ID) }
                    return@Column
                }
                Row(horizontalArrangement=Arrangement.spacedBy(12.dp)) {
                    SceneAction(R.string.try_weather) { testing=true }
                    SceneAction(R.string.night_window) { model.openSky(NIGHT_RAIN_ID) }
                }
                Label(stringResource(R.string.weather_privacy),14.sp,maxLines=3,shadow=true)
                if (error!=0) Label(stringResource(error),14.sp,maxLines=3,shadow=true)
                Box(Modifier.fillMaxWidth().heightIn(min=48.dp).clickable(enabled=!loading) {
                    if (model.weather.permitted()) { denied=false; refresh() }
                    else permission.launch(Manifest.permission.ACCESS_COARSE_LOCATION)
                },contentAlignment=Alignment.Center) {
                    Label(stringResource(if (loading) R.string.loading else if (r==null) R.string.weather_use else R.string.weather_refresh),
                        weight=FontWeight.SemiBold,maxLines=2)
                }
                if (denied) Box(Modifier.clickable {
                    context.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,Uri.parse("package:"+context.packageName)))
                }.padding(8.dp)) { Label(stringResource(R.string.weather_settings),14.sp) }
                Box(Modifier.clickable { uri.openUri("https://open-meteo.com/") }.padding(6.dp)) { Label("Open-Meteo",13.sp) }
            }
        }
    }
}

@Composable
private fun SceneAction(label: Int, action: () -> Unit) {
    Box(Modifier.heightIn(min=48.dp).clickable(role=Role.Button,onClick=action).padding(horizontal=6.dp),
        contentAlignment=Alignment.Center) {
        Label(stringResource(label),15.sp,weight=FontWeight.SemiBold,maxLines=2)
    }
}

@Composable
private fun TrialControls(selected: TrialWeather, time: Float, choose: (TrialWeather)->Unit, scrub: (Float)->Unit) {
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),horizontalArrangement=Arrangement.Center) {
        TrialWeather.entries.forEach { option ->
            Row(Modifier.heightIn(min=48.dp).selectable(selected==option, role=Role.RadioButton) { choose(option) }
                .padding(horizontal=7.dp),verticalAlignment=Alignment.CenterVertically) {
                if (selected==option) Glyph(Symbol.Check,size=14.dp)
                Label(stringResource(option.label),15.sp)
            }
        }
    }
    val day = stringResource(R.string.scene_day)
    val night = stringResource(R.string.scene_night)
    val change by rememberUpdatedState(scrub)
    val tint = LocalControls.current.primary
    Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically) {
        Label(day,14.sp)
        AndroidView(modifier=Modifier.weight(1f).height(45.dp),factory={ ctx ->
            SeekBar(ctx).apply {
                max=100
                setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                    override fun onProgressChanged(bar: SeekBar, value: Int, fromUser: Boolean) {
                        if (fromUser) change(value/100f)
                    }
                    override fun onStartTrackingTouch(bar: SeekBar) = Unit
                    override fun onStopTrackingTouch(bar: SeekBar) = Unit
                })
            }
        },update={ bar ->
            val progress=kotlin.math.round(time*100).toInt()
            if (bar.progress!=progress) bar.progress=progress
            bar.contentDescription=day+" – "+night
            val list=android.content.res.ColorStateList.valueOf(tint.toArgb())
            bar.thumbTintList=list
            bar.progressTintList=list
        })
        Label(night,14.sp)
    }
}
