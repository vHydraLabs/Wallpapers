package studio.wallpapers.ui

import studio.wallpapers.R
import android.app.Activity
import android.content.ActivityNotFoundException
import android.util.Size
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.*
import androidx.compose.ui.unit.*
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import studio.wallpapers.glass.LocalAppearance
import studio.wallpapers.data.AppearanceSettings
import studio.wallpapers.LibraryModel
import studio.wallpapers.data.Wallpaper
import kotlin.math.roundToInt

@Composable
fun Wallpapers(model: LibraryModel) {
    val saved by model.appearance.collectAsStateWithLifecycle(initialValue = null)
    saved?.let { appearance ->
        ControlTheme(appearance) {
            WallpaperContent(model, appearance)
        }
    }
}

@Composable
private fun WallpaperContent(model: LibraryModel, appearance: AppearanceSettings) {
    val context = LocalContext.current
    val setup by model.setupComplete.collectAsStateWithLifecycle(initialValue = null)
    val languageOpen by model.languageOpen.collectAsStateWithLifecycle()
    if (setup != true || languageOpen) {
        SystemBarInk(LocalControls.current.canvas.luminance() > .5f)
        if (setup != null) LanguageSetup(model, canCancel = setup == true)
        return
    }
    val configuration = LocalConfiguration.current
    val target = remember(configuration.screenWidthDp, configuration.screenHeightDp, configuration.orientation) {
        val bounds = (context as Activity).windowManager.maximumWindowMetrics.bounds
        // Keep phone previews vertical, including when editing in a landscape or split window.
        val short = minOf(bounds.width(), bounds.height()).coerceAtLeast(1)
        val long = maxOf(bounds.width(), bounds.height()).coerceAtLeast(1)
        val scale = minOf(1.0, 4096.0/long, kotlin.math.sqrt(8_000_000.0/(short.toDouble()*long)))
        Size((short*scale).roundToInt().coerceAtLeast(1),(long*scale).roundToInt().coerceAtLeast(1))
    }
    val aspect = target.width.toFloat()/target.height
    val items by model.items.collectAsStateWithLifecycle()
    val wallpapers = items.orEmpty()
    val pager = rememberCollectionPager(wallpapers)
    val draft by model.draft.collectAsStateWithLifecycle()
    val detailId by model.detail.collectAsStateWithLifecycle()
    val selected = wallpapers.firstOrNull { it.id==detailId }
    val opticsOpen by model.opticsOpen.collectAsStateWithLifecycle()
    val screen = when {
        opticsOpen -> Screen.Optics
        draft != null -> if (model.isNewDraft) Screen.Create else Screen.Editor
        selected != null -> Screen.Actions
        else -> Screen.Collection
    }
    SystemBarInk(screen == Screen.Collection && LocalControls.current.canvas.luminance() > .5f)
    LaunchedEffect(screen) { (context as? studio.wallpapers.MainActivity)?.boostTransition() }
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri -> uri?.let(model::importPhoto) }
    val confirm = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        model.editorFinished(it.resultCode == Activity.RESULT_OK)
    }
    LaunchedEffect(model) {
        for (intent in model.systemIntents) {
            try {
                val live = intent.action == android.app.WallpaperManager.ACTION_CHANGE_LIVE_WALLPAPER
                Toast.makeText(context,model.systemHint(live),Toast.LENGTH_LONG).show()
                if (live) {
                    try { confirm.launch(intent) }
                    catch (_: ActivityNotFoundException) {
                        confirm.launch(android.content.Intent(android.app.WallpaperManager.ACTION_LIVE_WALLPAPER_CHOOSER))
                    }
                } else confirm.launch(intent)
            } catch (_: ActivityNotFoundException) { model.editorUnavailable(R.string.no_editor) }
              catch (_: SecurityException) { model.editorUnavailable(R.string.editor_blocked) }
        }
    }
    LaunchedEffect(model.message) {
        model.message?.let {
            Toast.makeText(context,it,Toast.LENGTH_LONG).show()
            model.message=null
        }
    }
    BackHandler(screen!=Screen.Collection || model.busy!=null) {
        if (model.busy==null) {
            when (screen) {
                Screen.Optics -> model.setOpticsOpen(false)
                Screen.Create, Screen.Editor -> model.cancel()
                else -> model.closeDetail()
            }
        }
    }
    Box(Modifier.fillMaxSize().background(Night)) {
        WallpaperNavigation(screen) { route ->
            when (route) {
                Screen.Collection -> if (items != null) {
                    Gallery(model, wallpapers, aspect, pager) {
                        pick.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                    }
                }
                Screen.Optics -> RefractionEditor(model, appearance, wallpapers.firstOrNull { it.selected })
                Screen.Create, Screen.Editor -> retained(draft)?.let {
                    if (studio.wallpapers.weather.isSky(it.id)) WeatherEditor(model, it)
                    else Editor(model, it, aspect)
                }
                Screen.Actions -> retained(selected)?.let { Detail(model, it, aspect, target.width, target.height) }
            }
        }
        model.busy?.let { status ->
            Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha=.42f)).pointerInput(Unit) {
                awaitPointerEventScope { while(true) awaitPointerEvent().changes.forEach { it.consume() } }
            },contentAlignment=Alignment.Center) { Label(status,18.sp,color=Color.White,shadow=true) }
        }
    }
}

@Composable
private fun SystemBarInk(darkIcons: Boolean) {
    val activity = LocalContext.current as? Activity ?: return
    SideEffect {
        val flags = android.view.WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS or
            android.view.WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS
        activity.window.insetsController?.setSystemBarsAppearance(if (darkIcons) flags else 0, flags)
    }
}

/** Preserve the outgoing photo until its shared transition finishes. */
@Composable
private fun retained(item: Wallpaper?): Wallpaper? {
    var last by remember { mutableStateOf(item) }
    SideEffect { if (item != null) last=item }
    return item ?: last
}
